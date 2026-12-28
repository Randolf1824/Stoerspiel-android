// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.HeldBackStore
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The preview of a plan (SPEC 6.0, 6.5). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PlanPreviewViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun exercise() = files.put(
        Folder.EXERCISES,
        "a.json",
        """{"format": 1, "kind": "exercise", "id": "a", "name": "Warm up", "category": "warmup",
            "duration": "5m", "player_switch": true}""".toByteArray(),
    )

    private fun plan() = files.put(
        Folder.PLANS,
        "p.json",
        """{"format": 1, "kind": "plan", "id": "p", "name": "Basics", "description": "For two.",
            "entries": [{"exercise": "a", "pause_after": "1m"}, {"exercise": "gone"},
                {"exercise": "a", "duration": "2m", "player_switch": false, "pause_after": "1m"}]}""".toByteArray(),
    )

    @Test
    fun showsTheEntriesTheTotalAndTheBreaks() = runTest {
        exercise()
        plan()
        repository.refresh()
        val state = PlanPreviewViewModel(repository, "p").state.value

        assertEquals(EditorStatus.READY, state.status)
        assertEquals("Basics", state.name)
        assertEquals("For two.", state.description)
        assertEquals(listOf("Warm up", "gone", "Warm up"), state.rows.map { it.title })
        assertEquals(listOf("10:00", null, "02:00"), state.rows.map { it.duration })
        assertEquals(listOf(true, false, false), state.rows.map { it.switch })
        // The pause after the last entry is ignored (SPEC 4.6).
        assertEquals(listOf("01:00", null, null), state.rows.map { it.pause })
        assertEquals(1, state.pauses)
        // 5 + 600 + 60 + 5 + 120
        assertEquals("13:10", state.total)
        assertFalse(state.totalComplete)
        assertEquals(5, state.countdownSeconds)
    }

    /** SPEC §7: what the start page shows can be opened before all exercises are read. */
    @Test
    fun opensBeforeExercisesNoPlanUsesAreRead() = runTest {
        exercise()
        plan()
        files.put(Folder.EXERCISES, "unused.json", "{}".toByteArray())
        val store = HeldBackStore(files, "unused.json")
        val large = LibraryRepository(store)
        val refresh = launch(Dispatchers.Unconfined) { large.refresh() }

        assertEquals("Basics", PlanPreviewViewModel(large, "p").state.value.name)

        store.release.complete(Unit)
        refresh.join()
    }

    @Test
    fun aPlanThatIsGoneIsReported() = runTest {
        repository.refresh()

        assertEquals(EditorStatus.MISSING, PlanPreviewViewModel(repository, "p").state.value.status)
    }

    /** SPEC 6.2: saving the plan under another name moves its file. */
    @Test
    fun followsARenameOfItsPlan() = runTest {
        exercise()
        plan()
        repository.refresh()
        val vm = PlanPreviewViewModel(repository, "p")

        repository.rename(Plan("neu", "Neu", listOf(PlanEntry("a"))), from = "p")

        assertEquals("neu", vm.currentId)
        assertEquals("Neu", vm.state.value.name)
    }

    @Test
    fun followsTheFolder() = runTest {
        plan()
        repository.refresh()
        val vm = PlanPreviewViewModel(repository, "p")
        exercise()
        repository.refresh()

        assertEquals("Warm up", vm.state.value.rows.first().title)
    }
}
