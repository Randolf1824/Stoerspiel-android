// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Counts the calls and lets single operations fail or wait. */
private class RecordingStore(
    val files: InMemoryDocumentTreeStore = InMemoryDocumentTreeStore(),
) : DocumentTreeStore by files {
    var reads = 0
    var listings = 0
    var recoveries = 0

    /** The folder is gone. */
    var gone = false
    var failingWrites = false
    var failingDeletes = false
    var unreadable = emptySet<String>()
    var vanishing = emptySet<String>()
    var withoutModificationTimes = false

    /** How long a read takes, and how many ran at the same time. */
    var readMillis = 0L
    var mostAtOnce = 0
    private var reading = 0

    /** Files whose reading waits for [release]. */
    var held = emptySet<String>()
    val release = CompletableDeferred<Unit>()

    /** Holds back the next write. */
    var writeGate: CompletableDeferred<Unit>? = null

    private fun check() {
        if (gone) throw IOException("gone")
    }

    override suspend fun recoverInterruptedWrites() {
        check()
        recoveries++
        files.recoverInterruptedWrites()
    }

    override suspend fun list(folder: Folder): List<FileEntry> {
        check()
        listings++
        val entries = files.list(folder)
        return if (withoutModificationTimes) entries.map { it.copy(lastModified = 0) } else entries
    }

    override suspend fun scheduleEntry(): FileEntry? {
        check()
        return files.scheduleEntry()
    }

    override suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T {
        if (entry.name in vanishing) throw FileNotFoundException(entry.name)
        if (entry.name in unreadable) throw IOException("cannot read ${entry.name}")
        if (entry.name in held) release.await()
        reads++
        mostAtOnce = maxOf(mostAtOnce, ++reading)
        delay(readMillis)
        reading--
        return files.read(entry, block)
    }

    override suspend fun <T> readSchedule(block: (InputStream) -> T): T? {
        reads++
        return files.readSchedule(block)
    }

    override suspend fun write(target: WriteTarget, content: ByteArray) {
        check()
        writeGate?.also { writeGate = null }?.await()
        if (failingWrites) throw IOException("disk full")
        files.write(target, content)
    }

    override suspend fun delete(target: WriteTarget) {
        check()
        if (failingDeletes) throw IOException("cannot delete")
        files.delete(target)
    }
}

/** What is in the data folder, read through the SafeImporter (SPEC 4.8, 4.9, 5.1). */
class LibraryRepositoryTest {
    private val store = RecordingStore()
    private val repository = LibraryRepository(store)

    private val testdata = File(System.getProperty("testdata.dir"))

    private fun bytes(path: String) = File(testdata, path).readBytes()

    private fun exerciseJson(id: String, name: String = "Name") = """
        {"format": 1, "kind": "exercise", "id": "$id", "name": "$name", "category": "technique", "duration": "1m"}
    """.trimIndent().toByteArray()

    private fun put(id: String, name: String = "Name") =
        store.files.put(Folder.EXERCISES, "$id.json", exerciseJson(id, name))

    private fun library() = assertIs<LibraryState.Loaded>(repository.state.value).library

    private fun exerciseFiles() = library().exercises.map { it.fileName }

    private fun names() = library().exercises.map { assertIs<LibraryFile.Valid<Exercise>>(it).document.name }

    private fun codes(file: LibraryFile<*>) = assertIs<LibraryFile.Invalid>(file).issues.map { it.code }

    private fun exercise(id: String, name: String = "Name"): Exercise {
        val result = SafeImporter.read(exerciseJson(id, name).inputStream(), DocumentKind.EXERCISE)
        return assertIs<ImportResult.Accepted>(result).document as Exercise
    }

    /** Exports of the training log are neither exercises nor plans, and reading the library must not wait for them. */
    @Test
    fun exportsOfTheLogAreNotRead() = runTest {
        put("falkenberg")
        repository.refresh()
        val (reads, listings) = store.reads to store.listings
        store.files.put(Folder.HISTORY, "training-log-2026-12-24.json", exerciseJson("training-log-2026-12-24"))
        val other = RecordingStore(store.files)
        val again = LibraryRepository(other)

        again.refresh()

        assertEquals(reads to listings, other.reads to other.listings)
        val library = assertIs<LibraryState.Loaded>(again.state.value).library
        assertEquals(listOf("falkenberg.json"), library.exercises.map { it.fileName })
        assertEquals(emptyList(), library.plans)
    }

