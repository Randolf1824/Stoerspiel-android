// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.HeldBackStore
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.today.TodayNotice
import de.rholab.stoerspiel.ui.screens.today.TodayStatus
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The start page (SPEC 6.0). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TodayViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    // 2026-12-22 is a Tuesday.
    private var now = Instant.parse("2026-12-22T10:00:00Z")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun plan(id: String, name: String) {
        files.put(
            Folder.EXERCISES,
            "a.json",
            """{"format": 1, "kind": "exercise", "id": "a", "name": "Warm up", "category": "warmup",
                "duration": "5m"}""".toByteArray(),
        )
        files.put(
            Folder.PLANS,
            "$id.json",
            """{"format": 1, "kind": "plan", "id": "$id", "name": "$name",
                "entries": [{"exercise": "a"}, {"exercise": "a"}]}""".toByteArray(),
        )
    }

    private suspend fun schedule(days: String) = files.write(
        WriteTarget.Schedule,
        """{"format": 1, "kind": "schedule", "days": {$days}}""".toByteArray(),
    )

    private suspend fun viewModel(): TodayViewModel {
        repository.refresh()
        return TodayViewModel(
            { repository },
            clock = { Clock.fixed(now, ZoneOffset.UTC) },
            formatDate = { it.toString() },
        ).apply { open(Uri.parse("content://folder")) }
    }

    /** SPEC §7: with many exercises the plan of today is there before all of them are read. */
    @Test
    fun theStartPageDoesNotWaitForExercisesNoPlanUses() = runTest {
        plan("basics", "Basics")
        schedule(""""tue": "basics"""")
        files.put(
            Folder.EXERCISES,
            "unused.json",
            """{"format": 1, "kind": "exercise", "id": "unused", "name": "Unused", "category": "warmup",
                "duration": "5m"}""".toByteArray(),
        )
        val store = HeldBackStore(files, "unused.json")
        val large = LibraryRepository(store)
        val model = TodayViewModel({ large }, clock = { Clock.fixed(now, ZoneOffset.UTC) })
            .apply { open(Uri.parse("content://folder")) }
        val refresh = launch(Dispatchers.Unconfined) { large.refresh() }

        assertEquals("Basics", model.state.first { it.status == TodayStatus.READY }.due?.name)

        store.release.complete(Unit)
        refresh.join()
    }

    @Test
    fun theDateIsInTheLanguageOfTheTexts() = runTest {
        val before = Locale.getDefault()
        try {
            // The app does not speak French, so its texts are English (SPEC 3).
            Locale.setDefault(Locale.FRANCE)
            val model = TodayViewModel({ repository }, clock = { Clock.fixed(now, ZoneOffset.UTC) })
                .apply { open(Uri.parse("content://folder")) }

            assertContains(model.state.value.date, "Tuesday")
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun showsThePlanOfTodayWithItsExercisesAndTheOtherPlans() = runTest {
        plan("basics", "Basics")
        plan("serve", "Serve")
        schedule(""""tue": "basics"""")
        val state = viewModel().state.value

        assertEquals(TodayStatus.READY, state.status)
        assertEquals("2026-12-22", state.date)
        val due = state.due!!
        assertEquals("Basics", due.name)
        assertEquals(listOf("Warm up", "Warm up"), due.exercises)
        // Two countdowns of 5 s and two times 05:00.
        assertEquals("10:10", due.total)
        assertEquals(listOf("Serve"), state.plans.map { it.name })
        assertNull(state.notice)
    }

    @Test
    fun theDayIsReadAgainOnRefresh() = runTest {
        plan("basics", "Basics")
        schedule(""""tue": "basics"""")
        val vm = viewModel()
        now = now.plusSeconds(24 * 3600)
        vm.refresh()

        assertEquals("2026-12-23", vm.state.value.date)
        assertNull(vm.state.value.due)
        assertEquals(listOf("Basics"), vm.state.value.plans.map { it.name })
    }

    @Test
    fun namesAMissingPlanAndFollowsTheFolder() = runTest {
        plan("basics", "Basics")
        schedule(""""tue": "deleted"""")
        val vm = viewModel()
        assertEquals(TodayNotice.PlanMissing("deleted"), vm.state.value.notice)

        schedule(""""tue": "basics"""")
        repository.refresh()

        assertEquals("Basics", vm.state.value.due?.name)
    }

    @Test
    fun announcesAnInvalidSchedule() = runTest {
        plan("basics", "Basics")
        files.write(WriteTarget.Schedule, "{".toByteArray())

        assertEquals(TodayNotice.ScheduleInvalid, viewModel().state.value.notice)
    }

    @Test
    fun announcesAnInvalidScheduleAlsoWithoutPlans() = runTest {
        files.write(WriteTarget.Schedule, "{".toByteArray())

        assertEquals(TodayNotice.ScheduleInvalid, viewModel().state.value.notice)
    }

    @Test
    fun withoutPlansThePageIsEmpty() = runTest {
        assertEquals(TodayStatus.NO_PLANS, viewModel().state.value.status)
    }
}
