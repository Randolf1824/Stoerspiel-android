// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.FileNotFoundException
import java.time.LocalDate
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What every store has to do (SPEC 5.1). */
abstract class DocumentTreeStoreContract {
    protected abstract val store: DocumentTreeStore

    /** Puts a file there without going through the store. [folder] `null` is the data folder itself. */
    protected abstract fun put(folder: Folder?, name: String, content: ByteArray)

    /** Looks for a file without going through the store, which hides temporary files. */
    protected abstract fun exists(folder: Folder?, name: String): Boolean

    private val long = "a long first version".toByteArray()
    private val short = "short".toByteArray()

    private suspend fun entry(folder: Folder, name: String) = store.list(folder).single { it.name == name }

    private suspend fun content(folder: Folder, name: String) = store.read(entry(folder, name)) { it.readBytes() }

    private suspend fun names(folder: Folder) = store.list(folder).map { it.name }.sorted()

    private suspend fun content(target: WriteTarget) = store.find(target)?.let { store.read(it) { s -> s.readBytes() } }

    private val day = LocalDate.of(2026, 12, 24)
    private val json = WriteTarget.HistoryJson(day)
    private val csv = WriteTarget.HistoryCsv(day)

    @Test
    fun anEmptyFolderListsNothing() = runTest {
        assertEquals(emptyList(), store.list(Folder.EXERCISES))
        assertEquals(emptyList(), store.list(Folder.PLANS))
        assertNull(store.scheduleEntry())
        assertNull(store.readSchedule { it.readBytes() })
    }

    @Test
    fun writesExercisesAndPlansToTheirFolders() = runTest {
        store.write(WriteTarget.Exercise("falkenberg"), long)
        store.write(WriteTarget.Plan("grundlagen"), short)

        assertEquals(listOf("falkenberg.json"), names(Folder.EXERCISES))
        assertEquals(listOf("grundlagen.json"), names(Folder.PLANS))
        assertContentEquals(long, content(Folder.EXERCISES, "falkenberg.json"))
        assertEquals(long.size.toLong(), store.list(Folder.EXERCISES).single().size)
    }

    @Test
    fun overwritingWithShorterContentLeavesNothingBehind() = runTest {
        store.write(WriteTarget.Exercise("x"), long)
        store.write(WriteTarget.Exercise("x"), short)

        assertContentEquals(short, content(Folder.EXERCISES, "x.json"))
        assertEquals(listOf("x.json"), names(Folder.EXERCISES))
    }

    @Test
    fun keepsTheScheduleInTheDataFolder() = runTest {
        store.write(WriteTarget.Schedule, long)
        store.write(WriteTarget.Schedule, short)

        assertContentEquals(short, store.readSchedule { it.readBytes() })
        val entry = store.scheduleEntry()
        assertEquals("schedule.json" to short.size.toLong(), entry?.name to entry?.size)
        assertEquals(emptyList(), store.list(Folder.EXERCISES))
    }

    @Test
    fun deletesAndToleratesMissingFiles() = runTest {
        store.write(WriteTarget.Exercise("x"), short)
        store.write(WriteTarget.Schedule, short)

        store.delete(WriteTarget.Exercise("x"))
        store.delete(WriteTarget.Exercise("x"))
        store.delete(WriteTarget.Schedule)
        store.delete(WriteTarget.Plan("never-there"))

        assertEquals(emptyList(), store.list(Folder.EXERCISES))
        assertNull(store.scheduleEntry())
    }

    /** Conflict copies have to reach the importer, which reports them (SPEC 4.9). */
    @Test
    fun listsEveryJsonFileWhateverItsName() = runTest {
        put(Folder.EXERCISES, "x.json", short)
        put(Folder.EXERCISES, "x.sync-conflict-20261213-101500.json", short)
        put(Folder.EXERCISES, "Upper Case.JSON", short)
        put(Folder.EXERCISES, "x.json.tmp", short)
        put(Folder.EXERCISES, "notes.txt", short)

        assertEquals(
            listOf("Upper Case.JSON", "x.json", "x.sync-conflict-20261213-101500.json"),
            names(Folder.EXERCISES),
        )
        assertContentEquals(short, content(Folder.EXERCISES, "x.sync-conflict-20261213-101500.json"))
    }