    private suspend fun contentOf(folder: Folder, name: String): ByteArray =
        store.files.read(store.files.list(folder).single { it.name == name }) { it.readBytes() }

    private fun putPlan(id: String, exercise: String) = store.files.put(
        Folder.PLANS,
        "$id.json",
        """{"format": 1, "kind": "plan", "id": "$id", "name": "P", "entries": [{"exercise": "$exercise"}]}"""
            .toByteArray(),
    )

    private fun planned(id: String) = library().plans.filterIsInstance<LibraryFile.Valid<Plan>>()
        .single { it.document.id == id }.document.entries.map { it.exercise }

    /** SPEC 6.2: the file follows the name, and nothing points at the old one. */
    @Test
    fun renamingAnExerciseMovesItsFileAndItsReferences() = runTest {
        put("alt", "Alt")
        putPlan("p", "alt")

        assertEquals(SaveResult.SAVED, repository.rename(exercise("neu", "Neu"), from = "alt"))

        assertEquals(listOf("neu.json"), exerciseFiles())
        assertEquals(listOf("neu"), planned("p"))
        assertEquals(listOf(Rename(DocumentKind.EXERCISE, "alt", "neu")), repository.renames.value)
    }

    @Test
    fun renamingAPlanMovesItsDaysInTheSchedule() = runTest {
        put("a")
        putPlan("alt", "a")
        repository.saveSchedule(Schedule(mapOf(Weekday.MON to "alt")))

        val plan = Plan("neu", "Neu", listOf(PlanEntry("a")))
        assertEquals(SaveResult.SAVED, repository.rename(plan, from = "alt"))

        assertEquals(listOf("neu.json"), library().plans.map { it.fileName })
        val schedule = assertIs<LibraryFile.Valid<Schedule>>(library().schedule).document
        assertEquals(mapOf(Weekday.MON to "neu"), schedule.days)
    }

    @Test
    fun aRenameThatFailsChangesNothing() = runTest {
        put("alt", "Alt")
        putPlan("p", "alt")
        store.failingDeletes = true

        assertEquals(SaveResult.FAILED, repository.rename(exercise("neu", "Neu"), from = "alt"))

        store.failingDeletes = false
        repository.refresh()
        assertEquals(listOf("alt"), planned("p"))
        assertTrue("alt.json" in exerciseFiles())
        assertEquals(emptyList(), repository.renames.value)
    }

    @Test
    fun aRenameNeverReplacesAnotherFile() = runTest {
        put("alt", "Alt")
        put("neu", "Anderes")

        assertEquals(SaveResult.REFUSED, repository.rename(exercise("neu", "Neu"), from = "alt"))
        repository.refresh()
        assertEquals(listOf("Alt", "Anderes"), names().sorted())
    }

    @Test
    fun isLoadingUntilTheFolderWasRead() {
        assertEquals(LibraryState.Loading, repository.state.value)
    }

    @Test
    fun listsWhatIsInTheFolderByFileName() = runTest {
        for (folder in Folder.entries) {
            val source = File(testdata, "valid/starter/${folder.directory}")
            for (file in source.listFiles().orEmpty()) store.files.put(folder, file.name, file.readBytes())
        }

        repository.refresh()

        assertEquals(12, library().exercises.size)
        assertEquals(exerciseFiles().sorted(), exerciseFiles())
        assertTrue(library().exercises.all { it is LibraryFile.Valid })
        val plans = library().plans.map { assertIs<LibraryFile.Valid<Plan>>(it).document.id }
        assertEquals(listOf("grenzau-tag-1-nachmittag", "grenzau-tag-1-vormittag", "grundlagen"), plans.sorted())
        assertNull(library().schedule)
    }

