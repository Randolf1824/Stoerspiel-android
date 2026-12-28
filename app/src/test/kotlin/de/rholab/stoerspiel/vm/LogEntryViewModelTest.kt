// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.data.undo.Undo
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.run.UUID_1
import de.rholab.stoerspiel.run.UUID_2
import de.rholab.stoerspiel.ui.screens.history.LogEntryAction
import de.rholab.stoerspiel.ui.screens.history.LogEntryUiState
import de.rholab.stoerspiel.ui.screens.history.PlayedExercise
import de.rholab.stoerspiel.ui.screens.history.TrainingFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** One training of the log (SPEC 6.7). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS")
class LogEntryViewModelTest {
    private val database = HistoryDatabase.open(ApplicationProvider.getApplicationContext<StoerspielApp>())
    private val history = HistoryRepository(database.history())
    private val drafts = SavedStateHandle()
    private val log = MutableStateFlow<HistoryState?>(null)
    private var retries = 0

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private val entry = HistoryEntry(
        UUID_1,
        assertNotNull(Timestamp.parse("2025-10-21T18:05:00-09:30")),
        "basics",
        "Basics",
        Duration(612),
        aborted = true,
        listOf(
            HistoryExercise("a", "A", Duration(600), skipped = false),
            HistoryExercise("b", "B", Duration(12), skipped = true),
        ),
        "Jonas",
        "good",
    )

    private suspend fun save(vararg entries: HistoryEntry) {
        history.import(entries.toList())
        log.value = HistoryState.Loaded(entries.toList())
    }

    private fun viewModel(uuid: String = UUID_1) =
        LogEntryViewModel(uuid, log, MutableStateFlow(Locale.US), history, drafts) { retries++ }

    private suspend fun LogEntryViewModel.shown(condition: (LogEntryUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5000) { state.first(condition) } }

    private suspend fun LogEntryViewModel.ready() = shown { it.training != null }

    private suspend fun stored() = (history.state.first() as HistoryState.Loaded).entries

    @Test
    fun showsTheTrainingWithTheYear() = runTest {
        save(entry)

        val state = viewModel().ready()

        assertEquals(
            TrainingFacts(
                "Basics",
                "Tuesday, October 21, 2025 at 18:05",
                "10:12",
                1,
                2,
                null,
                aborted = true,
                listOf(PlayedExercise("A", "10:00"), PlayedExercise("B", "00:12", false)),
            ),
            state.training,
        )
        assertEquals("Jonas" to "good", state.partner to state.note)
        assertNull(state.editing)
    }

    /** An imported file can hold texts of spaces only. */
    @Test
    fun blankTextsAreNone() = runTest {
        save(entry.copy(partner = "  ", note = "\n "))

        val state = viewModel().ready()

        assertEquals(null to null, state.partner to state.note)
    }

    @Test
    fun changesOnlyPartnerAndNoteAndOnlyWithApply() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()

        vm.onAction(LogEntryAction.Edit)
        assertEquals(HistoryForm("Jonas", "good"), vm.state.value.editing?.form)
        vm.onAction(LogEntryAction.PartnerChanged(" Lea "))
        vm.onAction(LogEntryAction.NoteChanged(" "))
        assertEquals(listOf(entry), stored())

        vm.onAction(LogEntryAction.Apply)
        vm.onAction(LogEntryAction.Apply)

