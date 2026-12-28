// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.data.undo.Undo
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.library.BrokenRow
import de.rholab.stoerspiel.ui.screens.library.LibraryFailure
import de.rholab.stoerspiel.ui.screens.library.LibraryQuestion
import de.rholab.stoerspiel.ui.screens.library.ExerciseRow
import de.rholab.stoerspiel.ui.screens.library.LibraryAction
import de.rholab.stoerspiel.ui.screens.library.LibraryStatus
import de.rholab.stoerspiel.ui.screens.library.LibraryTab
import de.rholab.stoerspiel.ui.screens.library.PlanRow
import de.rholab.stoerspiel.ui.screens.library.Problem
import de.rholab.stoerspiel.ui.screens.library.QuestionKind
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.data.settings.MemoryLeftHandedStore
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private class FolderStore(
    val files: InMemoryDocumentTreeStore = InMemoryDocumentTreeStore(),
) : DocumentTreeStore by files {
    var gone = false

    override suspend fun list(folder: Folder) = if (gone) throw IOException("gone") else files.list(folder)
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class LibraryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val first = Uri.parse("content://provider/tree/first")
    private val second = Uri.parse("content://provider/tree/second")
    private val stores = mutableMapOf<Uri, FolderStore>()

    private fun store(folder: Uri) = stores.getOrPut(folder) { FolderStore() }

    private fun viewModel() = LibraryViewModel { LibraryRepository(store(it)) }

    private fun opened() = viewModel().apply { open(first) }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun exercise(
        id: String,
        name: String,
        category: String = "technique",
        switch: Boolean = false,
        more: String = "",
        folder: Uri = first,
    ) {
        val json = """{"format": 1, "kind": "exercise", "id": "$id", "name": "$name", "category": "$category",
            "duration": "3m", "player_switch": $switch$more}"""
        store(folder).files.put(Folder.EXERCISES, "$id.json", json.toByteArray())
    }

    private fun starter() {
        val testdata = File(System.getProperty("testdata.dir"), "valid/starter")
        for (folder in Folder.entries) {
            for (file in File(testdata, folder.directory).listFiles().orEmpty()) {
                store(first).files.put(folder, file.name, file.readBytes())
            }
        }
    }

    private val LibraryViewModel.exerciseNames get() = state.value.exercises.map { it.name }

    private val offered = mutableListOf<Undo>()

    private fun undoable() =
        LibraryViewModel(leftHanded, offerUndo = { offered += it }) { LibraryRepository(store(it)) }
            .apply { open(first) }

    private val leftHanded = MemoryLeftHandedStore()

    private fun file(folder: Folder, name: String) =
        runBlocking {
        val target = store(first).files.list(folder).find { it.name == name }
        target?.let { entry -> store(first).files.read(entry) { it.readBytes() }.toString(Charsets.UTF_8) }
    }

    /** SPEC 6.1: a deletion can be taken back. */
    @Test
    fun aDeletedExerciseCanBeRestored() = runTest(dispatcher) {
        exercise("a", "A")
        val viewModel = undoable()

        viewModel.onAction(LibraryAction.AskDelete("a"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        assertEquals(emptyList<String>(), viewModel.exerciseNames)

        assertEquals("A", offered.single().name)
        assertTrue(offered.single().restore())
        assertEquals(listOf("A"), viewModel.exerciseNames)
    }

    @Test
    fun restoringNeverReplacesAFile() = runTest(dispatcher) {
        exercise("a", "A")
        val viewModel = undoable()
        viewModel.onAction(LibraryAction.AskDelete("a"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        exercise("a", "Another")

        assertFalse(offered.single().restore())

        assertTrue(file(Folder.EXERCISES, "a.json")!!.contains("Another"))
    }

    @Test
    fun aDeletedPlanGetsItsFreeDaysAndItsLeftHandersBack() = runTest(dispatcher) {
        starter()
        store(first).files.put(
            null,
            "schedule.json",
            """{"format": 1, "kind": "schedule", "days": {"mon": "grundlagen", "fri": "grundlagen"}}""".toByteArray(),
        )
        leftHanded.setLeftHanded("grundlagen", "falkenberg", Handedness(leftA = true))
        val viewModel = undoable()
        viewModel.onAction(LibraryAction.AskDeletePlan("grundlagen"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        // Friday is taken meanwhile.
        store(first).files.put(
            null,
            "schedule.json",
            """{"format": 1, "kind": "schedule", "days": {"fri": "other"}}""".toByteArray(),
        )

        assertTrue(offered.single().restore())

        assertNotNull(file(Folder.PLANS, "grundlagen.json"))
        val days = runBlocking { store(first).files.readSchedule { it.readBytes().toString(Charsets.UTF_8) } }!!
        assertTrue(days.contains(""""mon": "grundlagen""""))
        assertTrue(days.contains(""""fri": "other""""))
        assertEquals(
            mapOf("falkenberg" to Handedness(leftA = true)),
            leftHanded.leftHanded("grundlagen").first(),
        )
    }

    /** The schedule can have changed from outside since the library was read, as by Syncthing. */
    @Test
    fun theDaysComeFromTheFileThatIsChanged() = runTest(dispatcher) {
        starter()
        val viewModel = undoable()
        store(first).files.put(
            null,
            "schedule.json",
            """{"format": 1, "kind": "schedule", "days": {"mon": "grundlagen"}}""".toByteArray(),
        )
        viewModel.onAction(LibraryAction.AskDeletePlan("grundlagen"))
        viewModel.onAction(LibraryAction.ConfirmDelete)

        assertTrue(offered.single().restore())

        val days = runBlocking { store(first).files.readSchedule { it.readBytes().toString(Charsets.UTF_8) } }!!
        assertTrue(days.contains(""""mon": "grundlagen""""))
    }

    @Test
    fun isLoadingUntilAFolderIsOpened() = runTest(dispatcher) {
        exercise("a", "A")
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(LibraryStatus.LOADING, awaitItem().status)
            viewModel.open(first)
            assertEquals(listOf("A"), expectMostRecentItem().exercises.map { it.name })
        }
    }

    @Test
    fun showsExercisesWithTheirEffectiveDuration() = runTest(dispatcher) {
        exercise("b", "Beta", category = "footwork", switch = true)
        exercise("a", "alpha")

        val viewModel = opened()

        assertEquals(LibraryStatus.READY, viewModel.state.value.status)
        assertEquals(
            listOf(
                ExerciseRow("a", "alpha", Category.TECHNIQUE, "03:00"),
                ExerciseRow("b", "Beta", Category.FOOTWORK, "06:00"),
            ),
            viewModel.state.value.exercises,
        )
    }

    @Test
    fun aRowCarriesTheDrawingOfItsExercise() = runTest(dispatcher) {
        exercise("a", "A", more = """, "diagram": {"arrows": [{"from": [0, -100], "to": [0, 100]}]}""")

        val row = opened().state.value.exercises.single()

        assertEquals(Point(0, 100), row.diagram?.arrows?.single()?.to)
    }

    @Test
    fun showsPlansWithTheNumberOfMissingExercises() = runTest(dispatcher) {
        starter()
        store(first).files.delete(de.rholab.stoerspiel.data.storage.WriteTarget.Exercise("falkenberg"))

        val viewModel = opened()

        assertEquals(
            PlanRow("grundlagen", "Grundlagen", entries = 1, missing = 1),
            viewModel.state.value.plans.single { it.id == "grundlagen" },
        )
    }

    @Test
    fun showsBrokenFilesWithTheirFirstProblem() = runTest(dispatcher) {
        val json = """{"format": 1, "kind": "exercise", "id": "x", "name": "", "category": "nothing",
            "duration": "1s"}"""
        store(first).files.put(Folder.EXERCISES, "x.json", json.toByteArray())
        store(first).files.put(Folder.PLANS, "evil‮.json", "{".toByteArray())

        val state = opened().state.value

        assertEquals(
            listOf(
                BrokenRow(
                    "x.json",
                    Problem("string.length", 1, 54, "name", more = 2, args = mapOf("min" to "1", "max" to "80")),
                ),
            ),
            state.brokenExercises,
        )
        assertEquals("evil\\u202E.json", state.brokenPlans.single().fileName)
    }

    @Test
    fun searchesFiltersAndSorts() = runTest(dispatcher) {
        exercise("a", "Falkenberg", category = "footwork")
        exercise("b", "Flip", category = "serve_return", more = ", \"rubbers\": [\"anti\"]")
        exercise("c", "Block", more = ", \"play_styles\": [\"defender\"]")
        store(first).files.put(Folder.EXERCISES, "broken.json", "{".toByteArray())
        val viewModel = opened()

        viewModel.onAction(LibraryAction.Search("f"))
        assertEquals(listOf("Falkenberg", "Flip"), viewModel.exerciseNames)
        // Broken files stay visible, whatever is searched for.
        assertEquals(1, viewModel.state.value.brokenExercises.size)

        viewModel.onAction(LibraryAction.ToggleCategory(Category.FOOTWORK))
        assertEquals(listOf("Falkenberg"), viewModel.exerciseNames)
        assertEquals(setOf(Category.FOOTWORK), viewModel.state.value.categories)

        viewModel.onAction(LibraryAction.ToggleCategory(Category.FOOTWORK))
        viewModel.onAction(LibraryAction.Search(""))
        viewModel.onAction(LibraryAction.SortBy(LibrarySort.CATEGORY))
        assertEquals(listOf("Falkenberg", "Block", "Flip"), viewModel.exerciseNames)
        assertEquals(LibrarySort.CATEGORY, viewModel.state.value.sort)

        viewModel.onAction(LibraryAction.TogglePlayStyle(de.rholab.stoerspiel.core.model.PlayStyle.ATTACKER))
        viewModel.onAction(LibraryAction.ToggleRubber(de.rholab.stoerspiel.core.model.Rubber.LONG_PIPS))
        assertEquals(listOf("Falkenberg"), viewModel.exerciseNames)
    }

    @Test
    fun remembersTheTabAndTheOpenFilters() = runTest(dispatcher) {
        val viewModel = opened()

        viewModel.onAction(LibraryAction.SelectTab(LibraryTab.PLANS))
        viewModel.onAction(LibraryAction.ToggleFilters)

        assertEquals(LibraryTab.PLANS, viewModel.state.value.tab)
        assertEquals(true, viewModel.state.value.filtersOpen)
    }

    @Test
    fun seesChangesAfterARefresh() = runTest(dispatcher) {
        val viewModel = opened()
        exercise("a", "A")

        viewModel.refresh()

        assertEquals(listOf("A"), viewModel.exerciseNames)
    }

    @Test
    fun showsTheContentOfAnotherFolder() = runTest(dispatcher) {
        exercise("a", "First")
        exercise("b", "Second", folder = second)
        val viewModel = opened()

        viewModel.open(second)

        assertEquals(listOf("Second"), viewModel.exerciseNames)
    }

    @Test
    fun openingTheSameFolderReadsItAgain() = runTest(dispatcher) {
        val viewModel = opened()
        exercise("a", "A")

        viewModel.open(first)

        assertEquals(listOf("A"), viewModel.exerciseNames)
    }

    @Test
    fun reportsAFolderThatCannotBeRead() = runTest(dispatcher) {
        store(first).gone = true

        val viewModel = opened()

        assertEquals(LibraryStatus.FAILED, viewModel.state.value.status)
    }

    /** Opening an editor is for the navigation; the view of the library stays as it is. */
    @Test
    fun actionsForTheNavigationChangeNothing() = runTest(dispatcher) {
        val vm = opened()
        val before = vm.state.value

        vm.onAction(LibraryAction.OpenExercise("x"))
        vm.onAction(LibraryAction.NewExercise)
        vm.onAction(LibraryAction.ShareExercise("x"))
        vm.onAction(LibraryAction.SharePlan("x"))

        assertEquals(before, vm.state.value)
    }

    // Copying and deleting from the list (SPEC 6.1)

    private fun plan(id: String, name: String, exercise: String) {
        val json = """{"format": 1, "kind": "plan", "id": "$id", "name": "$name", "entries": [{"exercise": "$exercise"}]}"""
        store(first).files.put(Folder.PLANS, "$id.json", json.toByteArray())
    }

    private suspend fun files() = store(first).files.list(Folder.EXERCISES).map { it.name }.sorted()

    @Test
    fun askingToCopyNamesTheExerciseAndWritesNothing() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskCopy("a"))

        assertEquals(LibraryQuestion(QuestionKind.COPY, "a", "Alpha"), viewModel.state.value.question)
        assertEquals(listOf("a.json"), files())
    }

    @Test
    fun confirmingTheCopyCreatesItAtOnceAndShowsIt() = runTest(dispatcher) {
        exercise("a", "Alpha", switch = true)
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskCopy("a"))
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        advanceUntilIdle()

        assertEquals(listOf("a.json", "alpha-kopie.json"), files())
        assertNull(viewModel.state.value.question)
        assertNull(viewModel.state.value.failure)
        assertEquals(listOf("Alpha", "Alpha (Kopie)"), viewModel.exerciseNames)
        // Everything else is copied, also the player switch: the copy takes as long as the original.
        assertEquals("06:00", viewModel.state.value.exercises[1].duration)
    }

    @Test
    fun theCopyAvoidsIdsOfAllFilesInTheFolder() = runTest(dispatcher) {
        exercise("a", "Alpha")
        store(first).files.put(Folder.EXERCISES, "alpha-kopie.json", "broken".toByteArray())
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskCopy("a"))
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        advanceUntilIdle()

        assertEquals(listOf("a.json", "alpha-kopie-2.json", "alpha-kopie.json"), files())
    }

    @Test
    fun confirmingTwiceCopiesOnce() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskCopy("a"))
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        advanceUntilIdle()

        assertEquals(listOf("a.json", "alpha-kopie.json"), files())
    }

    @Test
    fun theDeleteQuestionNamesThePlansThatUseTheExercise() = runTest(dispatcher) {
        exercise("a", "Alpha")
        plan("grundlagen", "Grundlagen", "a")
        plan("andere", "Andere", "etwas-anderes")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskDelete("a"))

        assertEquals(
            LibraryQuestion(QuestionKind.DELETE, "a", "Alpha", listOf("Grundlagen")),
            viewModel.state.value.question,
        )
        assertEquals(listOf("a.json"), files())
    }

    @Test
    fun confirmingDeletesTheFile() = runTest(dispatcher) {
        exercise("a", "Alpha")
        exercise("b", "Beta")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskDelete("a"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        advanceUntilIdle()

        assertEquals(listOf("b.json"), files())
        assertEquals(listOf("Beta"), viewModel.exerciseNames)
        assertNull(viewModel.state.value.question)
    }

    // Plans (SPEC 6.1, 6.4)

    private fun plan(id: String) = store(first).files.put(
        Folder.PLANS,
        "$id.json",
        """{"format": 1, "kind": "plan", "id": "$id", "name": "Plan $id", "entries": [{"exercise": "a"}]}"""
            .toByteArray(),
    )

    private fun schedule(days: String) = store(first).files.put(
        null,
        "schedule.json",
        """{"format": 1, "kind": "schedule", "days": {$days}}""".toByteArray(),
    )

    @Test
    fun deletingAPlanAsksFirstAndNamesItsDays() = runTest(dispatcher) {
        plan("p")
        schedule(""""thu": "p", "mon": "p", "tue": "other"""")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskDeletePlan("p"))

        assertEquals(
            LibraryQuestion(QuestionKind.DELETE_PLAN, "p", "Plan p", days = listOf(Weekday.MON, Weekday.THU)),
            viewModel.state.value.question,
        )
        assertTrue(store(first).files.exists(Folder.PLANS, "p.json"))
    }

    @Test
    fun confirmingDeletesThePlanItsDaysAndItsLeftHanders() = runTest(dispatcher) {
        plan("p")
        schedule(""""thu": "p"""")
        val hands = MemoryLeftHandedStore().apply { setLeftHanded("p", "a", Handedness(leftA = true)) }
        val viewModel = LibraryViewModel(hands) { LibraryRepository(store(it)) }.apply { open(first) }

        viewModel.onAction(LibraryAction.AskDeletePlan("p"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        advanceUntilIdle()

        assertFalse(store(first).files.exists(Folder.PLANS, "p.json"))
        assertFalse("\"p\"" in store(first).files.readSchedule { it.readBytes() }!!.decodeToString())
        assertEquals(emptyMap(), hands.leftHanded("p").first())
        assertNull(viewModel.state.value.failure)
    }

    @Test
    fun aPlanThatCannotBeDeletedIsReported() = runTest(dispatcher) {
        plan("p")
        val failing = object : DocumentTreeStore by store(first) {
            override suspend fun delete(target: WriteTarget) = throw IOException("cannot delete")
        }
        val viewModel = LibraryViewModel { LibraryRepository(failing) }.apply { open(first) }

        viewModel.onAction(LibraryAction.AskDeletePlan("p"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        advanceUntilIdle()

        assertEquals(LibraryFailure.DELETE_PLAN, viewModel.state.value.failure)
        assertTrue(store(first).files.exists(Folder.PLANS, "p.json"))
    }

    @Test
    fun onlyTheAskedQuestionCanBeConfirmed() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.ConfirmDelete)
        viewModel.onAction(LibraryAction.AskCopy("a"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        viewModel.onAction(LibraryAction.DismissQuestion)
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        advanceUntilIdle()

        assertEquals(listOf("a.json"), files())
        assertNull(viewModel.state.value.question)
    }

    @Test
    fun anExerciseThatIsNotThereIsNotAskedAbout() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val viewModel = opened()

        viewModel.onAction(LibraryAction.AskDelete("gone"))

        assertNull(viewModel.state.value.question)
    }

    @Test
    fun anotherFolderDropsTheQuestion() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val viewModel = opened()
        viewModel.onAction(LibraryAction.AskDelete("a"))

        viewModel.open(second)

        assertNull(viewModel.state.value.question)
    }

    @Test
    fun aFailedDeleteOrCopyIsReportedUntilTheNextQuestion() = runTest(dispatcher) {
        exercise("a", "Alpha")
        val failing = object : DocumentTreeStore by store(first) {
            override suspend fun delete(target: WriteTarget) = throw IOException("cannot delete")

            override suspend fun write(target: WriteTarget, content: ByteArray) = throw IOException("cannot write")
        }
        val viewModel = LibraryViewModel { LibraryRepository(failing) }.apply { open(first) }

        viewModel.onAction(LibraryAction.AskDelete("a"))
        viewModel.onAction(LibraryAction.ConfirmDelete)
        advanceUntilIdle()
        assertEquals(LibraryFailure.DELETE, viewModel.state.value.failure)

        viewModel.onAction(LibraryAction.AskCopy("a"))
        assertNull(viewModel.state.value.failure)
        viewModel.onAction(LibraryAction.ConfirmCopy("(Kopie)"))
        advanceUntilIdle()
        assertEquals(LibraryFailure.COPY, viewModel.state.value.failure)
        assertEquals(listOf("a.json"), files())
    }
}