    @Test
    fun keepsInvalidFilesWithTheirIssues() = runTest {
        val plan = bytes("valid/starter/plans/grundlagen.json")
        store.files.put(Folder.EXERCISES, "grundlagen.json", plan)
        store.files.put(Folder.EXERCISES, "falkenberg (1).json", bytes("valid/starter/exercises/falkenberg.json"))
        store.files.put(Folder.EXERCISES, "huge.json", ByteArray(64 * 1024 + 1) { ' '.code.toByte() })
        put("fine")

        repository.refresh()

        val files = library().exercises.associateBy { it.fileName }
        assertEquals(listOf("schema.wrong_kind"), codes(files.getValue("grundlagen.json")))
        assertEquals(listOf("id.filename_mismatch"), codes(files.getValue("falkenberg (1).json")))
        assertEquals(listOf("security.too_large"), codes(files.getValue("huge.json")))
        assertIs<LibraryFile.Valid<Exercise>>(files.getValue("fine.json"))
    }

    /** The editor has to say that saving drops unknown fields (SPEC 4.1). */
    @Test
    fun keepsTheWarnings() = runTest {
        val json = exerciseJson("x").decodeToString().replace("\"format\": 1,", "\"format\": 1, \"extra\": 1,")
        store.files.put(Folder.EXERCISES, "x.json", json.toByteArray())

        repository.refresh()

        val file = assertIs<LibraryFile.Valid<Exercise>>(library().exercises.single())
        assertEquals(listOf("schema.unknown_field"), file.warnings.map { it.code })
    }

    @Test
    fun readsTheSchedule() = runTest {
        val json = """{"format": 1, "kind": "schedule", "days": {"tue": "grundlagen"}}"""
        store.files.put(null, "schedule.json", json.toByteArray())

        repository.refresh()

        val schedule = assertIs<LibraryFile.Valid<*>>(library().schedule).document
        assertEquals(mapOf(Weekday.TUE to "grundlagen"), (schedule as Schedule).days)
    }

    @Test
    fun reportsAnInvalidSchedule() = runTest {
        val json = """{"format": 1, "kind": "schedule", "days": {"xyz": "grundlagen"}}"""
        store.files.put(null, "schedule.json", json.toByteArray())

        repository.refresh()

        assertEquals(listOf("schedule.unknown_day"), codes(library().schedule!!))
    }

    @Test
    fun readsEveryFileOnceUntilItChanges() = runTest {
        repeat(500) { put("e$it") }
        store.files.put(null, "schedule.json", """{"format": 1, "kind": "schedule"}""".toByteArray())

        repository.refresh()
        assertEquals(501, store.reads)
        val first = library()

        store.reads = 0
        repository.refresh()

        assertEquals(0, store.reads)
        assertEquals(first, library())
    }

    /** 500 files have to load in under a second (SPEC §7), but storage must not be flooded either. */
    @Test
    fun readsSeveralFilesAtOnce() = runTest {
        repeat(100) { put("e$it") }
        store.readMillis = 10

        repository.refresh()

        assertEquals(8, store.mostAtOnce)
        assertEquals(100, library().exercises.size)
    }

    @Test
    fun seesChangesFromOutside() = runTest {
        put("changed", "old")
        put("removed")
        put("same")
        repository.refresh()

        put("changed", "new")
        put("added")
        store.files.delete(WriteTarget.Exercise("removed"))
        store.reads = 0
        repository.refresh()

        assertEquals(listOf("added.json", "changed.json", "same.json"), exerciseFiles())
        assertEquals(listOf("Name", "new", "Name"), names())
        assertEquals(2, store.reads)
    }

    @Test
    fun readsFilesAgainWhoseProviderTellsNoModificationTime() = runTest {
        store.withoutModificationTimes = true
        put("x", "one")
        repository.refresh()

        put("x", "two")
        repository.refresh()

        assertEquals(listOf("two"), names())
    }

    @Test
    fun skipsAFileThatDisappearsWhileReading() = runTest {
        put("gone")
        put("there")
        store.vanishing = setOf("gone.json")

        repository.refresh()

        assertEquals(listOf("there.json"), exerciseFiles())
    }