    /** Syncthing may remove a file between listing and reading it. */
    @Test
    fun aFileDeletedAfterListingCannotBeRead() = runTest {
        store.write(WriteTarget.Exercise("x"), short)
        val listed = entry(Folder.EXERCISES, "x.json")
        store.delete(WriteTarget.Exercise("x"))

        assertFailsWith<FileNotFoundException> { store.read(listed) { it.readBytes() } }
    }

    @Test
    fun reportsWhenAFileChanged() = runTest {
        put(Folder.PLANS, "p.json", short)

        assertTrue(store.list(Folder.PLANS).single().lastModified > 0)
    }

    /** A write is interrupted between removing the old file and renaming the new one. */
    @Test
    fun aLeftOverWriteWithoutItsFileTakesItsPlace() = runTest {
        put(Folder.EXERCISES, "x.json.tmp", long)
        put(Folder.PLANS, "p.json.tmp", short)
        put(null, "schedule.json.tmp", short)

        store.recoverInterruptedWrites()

        assertContentEquals(long, content(Folder.EXERCISES, "x.json"))
        assertContentEquals(short, content(Folder.PLANS, "p.json"))
        assertContentEquals(short, store.readSchedule { it.readBytes() })
        assertFalse(exists(Folder.EXERCISES, "x.json.tmp"))
        assertFalse(exists(Folder.PLANS, "p.json.tmp"))
        assertFalse(exists(null, "schedule.json.tmp"))
    }

    /** The write stopped before the old file was touched, so the temporary file may be incomplete. */
    @Test
    fun aLeftOverWriteNextToItsFileIsRemoved() = runTest {
        put(Folder.EXERCISES, "x.json", long)
        put(Folder.EXERCISES, "x.json.tmp", short)
        put(null, "schedule.json", long)
        put(null, "schedule.json.tmp", short)

        store.recoverInterruptedWrites()

        assertContentEquals(long, content(Folder.EXERCISES, "x.json"))
        assertContentEquals(long, store.readSchedule { it.readBytes() })
        assertFalse(exists(Folder.EXERCISES, "x.json.tmp"))
        assertFalse(exists(null, "schedule.json.tmp"))
    }

    /** Only names the app writes itself are touched (SPEC 4.9). Syncthing and editors have their own. */
    @Test
    fun leavesOtherTemporaryFilesAlone() = runTest {
        val others = listOf(
            Folder.EXERCISES to "x (1).json.tmp",
            Folder.EXERCISES to ".syncthing.x.json.tmp",
            Folder.EXERCISES to "notes.tmp",
            Folder.EXERCISES to "Upper.json.tmp",
            Folder.PLANS to "schedule.tmp",
            null to "x.json.tmp",
        )
        for ((folder, name) in others) put(folder, name, short)

        store.recoverInterruptedWrites()

        for ((folder, name) in others) assertTrue(exists(folder, name), name)
        assertEquals(emptyList(), store.list(Folder.EXERCISES))
    }

    @Test
    fun thereIsNothingToRecoverInAnEmptyFolder() = runTest {
        store.recoverInterruptedWrites()

        assertEquals(emptyList(), store.list(Folder.EXERCISES))
    }