        // The page is free again a moment after the change is there.
        val state = vm.shown { it.editing == null && !it.busy }
        assertEquals("Lea" to null, state.partner to state.note)
        assertEquals(listOf(entry.copy(partner = "Lea", note = null)), stored())
    }

    @Test
    fun aViolationIsShownAtItsFieldAndNothingIsSaved() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()
        vm.onAction(LogEntryAction.Edit)
        vm.onAction(LogEntryAction.NoteChanged("x".repeat(2001)))

        vm.onAction(LogEntryAction.Apply)

        val fields = assertNotNull(vm.state.value.editing)
        assertEquals(listOf(HistoryField.NOTE to "string.length"), fields.errors.map { it.field to it.code })
        assertEquals(1, fields.refused)
        assertEquals(listOf(entry), stored())

        vm.onAction(LogEntryAction.NoteChanged("x"))
        assertEquals(emptyList(), vm.state.value.editing?.errors)
    }

    @Test
    fun aFailedSaveKeepsTheTexts() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()
        vm.onAction(LogEntryAction.Edit)
        vm.onAction(LogEntryAction.PartnerChanged("Lea"))
        database.openHelper.writableDatabase.execSQL("ALTER TABLE training_log RENAME TO hidden")

        vm.onAction(LogEntryAction.Apply)

        // The page is free again a moment after the failure is known.
        val state = vm.shown { it.saveFailed && !it.busy }
        assertEquals("Lea", state.editing?.form?.partner)
    }

    @Test
    fun backLeavesTheFieldsFirstAndAsksOnlyWithChanges() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()

        vm.onAction(LogEntryAction.Edit)
        vm.onAction(LogEntryAction.Back)
        assertNull(vm.state.value.editing)
        assertFalse(vm.state.value.closed)

        vm.onAction(LogEntryAction.Edit)
        vm.onAction(LogEntryAction.PartnerChanged("Lea"))
        vm.onAction(LogEntryAction.Back)
        assertTrue(vm.state.value.discardAsked)
        vm.onAction(LogEntryAction.DismissDialog)
        assertEquals("Lea", vm.state.value.editing?.form?.partner)

        vm.onAction(LogEntryAction.Back)
        vm.onAction(LogEntryAction.ConfirmDiscard)
        assertNull(vm.state.value.editing)
        assertFalse(vm.state.value.discardAsked)
        assertEquals("Jonas", vm.state.value.partner)

        vm.onAction(LogEntryAction.Back)
        assertTrue(vm.state.value.closed)
        assertEquals(listOf(entry), stored())
    }

    @Test
    fun deletingAsksAndThenCloses() = runTest {
        save(entry, entry.copy(uuid = UUID_2))
        val vm = viewModel()
        vm.ready()

        vm.onAction(LogEntryAction.Delete)
        assertTrue(vm.state.value.deleteAsked)
        vm.onAction(LogEntryAction.DismissDialog)
        assertFalse(vm.state.value.deleteAsked)
        assertEquals(2, stored().size)

        vm.onAction(LogEntryAction.Delete)
        vm.onAction(LogEntryAction.ConfirmDelete)

        val state = vm.shown { it.closed }
        assertFalse(state.deleteAsked)
        // It is still shown while the page slides out.
        assertNotNull(state.training)
        assertEquals(listOf(UUID_2), stored().map { it.uuid })
    }

    /** SPEC 6.1, 6.7: a deletion can be taken back. */
    @Test
    fun aDeletedTrainingCanBeRestored() = runTest {
        save(entry)
        val offered = mutableListOf<Undo>()
        val vm = LogEntryViewModel(UUID_1, log, MutableStateFlow(Locale.US), history, drafts, { offered += it }) {}
        vm.ready()

        vm.onAction(LogEntryAction.Delete)
        vm.onAction(LogEntryAction.ConfirmDelete)
        vm.shown { it.closed }

        assertEquals("Basics", offered.single().name)
        assertEquals(Undo.Kind.TRAINING, offered.single().kind)
        assertTrue(offered.single().restore())
        assertEquals(listOf(entry), stored())
    }

    @Test
    fun aFailedDeletionIsSaidAndThePageStays() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()
        database.openHelper.writableDatabase.execSQL("ALTER TABLE training_log RENAME TO hidden")

        vm.onAction(LogEntryAction.Delete)
        vm.onAction(LogEntryAction.ConfirmDelete)

        // The page is free again a moment after the failure is known.
        val state = vm.shown { it.deleteFailed && !it.busy }
        assertFalse(state.closed)
    }

    @Test
    fun closesWhenTheTrainingDisappears() = runTest {
        save(entry)
        val vm = viewModel()
        vm.ready()
        vm.onAction(LogEntryAction.Edit)

        log.value = HistoryState.Loaded(emptyList())

        assertNotNull(vm.shown { it.closed }.training)
    }

    /** A log that cannot be read says nothing about this training. */
    @Test
    fun aFailureDoesNotCloseThePage() = runTest {
        log.value = HistoryState.Failed
        val vm = viewModel()
        assertFalse(vm.shown { it.failed }.closed)
        vm.onAction(LogEntryAction.Retry)
        assertEquals(1, retries)

        save(entry)
        assertFalse(vm.ready().failed)

        log.value = HistoryState.Failed
        assertFalse(vm.state.value.failed)
        assertNotNull(vm.state.value.training)
    }

    /** After a death of the process there is a new view model with the same handle. */
    @Test
    fun whatWasTypedIsStillThereForThisTraining() = runTest {
        save(entry, entry.copy(uuid = UUID_2))
        val first = viewModel()
        first.ready()
        first.onAction(LogEntryAction.Edit)
        first.onAction(LogEntryAction.PartnerChanged("Lea"))
        first.onAction(LogEntryAction.NoteChanged("typed"))

        assertEquals(HistoryForm("Lea", "typed"), viewModel().ready().editing?.form)
        assertNull(viewModel(UUID_2).ready().editing)
    }

    /** A page that is left takes its texts with it. */
    @Test
    fun nothingTypedComesBackAfterLeaving() = runTest {
        save(entry)
        val store = ViewModelStore()
        val vm = viewModel()
        store.put("page", vm)
        vm.ready()
        vm.onAction(LogEntryAction.Edit)
        vm.onAction(LogEntryAction.PartnerChanged("Lea"))

        store.clear()

        assertNull(viewModel().ready().editing)
    }

    @Test
    fun suggestsEarlierPartnersWithEveryEdit() = runTest {
        save(entry, entry.copy(uuid = UUID_2, partner = "Lea"))
        val vm = viewModel()
        vm.ready()

        repeat(2) {
            vm.onAction(LogEntryAction.Edit)
            vm.onAction(LogEntryAction.PartnerChanged(""))
            vm.shown { it.editing?.suggestions?.toSet() == setOf("Jonas", "Lea") }
            vm.onAction(LogEntryAction.PartnerChanged("l"))
            vm.shown { it.editing?.suggestions == listOf("Lea") }
            vm.onAction(LogEntryAction.Back)
            vm.onAction(LogEntryAction.ConfirmDiscard)
        }
    }
}