    @Test
    fun aFileThatCannotBeReadDoesNotHideTheOthers() = runTest {
        put("broken")
        put("fine")
        store.unreadable = setOf("broken.json")

        repository.refresh()

        assertIs<LibraryFile.Unreadable>(library().exercises.first())
        assertIs<LibraryFile.Valid<Exercise>>(library().exercises.last())

        store.unreadable = emptySet()
        repository.refresh()

        assertIs<LibraryFile.Valid<Exercise>>(library().exercises.first())
    }

    @Test
    fun reportsAFolderThatCannotBeUsed() = runTest {
        put("x")
        store.gone = true

        repository.refresh()
        assertEquals(LibraryState.Failed, repository.state.value)

        store.gone = false
        repository.refresh()
        assertEquals(listOf("x.json"), exerciseFiles())
    }

    @Test
    fun repairsInterruptedWritesBeforeTheFirstRead() = runTest {
        store.files.put(Folder.EXERCISES, "x.json.tmp", exerciseJson("x"))

        repository.refresh()
        repository.refresh()

        assertEquals(listOf("x.json"), exerciseFiles())
        assertEquals(1, store.recoveries)
    }

    @Test
    fun savesTheCanonicalBytes() = runTest {
        val source = bytes("valid/starter/exercises/falkenberg.json")
        val result = SafeImporter.read(source.inputStream(), DocumentKind.EXERCISE)
        val falkenberg = assertIs<ImportResult.Accepted>(result).document as Exercise
        repository.refresh()

        assertEquals(SaveResult.SAVED, repository.save(falkenberg))

        assertContentEquals(source, contentOf(Folder.EXERCISES, "falkenberg.json"))
        assertEquals(listOf("falkenberg.json"), exerciseFiles())
    }

    @Test
    fun savesPlans() = runTest {
        val source = bytes("valid/starter/plans/grundlagen.json")
        val result = SafeImporter.read(source.inputStream(), DocumentKind.PLAN)

        assertEquals(SaveResult.SAVED, repository.save(assertIs<ImportResult.Accepted>(result).document as Plan))

        assertContentEquals(source, contentOf(Folder.PLANS, "grundlagen.json"))
        assertEquals("grundlagen.json", library().plans.single().fileName)
    }

    @Test
    fun replacesAValidFile() = runTest {
        put("x", "old")
        repository.refresh()

        val changed = exercise("x", "new").copy(category = Category.WARMUP)
        assertEquals(SaveResult.SAVED, repository.save(changed))

        assertEquals(changed, assertIs<LibraryFile.Valid<Exercise>>(library().exercises.single()).document)
    }

    /** SPEC 4.8: invalid files are neither dropped nor overwritten. */
    @Test
    fun neverReplacesAFileItCouldNotRead() = runTest {
        val invalid = "not json".toByteArray()
        store.files.put(Folder.EXERCISES, "invalid.json", invalid)
        put("unreadable")
        store.unreadable = setOf("unreadable.json")

        assertEquals(SaveResult.REFUSED, repository.save(exercise("invalid")))
        assertEquals(SaveResult.REFUSED, repository.save(exercise("unreadable", "new")))

        // The same file to a file system that ignores case, as the shared storage of Android does.
        store.files.put(Folder.EXERCISES, "Case.json", invalid)
        assertEquals(SaveResult.REFUSED, repository.save(exercise("case")))

        assertContentEquals(invalid, contentOf(Folder.EXERCISES, "invalid.json"))
        assertContentEquals(exerciseJson("unreadable"), contentOf(Folder.EXERCISES, "unreadable.json"))
    }

    @Test
    fun reportsAFailedSaveAndRepairsWhatItLeft() = runTest {
        repository.refresh()
        store.recoveries = 0
        store.failingWrites = true

        assertEquals(SaveResult.FAILED, repository.save(exercise("x")))

        assertEquals(1, store.recoveries)
    }

    @Test
    fun aSaveInAVanishedFolderFails() = runTest {
        store.gone = true

        assertEquals(SaveResult.FAILED, repository.save(exercise("x")))
    }

