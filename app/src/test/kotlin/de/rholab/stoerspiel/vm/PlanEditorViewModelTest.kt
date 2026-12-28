// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.editing.PlanField
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.settings.MemoryLeftHandedStore
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.HeldBackStore
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorAction
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The plan editor (SPEC 6.4): what it shows of a plan, and saving. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PlanEditorViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun exercise(id: String, name: String, duration: String, switch: Boolean = false) = files.put(
        Folder.EXERCISES,
        "$id.json",
        """{"format": 1, "kind": "exercise", "id": "$id", "name": "$name", "category": "technique",
            "duration": "$duration", "player_switch": $switch}""".toByteArray(),
    )

    private fun plan(id: String, name: String, entries: String) = files.put(
        Folder.PLANS,
        "$id.json",
        """{"format": 1, "kind": "plan", "id": "$id", "name": "$name", "entries": [$entries]}""".toByteArray(),
    )

    private suspend fun editor(id: String?, countdown: Duration? = Duration(5)): PlanEditorViewModel {
        repository.refresh()
        return PlanEditorViewModel(repository, id, flowOf(countdown))
    }

    private val PlanEditorViewModel.current get() = state.value

    private suspend fun stored(id: String): Plan {
        val entry = files.list(Folder.PLANS).single { it.name == "$id.json" }
        val result = files.read(entry) { SafeImporter.read(it, DocumentKind.PLAN, entry.name) }
        return assertIs<ImportResult.Accepted>(result).document as Plan
    }

    private fun withThreeEntries() {
        exercise("a", "Einspielen", "5m", switch = true)
        exercise("b", "Falkenberg", "10m")
        plan(
            "grundlagen",
            "Grundlagen",
            """{"exercise": "a", "pause_after": "1m"}, {"exercise": "b", "duration": "8m"}, {"exercise": "gone"}""",
        )
    }

    // What the editor shows

    @Test
    fun showsTheEntriesWithTheirTimesAndTheTotal() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        assertEquals(EditorStatus.READY, vm.current.status)
        assertFalse(vm.current.isNew)
        assertEquals("Grundlagen", vm.current.form.name)
        val rows = vm.current.entries
        assertEquals(listOf(1, 2, 3), rows.map { it.number })
        assertEquals(listOf("Einspielen", "Falkenberg", "gone"), rows.map { it.title })
        // 05:00 per player with a switch = 10:00; 08:00 as the override; the missing exercise has no time.
        assertEquals(listOf("10:00", "08:00", null), rows.map { it.duration })
        assertEquals(listOf(true, false, false), rows.map { it.switch })
        assertEquals(listOf("01:00", null, null), rows.map { it.pause })
        assertEquals(listOf(false, false, true), rows.map { it.missing })
        // 5 + 600 + 60 + 5 + 480: the missing exercise only makes the sum incomplete.
        assertEquals("19:10", vm.current.total)
        assertFalse(vm.current.totalComplete)
    }

    @Test
    fun withoutCountdownTheTotalIsShorter() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen", countdown = null)

        assertEquals("19:00", vm.current.total)
    }

    /** The pencil of an entry opens the exercise above the plan; what is saved there must show in the plan. */
    @Test
    fun aChangedExerciseShowsInThePlanAndTheUnsavedFormStays() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")
        vm.onAction(PlanEditorAction.NameChanged("Neu"))

        exercise("b", "Falkenberg lang", "10m")
        exercise("gone", "Wieder da", "1m")
        repository.refresh()

        assertEquals("Neu", vm.current.form.name)
        assertTrue(vm.current.dirty)
        assertEquals(listOf("Einspielen", "Falkenberg lang", "Wieder da"), vm.current.entries.map { it.title })
        vm.onAction(PlanEditorAction.OpenEntry(1))
        assertEquals("b", vm.current.entrySheet?.exerciseId)
        assertTrue(vm.current.totalComplete)
    }

    @Test
    fun everyRefusedSaveIsCounted() = runTest {
        val vm = editor(null)

        vm.onAction(PlanEditorAction.Save)
        vm.onAction(PlanEditorAction.Save)

        assertEquals(2, vm.current.refused)
    }

    @Test
    fun aPlanThatIsNotThereCannotBeOpened() = runTest {
        val vm = editor("nothing")

        assertEquals(EditorStatus.MISSING, vm.current.status)
    }

    @Test
    fun aNewPlanStartsEmptyAndClean() = runTest {
        val vm = editor(null)

        assertEquals(EditorStatus.READY, vm.current.status)
        assertTrue(vm.current.isNew)
        assertFalse(vm.current.dirty)
        assertEquals(emptyList(), vm.current.entries)
    }

    @Test
    fun theIdFollowsTheNameOfANewPlanAvoidingEveryFile() = runTest {
        files.put(Folder.PLANS, "Vorhand.json", "not json".toByteArray())
        val vm = editor(null)

        vm.onAction(PlanEditorAction.NameChanged("Vorhand"))
        assertEquals("vorhand-2", vm.current.form.id)
        assertTrue(vm.current.dirty)

        vm.onAction(PlanEditorAction.IdChanged("mein-plan"))
        vm.onAction(PlanEditorAction.NameChanged("Anderer Name"))
        assertEquals("mein-plan", vm.current.form.id)
    }

    @Test
    fun aPlanNameThatIsTakenIsRefusedAlsoWhenRenaming() = runTest {
        withThreeEntries()
        plan("abend", "Abend", """{"exercise": "a"}""")
        val vm = editor("abend")

        vm.onAction(PlanEditorAction.NameChanged(" grundlagen"))
        vm.onAction(PlanEditorAction.Save)

        assertEquals(listOf(PlanField.NAME to "name.taken"), vm.current.errors.map { it.field to it.code })
        assertEquals("Abend", stored("abend").name)
    }

    /** "Create a plan" can be tapped while a large library is still read; names are checked against all of it. */
    @Test
    fun aNewPlanWaitsForTheWholeLibrary() = runTest {
        withThreeEntries()
        val store = HeldBackStore(files, "b.json")
        val large = LibraryRepository(store)
        val refresh = launch(Dispatchers.Unconfined) { large.refresh() }
        val vm = PlanEditorViewModel(large, null, flowOf(Duration(5)))

        assertEquals(EditorStatus.LOADING, vm.current.status)

        store.release.complete(Unit)
        refresh.join()
        assertEquals(EditorStatus.READY, vm.state.first { it.status != EditorStatus.LOADING }.status)
        vm.onAction(PlanEditorAction.NameChanged("Grundlagen"))
        vm.onAction(PlanEditorAction.Save)
        assertTrue(vm.current.errors.any { it.code == "name.taken" })
    }

    @Test
    fun aNewNameAlsoRenamesTheFileOfThePlan() = runTest {
        withThreeEntries()
        val hands = MemoryLeftHandedStore()
        hands.setLeftHanded("grundlagen", "a", Handedness(leftA = true))
        repository.refresh()
        val vm = PlanEditorViewModel(repository, "grundlagen", leftHandedStore = hands)

        vm.onAction(PlanEditorAction.NameChanged("Abend"))
        vm.onAction(PlanEditorAction.Save)

        assertEquals(listOf("abend.json"), files.list(Folder.PLANS).map { it.name })
        assertEquals(emptyMap(), hands.leftHanded("grundlagen").first())
        assertEquals(mapOf("a" to Handedness(leftA = true)), hands.leftHanded("abend").first())
    }

    /** The exercise editor lies over the plan; the unsaved plan must not keep the old id. */
    @Test
    fun followsAnExerciseThatIsRenamedMeanwhile() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        val renamed = Exercise("neu", "Neu", Category.TECHNIQUE, Duration(60))
        repository.rename(renamed, from = "a")

        assertEquals(listOf("neu", "b", "gone"), vm.current.form.entries.map { it.exercise })
        assertFalse(vm.current.dirty)
    }

    @Test
    fun theIdOfAnExistingPlanIsFixed() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.onAction(PlanEditorAction.IdChanged("other"))

        assertEquals("grundlagen", vm.current.form.id)
    }

    @Test
    fun aPauseAfterTheLastEntryIsShownAsNotUsed() = runTest {
        exercise("a", "A", "5m")
        plan("p", "P", """{"exercise": "a", "pause_after": "1m"}""")
        val vm = editor("p")

        assertTrue(vm.current.entries.single().pauseIgnored)
        assertEquals("05:05", vm.current.total)
    }

    // Saving

    @Test
    fun savesTheRenamedPlanAndKeepsItsEntries() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")
        vm.onAction(PlanEditorAction.NameChanged("  Neuer Name "))
        vm.onAction(PlanEditorAction.DescriptionChanged("Text"))

        vm.events.test {
            vm.onAction(PlanEditorAction.Save)
            assertEquals(EditorEvent.Close, awaitItem())
        }

        val plan = stored("neuer-name")
        assertEquals("Neuer Name", plan.name)
        assertEquals("Text", plan.description)
        assertEquals(listOf("a", "b", "gone"), plan.entries.map { it.exercise })
        assertEquals(Duration(60), plan.entries[0].pauseAfter)
    }

    @Test
    fun anInvalidNameShowsItsErrorAndWritesNothing() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")
        val before = files.list(Folder.PLANS).single()
        vm.onAction(PlanEditorAction.NameChanged(""))

        vm.onAction(PlanEditorAction.Save)

        assertEquals(listOf(PlanField.NAME to "string.length"), vm.current.errors.map { it.field to it.code })
        assertEquals(before, files.list(Folder.PLANS).single())
        // The error is out of date as soon as the field changes.
        vm.onAction(PlanEditorAction.NameChanged("x"))
        assertEquals(emptyList(), vm.current.errors)
    }

    @Test
    fun aNewPlanWithoutEntriesIsNotSaved() = runTest {
        val vm = editor(null)
        vm.onAction(PlanEditorAction.NameChanged("Leer"))

        vm.onAction(PlanEditorAction.Save)

        assertEquals(listOf(PlanField.ENTRIES to "array.empty"), vm.current.errors.map { it.field to it.code })
        assertEquals(emptyList(), files.list(Folder.PLANS))
    }

    @Test
    fun aFileThatCannotBeWrittenIsReportedAndTheEditorStaysOpen() = runTest {
        withThreeEntries()
        val failing = object : DocumentTreeStore by files {
            override suspend fun write(target: WriteTarget, bytes: ByteArray) = throw IOException("cannot write")
        }
        val failingRepository = LibraryRepository(failing)
        failingRepository.refresh()
        val vm = PlanEditorViewModel(failingRepository, "grundlagen")
        vm.onAction(PlanEditorAction.NameChanged("Neu"))

        vm.events.test {
            vm.onAction(PlanEditorAction.Save)
            expectNoEvents()
        }
        assertTrue(vm.current.saveFailed)
        assertFalse(vm.current.saving)
    }

    // Leaving

    @Test
    fun backWithoutChangesClosesAtOnce() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.events.test {
            vm.onAction(PlanEditorAction.Back)
            assertEquals(EditorEvent.Close, awaitItem())
        }
    }

    @Test
    fun backWithChangesAsksBeforeDiscarding() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")
        vm.onAction(PlanEditorAction.NameChanged("x"))

        vm.events.test {
            vm.onAction(PlanEditorAction.Back)
            expectNoEvents()
            assertTrue(vm.current.discardAsked)

            vm.onAction(PlanEditorAction.DismissDialog)
            assertFalse(vm.current.discardAsked)

            vm.onAction(PlanEditorAction.Back)
            vm.onAction(PlanEditorAction.ConfirmDiscard)
            assertEquals(EditorEvent.Close, awaitItem())
            // The dialog fades out while the editor slides away.
            assertFalse(vm.current.discardAsked)
        }
        assertEquals("Grundlagen", stored("grundlagen").name)
    }

    @Test
    fun changingBackToTheOriginalIsNoChange() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.onAction(PlanEditorAction.NameChanged("x"))
        vm.onAction(PlanEditorAction.NameChanged("Grundlagen"))

        assertFalse(vm.current.dirty)
        assertNull(vm.current.errors.firstOrNull())
    }

    // Adding exercises (7c)

    private fun PlanEditorViewModel.send(vararg actions: PlanEditorAction) = actions.forEach(::onAction)

    private val PlanEditorViewModel.picker get() = requireNotNull(current.picker)

    @Test
    fun thePickerListsTheUsableExercisesByNameAlsoThoseAlreadyInThePlan() = runTest {
        withThreeEntries()
        files.put(Folder.EXERCISES, "broken.json", "{".toByteArray())
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenPicker)

        assertEquals(listOf("Einspielen", "Falkenberg"), vm.picker.rows.map { it.name })
        // With a switch the exercise takes twice its time.
        assertEquals(listOf("10:00", "10:00"), vm.picker.rows.map { it.duration })
        assertEquals(0, vm.picker.chosen)
    }

    @Test
    fun pickedExercisesAreAddedInTheOrderTheyWerePicked() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(
            PlanEditorAction.OpenPicker,
            PlanEditorAction.PickExercise("b"),
            PlanEditorAction.PickExercise("a"),
            PlanEditorAction.AddPicked,
        )

        assertNull(vm.current.picker)
        assertEquals(listOf("a", "b", "gone", "b", "a"), vm.current.form.entries.map { it.exercise })
        assertEquals(listOf("Falkenberg", "Einspielen"), vm.current.entries.takeLast(2).map { it.title })
        assertTrue(vm.current.dirty)
    }

    @Test
    fun aSecondTapTakesTheChoiceBack() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(
            PlanEditorAction.OpenPicker,
            PlanEditorAction.PickExercise("a"),
            PlanEditorAction.PickExercise("a"),
        )

        assertEquals(0, vm.picker.chosen)
        assertEquals(listOf(false, false), vm.picker.rows.map { it.chosen })
    }

    @Test
    fun searchAndFilterNarrowTheListButKeepTheChoice() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(
            PlanEditorAction.OpenPicker,
            PlanEditorAction.PickExercise("a"),
            PlanEditorAction.PickerSearch("falk"),
        )

        assertEquals(listOf("Falkenberg"), vm.picker.rows.map { it.name })
        assertEquals(1, vm.picker.chosen)

        vm.send(PlanEditorAction.PickerSearch(""), PlanEditorAction.PickerToggleCategory(Category.FOOTWORK))

        assertEquals(emptyList(), vm.picker.rows)
    }

    @Test
    fun backClosesThePickerFirstAndAddsNothing() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenPicker, PlanEditorAction.PickExercise("a"), PlanEditorAction.Back)

        assertNull(vm.current.picker)
        assertFalse(vm.current.discardAsked)
        assertFalse(vm.current.dirty)
        assertEquals(3, vm.current.form.entries.size)
    }

    @Test
    fun aPlanTakesAtMostAHundredEntries() = runTest {
        exercise("a", "Einspielen", "5m")
        exercise("b", "Falkenberg", "5m")
        plan("voll", "Voll", List(99) { """{"exercise": "a"}""" }.joinToString())
        val vm = editor("voll")

        vm.send(
            PlanEditorAction.OpenPicker,
            PlanEditorAction.PickExercise("a"),
            PlanEditorAction.PickExercise("b"),
        )

        assertEquals(1, vm.picker.chosen)
        assertTrue(vm.picker.full)
    }

    // Sorting and the sheet of an entry (7d)

    private val PlanEditorViewModel.sheet get() = requireNotNull(current.entrySheet)

    private val PlanEditorViewModel.ids get() = current.form.entries.map { it.exercise }

    @Test
    fun movingAnEntryChangesTheOrderAndTheNumbers() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.MoveEntry(1, 0))

        assertEquals(listOf("b", "a", "gone"), vm.ids)
        assertEquals(listOf(1, 2, 3), vm.current.entries.map { it.number })
        assertTrue(vm.current.dirty)
    }

    @Test
    fun theSheetShowsTheEntryAndTheValuesOfItsExercise() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(1))

        with(vm.sheet) {
            assertEquals(2, number)
            assertEquals(3, count)
            assertEquals("Falkenberg", title)
            assertEquals("10:00", defaultDuration)
            assertEquals("08:00", duration)
            assertTrue(durationChanged)
            assertFalse(switch)
            assertNull(pause)
            assertEquals("08:00", total)
        }
    }

    @Test
    fun changesOfTheSheetCountOnlyWhenApplied() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(
            PlanEditorAction.OpenEntry(1),
            PlanEditorAction.EntryStep(30),
            PlanEditorAction.EntrySwitch(true),
            PlanEditorAction.PauseStep(30),
            PlanEditorAction.PauseStep(30),
            PlanEditorAction.PauseStep(30),
            PlanEditorAction.PauseStep(30),
        )

        assertEquals("08:30", vm.sheet.duration)
        // Both players, and the pause of two minutes.
        assertEquals("19:00", vm.sheet.total)
        assertFalse(vm.current.dirty)

        vm.send(PlanEditorAction.ApplyEntry)

        assertNull(vm.current.entrySheet)
        assertEquals(PlanEntry("b", Duration(510), true, Duration(120)), vm.current.form.entries[1])
        assertTrue(vm.current.dirty)
    }

    @Test
    fun closingTheSheetThrowsItsChangesAway() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(1), PlanEditorAction.EntryStep(30), PlanEditorAction.Back)

        assertNull(vm.current.entrySheet)
        assertFalse(vm.current.discardAsked)
        assertFalse(vm.current.dirty)
    }

    /** There is no reset button: the value of the exercise, once set again, is no change of the plan any more. */
    @Test
    fun theValueOfTheExerciseSetAgainIsNoChange() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(1), PlanEditorAction.EntryTime("10:00"), PlanEditorAction.ApplyEntry)

        assertNull(vm.current.form.entries[1].duration)
        vm.send(PlanEditorAction.OpenEntry(1))
        assertFalse(vm.sheet.durationChanged)
    }

    @Test
    fun aTypedTimeIsTakenOverAndAWrongOneIsSaid() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(1), PlanEditorAction.EntryTime("1:30"))
        assertEquals("01:30", vm.sheet.duration)

        vm.send(PlanEditorAction.EntryTime("later"))
        assertEquals("01:30", vm.sheet.duration)
        assertEquals("duration.syntax", vm.sheet.timeError)
    }

    @Test
    fun anEntryCanBeDeletedFromTheList() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.DeleteEntry(0))

        assertEquals(listOf("b", "gone"), vm.ids)
        assertEquals(listOf(1, 2), vm.current.entries.map { it.number })
        assertNull(vm.current.entrySheet)
        assertTrue(vm.current.dirty)
    }

    @Test
    fun anEntryCanBeRemovedAlsoOneWithoutExercise() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(2))
        assertTrue(vm.sheet.missing)
        vm.send(PlanEditorAction.RemoveEntry)

        assertEquals(listOf("a", "b"), vm.ids)
        assertNull(vm.current.entrySheet)
        assertTrue(vm.current.dirty)
    }

    @Test
    fun pausesFromAFileAreShownAndKept() = runTest {
        exercise("a", "Einspielen", "5m")
        plan("p", "P", """{"exercise": "a", "pause_after": "5m"}, {"exercise": "a", "pause_after": "10s"},
            {"exercise": "a"}""")
        val vm = editor("p")

        vm.send(PlanEditorAction.OpenEntry(0))
        assertEquals("05:00", vm.sheet.pause)
        vm.send(PlanEditorAction.ApplyEntry, PlanEditorAction.OpenEntry(1))
        assertEquals("00:10", vm.sheet.pause)
        vm.send(PlanEditorAction.ApplyEntry)

        assertEquals(listOf(300, 10, null), vm.current.form.entries.map { it.pauseAfter?.seconds })
        assertFalse(vm.current.dirty)
    }

    @Test
    fun aChangedSwitchAloneDoesNotCallTheTimeChanged() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(0), PlanEditorAction.EntrySwitch(false))

        assertFalse(vm.sheet.switch)
        assertFalse(vm.sheet.durationChanged)
    }

    @Test
    fun aTypedPauseIsTakenOver() = runTest {
        withThreeEntries()
        val vm = editor("grundlagen")

        vm.send(PlanEditorAction.OpenEntry(1), PlanEditorAction.PauseTime("3:00"))
        assertEquals("03:00", vm.sheet.pause)

        vm.send(PlanEditorAction.PauseTime("61m"))
        assertEquals("03:00", vm.sheet.pause)
        assertEquals("duration.out_of_range", vm.sheet.pauseError)
    }

    /** SPEC 4.5, 6.4: applied in the sheet, kept with "Save", not written into the plan file. */
    @Test
    fun leftHandersAreKeptWithThePlan() = runTest {
        files.put(
            Folder.EXERCISES,
            "drawn.json",
            """{"format": 1, "kind": "exercise", "id": "drawn", "name": "Drawn", "category": "technique",
                "duration": "5m", "diagram": {"markers": [{"pos": [0, 50], "label": "1"}]}}""".toByteArray(),
        )
        exercise("plain", "Plain", "5m")
        plan("p", "P", """{"exercise": "drawn"}, {"exercise": "plain"}""")
        repository.refresh()
        val store = MemoryLeftHandedStore()
        val vm = PlanEditorViewModel(repository, "p", leftHandedStore = store)

        vm.onAction(PlanEditorAction.OpenEntry(1))
        assertNull(vm.current.entrySheet!!.leftHanded)
        vm.send(PlanEditorAction.CloseEntry, PlanEditorAction.OpenEntry(0))
        assertEquals(Handedness(), vm.current.entrySheet!!.leftHanded)

        vm.send(PlanEditorAction.EntryLeftHanded(Handedness(leftA = true)), PlanEditorAction.ApplyEntry)
        assertTrue(vm.current.dirty)
        assertEquals(emptyMap(), store.leftHanded("p").first())

        vm.onAction(PlanEditorAction.Save)
        assertEquals(mapOf("drawn" to Handedness(leftA = true)), store.leftHanded("p").first { it.isNotEmpty() })

        val again = PlanEditorViewModel(repository, "p", leftHandedStore = store)
        again.onAction(PlanEditorAction.OpenEntry(0))
        assertEquals(Handedness(leftA = true), again.current.entrySheet!!.leftHanded)
        assertFalse(again.current.dirty)
    }
}
