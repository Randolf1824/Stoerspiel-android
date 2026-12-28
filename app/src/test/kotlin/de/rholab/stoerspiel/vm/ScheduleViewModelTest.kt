// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.schedule.DayProblem
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The week schedule editor (SPEC 6.8). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ScheduleViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun exercise(id: String) = files.put(
        Folder.EXERCISES,
        "$id.json",
        """{"format": 1, "kind": "exercise", "id": "$id", "name": "$id", "category": "technique",
            "duration": "5m"}""".toByteArray(),
    )

    private fun plan(id: String, name: String, exercise: String) = files.put(
        Folder.PLANS,
        "$id.json",
        """{"format": 1, "kind": "plan", "id": "$id", "name": "$name",
            "entries": [{"exercise": "$exercise"}]}""".toByteArray(),
    )

    private suspend fun schedule(text: String) =
        files.write(WriteTarget.Schedule, text.toByteArray())

    private fun twoPlans() {
        exercise("a")
        plan("basics", "Basics", "a")
        plan("broken", "Broken", "gone")
    }

    private suspend fun editor(): ScheduleViewModel {
        repository.refresh()
        return ScheduleViewModel(repository) { Weekday.TUE }
    }

    private suspend fun stored(): Schedule? {
        val entry = files.scheduleEntry() ?: return null
        val result = files.readSchedule { SafeImporter.read(it, DocumentKind.SCHEDULE) }
        checkNotNull(entry)
        return assertIs<ImportResult.Accepted>(result).document as Schedule
    }

    private val ScheduleViewModel.current get() = state.value

    @Test
    fun showsSevenDaysFromMondayWithTheirPlansAndProblems() = runTest {
        twoPlans()
        schedule("""{"format": 1, "kind": "schedule",
            "days": {"mon": "basics", "tue": "broken", "wed": "deleted"}}""")
        val vm = editor()

        assertEquals(EditorStatus.READY, vm.current.status)
        assertEquals(Weekday.entries, vm.current.days.map { it.day })
        assertEquals(listOf("Basics", "Broken", "deleted", null), vm.current.days.take(4).map { it.planName })
        assertEquals(
            listOf(null, DayProblem.NOT_STARTABLE, DayProblem.MISSING, null),
            vm.current.days.take(4).map { it.problem },
        )
        assertEquals(listOf(Weekday.TUE), vm.current.days.filter { it.today }.map { it.day })
        assertEquals(listOf("basics" to true, "broken" to false), vm.current.choices.map { it.id to it.startable })
        assertFalse(vm.current.dirty)
    }

    @Test
    fun withoutAFileEveryDayIsFreeAndNothingIsWrittenUntilSave() = runTest {
        twoPlans()
        val vm = editor()

        assertTrue(vm.current.days.all { it.planId == null })
        assertNull(stored())
    }

    @Test
    fun choosesAndClearsAPlanAndSavesIt() = runTest {
        twoPlans()
        schedule("""{"format": 1, "kind": "schedule", "days": {"mon": "basics"}}""")
        val vm = editor()

        vm.onAction(ScheduleAction.OpenDay(Weekday.FRI))
        assertEquals(Weekday.FRI, vm.current.picking)
        vm.onAction(ScheduleAction.ChoosePlan("basics"))
        assertNull(vm.current.picking)
        vm.onAction(ScheduleAction.OpenDay(Weekday.MON))
        vm.onAction(ScheduleAction.ChoosePlan(null))
        assertTrue(vm.current.dirty)
        vm.onAction(ScheduleAction.Save)

        assertEquals(mapOf(Weekday.FRI to "basics"), stored()?.days)
    }

    @Test
    fun anInvalidFileIsOnlyReplacedAfterAsking() = runTest {
        twoPlans()
        schedule("""{"format": 1, "kind": "schedule", "days": {"someday": "basics"}}""")
        val vm = editor()
        assertTrue(vm.current.invalidFile)

        vm.onAction(ScheduleAction.Save)
        assertTrue(vm.current.replaceAsked)
        vm.onAction(ScheduleAction.DismissDialog)
        assertFalse(vm.current.replaceAsked)
        vm.onAction(ScheduleAction.Save)
        vm.onAction(ScheduleAction.ConfirmReplace)

        assertEquals(emptyMap(), stored()?.days)
    }

    @Test
    fun namesUnknownFieldsBeforeTheyAreDropped() = runTest {
        schedule("""{"format": 1, "kind": "schedule", "note": "x"}""")

        assertEquals(listOf("note"), editor().current.droppedFields)
    }

    @Test
    fun backAsksOnlyWithUnsavedChanges() = runTest {
        twoPlans()
        val vm = editor()
        vm.onAction(ScheduleAction.OpenDay(Weekday.MON))
        vm.onAction(ScheduleAction.Back)
        assertNull(vm.current.picking)
        assertFalse(vm.current.discardAsked)

        vm.onAction(ScheduleAction.OpenDay(Weekday.MON))
        vm.onAction(ScheduleAction.ChoosePlan("basics"))
        vm.onAction(ScheduleAction.Back)

        assertTrue(vm.current.discardAsked)
    }
}