    /** The store does not protect itself against parallel writes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun doesNothingElseWhileWriting() = runTest(UnconfinedTestDispatcher()) {
        repository.refresh()
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate
        launch { repository.save(exercise("first")) }
        val listingsWhileWriting = store.listings

        launch { repository.refresh() }
        launch { repository.save(exercise("second")) }

        assertEquals(listingsWhileWriting, store.listings)
        assertEquals(emptyList(), store.files.list(Folder.EXERCISES))
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("first.json", "second.json"), exerciseFiles())
    }

    @Test
    fun addsNewDocumentsAndShowsThem() = runTest {
        val plan = SafeImporter.read(
            bytes("valid/starter/plans/grundlagen.json").inputStream(),
            DocumentKind.PLAN,
        )

        assertTrue(repository.add(listOf(exercise("x"), assertIs<ImportResult.Accepted>(plan).document)))

        assertEquals(listOf("x.json"), exerciseFiles())
        assertEquals("grundlagen.json", library().plans.single().fileName)
    }

    /** SPEC 6.9: existing files are never overwritten, not even valid ones. */
    @Test
    fun addingLeavesExistingFilesAlone() = runTest {
        put("x", "mine")
        store.files.put(Folder.EXERCISES, "Y.json", "not json".toByteArray())

        assertTrue(repository.add(listOf(exercise("x", "theirs"), exercise("y"), exercise("z"))))

        assertContentEquals(exerciseJson("x", "mine"), contentOf(Folder.EXERCISES, "x.json"))
        assertEquals(listOf("Y.json", "x.json", "z.json"), exerciseFiles())
    }

    @Test
    fun addingReportsAFolderThatCannotBeWritten() = runTest {
        store.failingWrites = true

        assertFalse(repository.add(listOf(exercise("x"))))
    }

    // Deleting and the schedule (SPEC 6.2, 6.4, 4.10)

    private fun planJson(id: String, vararg exercises: String) = """
        {"format": 1, "kind": "plan", "id": "$id", "name": "Plan $id",
         "entries": [${exercises.joinToString { """{"exercise": "$it"}""" }}]}
    """.trimIndent().toByteArray()

    private fun putPlan(id: String, vararg exercises: String) =
        store.files.put(Folder.PLANS, "$id.json", planJson(id, *exercises.ifEmpty { arrayOf("x") }))

    private fun putSchedule(days: String) =
        store.files.put(null, "schedule.json", """{"format": 1, "kind": "schedule", "days": {$days}}""".toByteArray())

    private suspend fun scheduleBytes() = store.files.readSchedule { it.readBytes() }

    private fun scheduleDays() = (assertIs<LibraryFile.Valid<*>>(library().schedule).document as Schedule).days

    @Test
    fun deletesAnExerciseAndShowsTheRest() = runTest {
        put("x")
        put("y")
        repository.refresh()

        assertEquals(DeleteResult.DELETED, repository.deleteExercise("x"))

        assertEquals(listOf("y.json"), exerciseFiles())
        assertFalse(store.files.exists(Folder.EXERCISES, "x.json"))
    }

    @Test
    fun deletingAnExerciseThatIsGoneIsNotAnError() = runTest {
        assertEquals(DeleteResult.DELETED, repository.deleteExercise("gone"))
    }

    @Test
    fun deletingAnExerciseLeavesThePlansThatUseItAlone() = runTest {
        put("x")
        putPlan("p", "x")

        repository.deleteExercise("x")

        assertEquals(listOf("p.json"), library().plans.map { it.fileName })
    }

    @Test
    fun aFaultyFileCanBeDeletedByItsId() = runTest {
        store.files.put(Folder.EXERCISES, "broken.json", "not json".toByteArray())

        assertEquals(DeleteResult.DELETED, repository.deleteExercise("broken"))

        assertEquals(emptyList(), exerciseFiles())
    }

    @Test
    fun aFailedDeleteIsReportedAndTheFileStays() = runTest {
        put("x")
        repository.refresh()
        store.failingDeletes = true

        assertEquals(DeleteResult.FAILED, repository.deleteExercise("x"))
        assertEquals(DeleteResult.FAILED, repository.deletePlan("p"))

        assertEquals(listOf("x.json"), exerciseFiles())
    }

