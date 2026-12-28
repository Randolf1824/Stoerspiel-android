// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.run.PendingResult
import de.rholab.stoerspiel.run.SessionSnapshotStore
import de.rholab.stoerspiel.run.UUID_1
import de.rholab.stoerspiel.run.UUID_2
import de.rholab.stoerspiel.ui.screens.history.PlayedExercise
import de.rholab.stoerspiel.ui.screens.history.ResultAction
import de.rholab.stoerspiel.ui.screens.history.ResultUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val UUID_3 = "3f1c2a9e-7b4d-4e21-9c0a-000000000003"

/** The form after a training (SPEC 6.7). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS")
class ResultViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val database = HistoryDatabase.open(ApplicationProvider.getApplicationContext<StoerspielApp>())
    private val history = HistoryRepository(database.history())
    private val sessions by lazy {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "r.preferences_pb") }
        SessionSnapshotStore(store, scope)
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        scope.cancel()
        // A view model that still listens to the log would resume on Main while it is being swapped.
        val running = viewModels.map { it.viewModelScope.coroutineContext.job }
        store.clear()
        runBlocking { running.joinAll() }
        database.close()
        Dispatchers.resetMain()
    }

    private val store = ViewModelStore()
    private val viewModels = mutableListOf<ResultViewModel>()

    private val start = assertNotNull(Timestamp.parse("2026-10-21T18:05:00-09:30"))

    private fun entry(uuid: String, partner: String? = null) = HistoryEntry(
        uuid,
        start,
        "basics",
        "Basics",
        Duration(612),
        aborted = true,
        listOf(
            HistoryExercise("a", "A", Duration(600), skipped = false),
            HistoryExercise("b", "B", Duration(12), skipped = true),
            HistoryExercise("c", "C", Duration(0), skipped = true),
        ),
        partner,
    )

    private suspend fun waits(entry: HistoryEntry) = sessions.finish(History(start, listOf(entry))).join()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        ResultViewModel(sessions, history, handle).also {
            store.put("${viewModels.size}", it)
            viewModels += it
        }

    private suspend fun ResultViewModel.form(condition: (ResultUiState) -> Boolean = { true }) =
        state.filterIsInstance<ResultState.Form>().map { it.screen }.first(condition)

    private suspend fun log() = (history.state.first() as HistoryState.Loaded).entries

    @Test
    fun withoutAResultThereIsNoForm() = runTest {
        assertEquals(ResultState.None, viewModel().state.first { it != ResultState.Loading })
    }

    /** The time of the place it began at, whatever the zone of the device is now. */
    @Test
    fun showsTheResult() = runTest {
        waits(entry(UUID_1))

        val form = viewModel().form()

        assertEquals("Basics", form.training.planName)
        assertEquals("Wednesday, October 21 at 18:05", form.training.date)
        assertEquals("10:12", form.training.activeTime)
        assertEquals(Triple(1, 3, null), Triple(form.training.completed, form.training.total, form.training.skipped))
        assertEquals(true, form.training.aborted)
        assertEquals(
            listOf(PlayedExercise("A", "10:00"), PlayedExercise("B", "00:12", false), PlayedExercise("C", null, false)),
            form.training.exercises,
        )
    }

    @Test
    fun savesWithPartnerAndNoteAndIsDone() = runTest {
        waits(entry(UUID_1))
        val vm = viewModel()
        vm.form()

        vm.onAction(ResultAction.PartnerChanged(" Jonas "))
        vm.onAction(ResultAction.NoteChanged("a\r\nb\n"))
        vm.onAction(ResultAction.Save)
        vm.onAction(ResultAction.Save)

        vm.state.first { it == ResultState.None }
        assertEquals(listOf(entry(UUID_1, "Jonas").copy(note = "a\nb")), log())
        assertEquals(PendingResult.None, sessions.result.value)
    }

    @Test
    fun aViolationIsShownAtItsFieldAndNothingIsSaved() = runTest {
        waits(entry(UUID_1))
        val vm = viewModel()
        vm.form()
        vm.onAction(ResultAction.PartnerChanged("x".repeat(81)))

        vm.onAction(ResultAction.Save)

        val fields = vm.form().fields
        assertEquals(listOf(HistoryField.PARTNER to "string.length"), fields.errors.map { it.field to it.code })
        assertEquals(1, fields.refused)
        assertEquals(emptyList(), log())

        vm.onAction(ResultAction.PartnerChanged("x"))
        assertEquals(emptyList(), vm.form().fields.errors)
    }

    @Test
    fun aFailedSaveKeepsEverything() = runTest {
        waits(entry(UUID_1))
        val vm = viewModel()
        vm.form()
        vm.onAction(ResultAction.NoteChanged("good"))
        database.openHelper.writableDatabase.execSQL("DROP TABLE logged_exercise")

        vm.onAction(ResultAction.Save)

        val form = vm.form { it.saveFailed }
        assertEquals(false, form.saving)
        assertEquals("good", form.fields.form.note)
        assertEquals(PendingResult.Waiting(entry(UUID_1)), sessions.result.value)
    }

    @Test
    fun discardingAsksAndThenDropsIt() = runTest {
        waits(entry(UUID_1))
        val vm = viewModel()
        vm.form()

        vm.onAction(ResultAction.Discard)
        assertEquals(true, vm.form().discardAsked)
        vm.onAction(ResultAction.DismissDialog)
        assertEquals(false, vm.form().discardAsked)

        vm.onAction(ResultAction.Discard)
        vm.onAction(ResultAction.ConfirmDiscard)

        vm.state.first { it == ResultState.None }
        assertEquals(PendingResult.None, sessions.result.value)
        assertEquals(emptyList(), log())
    }

    /** Turning the phone and a death of the process both lead to a new view model with the same handle. */
    @Test
    fun whatWasTypedStaysForThisTrainingOnly() = runTest {
        waits(entry(UUID_1))
        val handle = SavedStateHandle()
        val first = viewModel(handle)
        first.form()
        first.onAction(ResultAction.PartnerChanged("Jonas"))
        first.onAction(ResultAction.NoteChanged("good"))

        val second = viewModel(handle)
        assertEquals("Jonas" to "good", second.form().fields.form.let { it.partner to it.note })

        second.onAction(ResultAction.Save)
        second.state.first { it == ResultState.None }
        waits(entry(UUID_2))

        assertEquals("" to "", second.form().fields.form.let { it.partner to it.note })
        assertEquals(false, second.form().saving)
    }

    @Test
    fun suggestsEarlierPartners() = runTest {
        history.import(listOf(entry(UUID_2, "Jonas"), entry(UUID_3, "Mira")))
        waits(entry(UUID_1))
        val vm = viewModel()
        assertEquals(setOf("Jonas", "Mira"), vm.form { it.fields.suggestions.size == 2 }.fields.suggestions.toSet())

        vm.onAction(ResultAction.PartnerChanged("m"))
        vm.form { it.fields.suggestions == listOf("Mira") }

        vm.onAction(ResultAction.PartnerChanged("Mira"))
        vm.form { it.fields.suggestions.isEmpty() }
    }

    /** Without the log there are no suggestions, but the result is still there. */
    @Test
    fun aBrokenLogDoesNotHideTheForm() = runTest {
        database.openHelper.writableDatabase.execSQL("DROP TABLE logged_exercise")
        waits(entry(UUID_1))

        val form = viewModel().form()

        assertNull(form.training.skipped)
        assertEquals(emptyList(), form.fields.suggestions)
    }
}