    /** SPEC 5.2: the files in `history/` are named after the day, and keep exactly that name. */
    @Test
    fun writesTheExportToItsFolder() = runTest {
        store.write(json, long)
        store.write(csv, long)
        store.write(csv, short)

        assertTrue(exists(Folder.HISTORY, "training-log-2026-12-24.json"))
        assertTrue(exists(Folder.HISTORY, "training-log-2026-12-24.csv"))
        assertContentEquals(long, content(json))
        assertContentEquals(short, content(csv))
        // Only what can be imported is listed.
        assertEquals(listOf("training-log-2026-12-24.json"), names(Folder.HISTORY))
        assertEquals(emptyList(), store.list(Folder.EXERCISES) + store.list(Folder.PLANS))
    }

    @Test
    fun findsOnlyTheVeryFile() = runTest {
        assertNull(store.find(csv))
        assertNull(store.find(WriteTarget.Schedule))
        put(Folder.HISTORY, "training-log-2026-12-23.csv", short)
        put(Folder.HISTORY, "training-log-2026-12-24.csv.tmp", short)
        put(Folder.PLANS, "training-log-2026-12-24.csv", short)
        assertNull(store.find(csv))

        store.write(csv, long)
        store.write(WriteTarget.Exercise("x"), short)
        store.write(WriteTarget.Schedule, short)

        assertEquals("training-log-2026-12-24.csv" to long.size.toLong(), store.find(csv)?.let { it.name to it.size })
        assertEquals("x.json", store.find(WriteTarget.Exercise("x"))?.name)
        assertEquals(SCHEDULE_FILE, store.find(WriteTarget.Schedule)?.name)
    }

    @Test
    fun deletesAnExport() = runTest {
        store.delete(csv)
        store.write(json, long)
        store.write(csv, long)

        store.delete(csv)

        assertNull(store.find(csv))
        assertContentEquals(long, content(json))
    }

    @Test
    fun recoversAnInterruptedExport() = runTest {
        put(Folder.HISTORY, "training-log-2026-12-24.json.tmp", long)
        put(Folder.HISTORY, "training-log-2026-12-24.csv", long)
        put(Folder.HISTORY, "training-log-2026-12-24.csv.tmp", short)

        store.recoverInterruptedWrites()

        assertContentEquals(long, content(json))
        assertContentEquals(long, content(csv))
        assertFalse(exists(Folder.HISTORY, "training-log-2026-12-24.json.tmp"))
        assertFalse(exists(Folder.HISTORY, "training-log-2026-12-24.csv.tmp"))
    }

    /** Neither an id nor a day that does not exist names a file of the app here, and an export only does here. */
    @Test
    fun leavesOtherTemporaryFilesNextToTheExportsAlone() = runTest {
        val others = listOf(
            Folder.HISTORY to "falkenberg.json.tmp",
            Folder.HISTORY to "training-log-2026-02-30.json.tmp",
            Folder.HISTORY to "training-log-2026-12-24.txt.tmp",
            Folder.HISTORY to ".syncthing.training-log-2026-12-24.json.tmp",
            Folder.PLANS to "training-log-2026-12-24.csv.tmp",
        )
        for ((folder, name) in others) put(folder, name, short)

        store.recoverInterruptedWrites()

        for ((folder, name) in others) assertTrue(exists(folder, name), name)
    }

    /** Years beyond four digits would be written with a sign. */
    @Test
    fun refusesDaysThatGiveNoFileName() {
        for (date in listOf(LocalDate.of(10_000, 1, 1), LocalDate.of(-1, 1, 1))) {
            assertFailsWith<IllegalArgumentException> { WriteTarget.HistoryJson(date) }
            assertFailsWith<IllegalArgumentException> { WriteTarget.HistoryCsv(date) }
        }
    }

    /** Only validated ids become file names (SPEC 4.9). */
    @Test
    fun refusesIdsThatAreNoFileNames() {
        for (id in listOf("", "..", "../x", "a/b", "A", "x.json")) {
            assertFailsWith<IllegalArgumentException>(id) { WriteTarget.Exercise(id) }
            assertFailsWith<IllegalArgumentException>(id) { WriteTarget.Plan(id) }
        }
    }
}