    @Test
    fun namesThePlansThatUseAnExercise() = runTest {
        putPlan("a", "x", "y")
        putPlan("b", "y")
        store.files.put(Folder.PLANS, "broken.json", "not json".toByteArray())
        repository.refresh()

        assertEquals(listOf("a"), library().plansUsing("x").map { it.id })
        assertEquals(listOf("a", "b"), library().plansUsing("y").map { it.id })
        assertEquals(emptyList(), library().plansUsing("z"))
    }

    @Test
    fun namesTheDaysOfAPlanInWeekOrder() = runTest {
        putSchedule(""""sun": "p", "tue": "q", "thu": "p", "fri": "p"""")
        repository.refresh()

        assertEquals(listOf(Weekday.THU, Weekday.FRI, Weekday.SUN), library().daysOf("p"))
        assertEquals(listOf(Weekday.TUE), library().daysOf("q"))
        assertEquals(emptyList(), library().daysOf("other"))
    }

    @Test
    fun noDaysWithoutAValidSchedule() = runTest {
        repository.refresh()
        assertEquals(emptyList(), library().daysOf("p"))

        store.files.put(null, "schedule.json", "not json".toByteArray())
        repository.refresh()
        assertEquals(emptyList(), library().daysOf("p"))
    }

    @Test
    fun deletingAPlanRemovesItsDaysFromTheSchedule() = runTest {
        putPlan("p")
        putPlan("q")
        putSchedule(""""tue": "p", "thu": "q", "sat": "p"""")
        repository.refresh()

        assertEquals(DeleteResult.DELETED, repository.deletePlan("p"))

        assertEquals(listOf("q.json"), library().plans.map { it.fileName })
        assertEquals(mapOf(Weekday.THU to "q"), scheduleDays())
        // Written in the file style (SPEC 4.1).
        assertEquals(
            "{\n  \"format\": 1,\n  \"kind\": \"schedule\",\n  \"days\": {\n    \"thu\": \"q\"\n  }\n}\n",
            scheduleBytes()!!.decodeToString(),
        )
    }

    @Test
    fun deletingAPlanCanLeaveTheReadingToTheCaller() = runTest {
        putPlan("p")
        repository.refresh()

        assertEquals(DeleteResult.DELETED, repository.deletePlan("p", refresh = false))
        assertEquals(listOf("p.json"), library().plans.map { it.fileName })

        repository.refresh()
        assertEquals(emptyList(), library().plans.map { it.fileName })
    }

    @Test
    fun deletingAPlanTouchesNoScheduleThatDoesNotUseIt() = runTest {
        putPlan("p")
        repository.refresh()

        assertEquals(DeleteResult.DELETED, repository.deletePlan("p"))
        // Not even created (SPEC 4.10).
        assertNull(scheduleBytes())

        putPlan("p")
        putSchedule(""""thu": "q"""")
        val before = scheduleBytes()!!
        repository.deletePlan("p")
        assertContentEquals(before, scheduleBytes())
    }

    /** SPEC 4.10: an invalid schedule is not overwritten until the user saves it in the editor. */
    @Test
    fun deletingAPlanKeepsAnInvalidSchedule() = runTest {
        putPlan("p")
        val invalid = "not json".toByteArray()
        store.files.put(null, "schedule.json", invalid)
        repository.refresh()

        assertEquals(DeleteResult.DELETED_SCHEDULE_KEPT, repository.deletePlan("p"))

        assertEquals(emptyList(), library().plans)
        assertContentEquals(invalid, scheduleBytes())
    }

    @Test
    fun deletingAPlanReportsAScheduleThatCannotBeWritten() = runTest {
        putPlan("p")
        putSchedule(""""tue": "p"""")
        repository.refresh()
        store.failingWrites = true

        assertEquals(DeleteResult.DELETED_SCHEDULE_KEPT, repository.deletePlan("p"))

        assertEquals(emptyList(), library().plans)
        assertEquals(mapOf(Weekday.TUE to "p"), scheduleDays())
    }

    private fun schedule(vararg days: Pair<Weekday, String>) = Schedule(mapOf(*days))

    @Test
    fun savesTheScheduleInFileStyleAndCreatesTheFile() = runTest {
        repository.refresh()

        assertEquals(SaveResult.SAVED, repository.saveSchedule(schedule(Weekday.MON to "a", Weekday.FRI to "b")))

        assertEquals(
            "{\n  \"format\": 1,\n  \"kind\": \"schedule\",\n  \"days\": {\n" +
                "    \"mon\": \"a\",\n    \"fri\": \"b\"\n  }\n}\n",
            scheduleBytes()!!.decodeToString(),
        )
        assertEquals(mapOf(Weekday.MON to "a", Weekday.FRI to "b"), scheduleDays())
    }

    @Test
    fun savesAnEmptyScheduleAsAFileWithoutDays() = runTest {
        putSchedule(""""mon": "a"""")
        repository.refresh()

        assertEquals(SaveResult.SAVED, repository.saveSchedule(schedule()))

        assertEquals(emptyMap(), scheduleDays())
    }

    @Test
    fun anInvalidScheduleIsOnlyReplacedOnRequest() = runTest {
        val invalid = "not json".toByteArray()
        store.files.put(null, "schedule.json", invalid)
        repository.refresh()

        assertEquals(SaveResult.REFUSED, repository.saveSchedule(schedule(Weekday.MON to "a")))
        assertContentEquals(invalid, scheduleBytes())

        assertEquals(SaveResult.SAVED, repository.saveSchedule(schedule(Weekday.MON to "a"), replaceInvalid = true))
        assertEquals(mapOf(Weekday.MON to "a"), scheduleDays())
    }

    @Test
    fun aFailedScheduleSaveIsReported() = runTest {
        repository.refresh()
        store.failingWrites = true

        assertEquals(SaveResult.FAILED, repository.saveSchedule(schedule(Weekday.MON to "a")))
    }

    // Creating (SPEC 6.2: a new exercise never replaces a file)

    @Test
    fun createsANewExerciseFile() = runTest {
        repository.refresh()

        assertEquals(CreateResult.CREATED, repository.create(exercise("x", "new")))

        assertEquals(listOf("x.json"), exerciseFiles())
        assertEquals(listOf("new"), names())
    }

    @Test
    fun neverReplacesAFileWhenCreating() = runTest {
        put("x", "mine")
        val invalid = "not json".toByteArray()
        store.files.put(Folder.EXERCISES, "broken.json", invalid)
        store.files.put(Folder.EXERCISES, "Case.json", invalid)
        repository.refresh()

        assertEquals(CreateResult.EXISTS, repository.create(exercise("x", "theirs")))
        assertEquals(CreateResult.EXISTS, repository.create(exercise("broken")))
        assertEquals(CreateResult.EXISTS, repository.create(exercise("case")))

        assertContentEquals(exerciseJson("x", "mine"), contentOf(Folder.EXERCISES, "x.json"))
        assertContentEquals(invalid, contentOf(Folder.EXERCISES, "broken.json"))
    }

    /** A file that arrived from outside (Syncthing) after the library was read and the form was checked. */
    @Test
    fun noticesAFileThatAppearedSinceTheLastReading() = runTest {
        repository.refresh()
        put("x", "arrived meanwhile")

        assertEquals(CreateResult.EXISTS, repository.create(exercise("x", "mine")))

        assertContentEquals(exerciseJson("x", "arrived meanwhile"), contentOf(Folder.EXERCISES, "x.json"))
    }

    @Test
    fun aFailedCreationIsReportedAndRepaired() = runTest {
        repository.refresh()
        store.recoveries = 0
        store.failingWrites = true

        assertEquals(CreateResult.FAILED, repository.create(exercise("x")))

        assertEquals(1, store.recoveries)
        assertEquals(emptyList(), exerciseFiles())
    }

    // Closing an editor must not wait for the folder to be read again: the caller refreshes later.

    @Test
    fun createsWithoutReadingTheFolderAgainOnRequest() = runTest {
        repository.refresh()
        store.listings = 0

        assertEquals(CreateResult.CREATED, repository.create(exercise("x"), refresh = false))

        // Written, but the library does not know it yet; only the existence check listed the folder.
        assertEquals(1, store.listings)
        assertEquals(emptyList(), exerciseFiles())
        repository.refresh()
        assertEquals(listOf("x.json"), exerciseFiles())
    }

    @Test
    fun savesWithoutReadingTheFolderAgainOnRequest() = runTest {
        put("x", "old")
        repository.refresh()

        assertEquals(SaveResult.SAVED, repository.save(exercise("x", "new"), refresh = false))

        assertEquals("old", (library().exercises.single() as LibraryFile.Valid).document.name)
        repository.refresh()
        assertEquals("new", (library().exercises.single() as LibraryFile.Valid).document.name)
    }

    @Test
    fun deletesWithoutReadingTheFolderAgainOnRequest() = runTest {
        put("x")
        repository.refresh()

        assertEquals(DeleteResult.DELETED, repository.deleteExercise("x", refresh = false))

        assertEquals(listOf("x.json"), exerciseFiles())
        repository.refresh()
        assertEquals(emptyList(), exerciseFiles())
    }

    // Plans are created and saved like exercises (SPEC 6.4)

    private fun plan(id: String, name: String = "Plan") = Plan(id, name, listOf(PlanEntry("x")))

    private fun planFiles() = library().plans.map { it.fileName }

    @Test
    fun createsANewPlanFileAndNeverReplacesOne() = runTest {
        store.files.put(Folder.PLANS, "taken.json", "not json".toByteArray())
        repository.refresh()

        assertEquals(CreateResult.CREATED, repository.create(plan("new")))
        assertEquals(CreateResult.EXISTS, repository.create(plan("taken")))

        assertEquals(setOf("new.json", "taken.json"), planFiles().toSet())
        assertContentEquals("not json".toByteArray(), contentOf(Folder.PLANS, "taken.json"))
    }

    @Test
    fun savesAPlanWithoutReadingTheFolderAgainOnRequest() = runTest {
        putPlan("p", "x")
        repository.refresh()
        store.listings = 0

        assertEquals(SaveResult.SAVED, repository.save(plan("p", "Renamed"), refresh = false))

        assertTrue(String(contentOf(Folder.PLANS, "p.json")).contains("Renamed"))
        // The library does not know it yet; the caller reads the folder later.
        assertTrue(assertIs<LibraryFile.Valid<Plan>>(library().plans.single()).document.name != "Renamed")
    }

    /** SPEC §7: the start page can be used before a large library is read. */
    @Test
    fun theStartGetsThePlansAndTheirExercisesBeforeTheRestIsRead() = runTest(UnconfinedTestDispatcher()) {
        val store = RecordingStore()
        for (id in listOf("used", "unused")) {
            store.files.put(
                Folder.EXERCISES,
                "$id.json",
                """{"format": 1, "kind": "exercise", "id": "$id", "name": "$id", "category": "warmup",
                    "duration": "5m"}""".toByteArray(),
            )
        }
        store.files.put(
            Folder.PLANS,
            "p.json",
            """{"format": 1, "kind": "plan", "id": "p", "name": "P", "entries": [{"exercise": "used"}]}"""
                .toByteArray(),
        )
        store.held = setOf("unused.json")
        val repository = LibraryRepository(store)
        val refresh = launch { repository.refresh() }

        val early = assertIs<LibraryState.Loaded>(repository.start.first { it != LibraryState.Loading })
        assertEquals(listOf("used.json"), early.library.exercises.map { it.fileName })
        assertEquals(1, early.library.plans.size)
        // Whoever changes files must not take this for the whole folder.
        assertEquals(LibraryState.Loading, repository.state.value)

        store.release.complete(Unit)
        refresh.join()
        // Each folder is listed once, listing takes time as well.
        assertEquals(2, store.listings)
        val whole = repository.start.first()
        assertEquals(repository.state.value, whole)
        assertEquals(2, assertIs<LibraryState.Loaded>(whole).library.exercises.size)
    }
}
