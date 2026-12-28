// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.data.undo.Undo
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.history.HistoryFormResult
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.ui.screens.history.LogEntryAction
import de.rholab.stoerspiel.ui.screens.history.LogEntryUiState
import de.rholab.stoerspiel.ui.screens.history.LogFieldsState
import de.rholab.stoerspiel.ui.screens.history.TrainingFacts
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val UUID = "log_uuid"
private const val PARTNER = "log_partner"
private const val NOTE = "log_note"

/**
 * One training of the log (SPEC 6.7). One instance belongs to one visit.
 *
 * @param log the log as the tab has read it, `null` while it is read
 * @param drafts keeps what is typed over a death of the process, for as long as the page is open
 * @param retry reads [log] again after a failure
 */
class LogEntryViewModel(
    private val uuid: String,
    private val log: StateFlow<HistoryState?>,
    locale: StateFlow<Locale>,
    private val history: HistoryRepository,
    private val drafts: SavedStateHandle,
    private val offerUndo: (Undo) -> Unit = {},
    private val retry: () -> Unit,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LogEntryUiState(editing = draft()?.let { LogFieldsState(it) }))
    val state: StateFlow<LogEntryUiState> = mutableState.asStateFlow()

    private var entry: HistoryEntry? = null

    init {
        viewModelScope.launch { combine(log, locale, ::Pair).collect { (log, locale) -> follow(log, locale) } }
        viewModelScope.launch {
            state.map { it.editing != null }.distinctUntilChanged().collectLatest { editing ->
                if (editing) suggest()
            }
        }
    }

    private fun follow(log: HistoryState?, locale: Locale) {
        when (log) {
            null -> Unit
            // What is shown already stays; it is not wrong because the log cannot be read any more.
            HistoryState.Failed -> mutableState.update { it.copy(failed = it.training == null) }
            is HistoryState.Loaded -> {
                val found = log.entries.find { it.uuid == uuid }
                if (found == null) close() else show(found, factsOf(found, locale, withYear = true))
            }
        }
    }

    private fun show(found: HistoryEntry, facts: TrainingFacts) {
        entry = found
        mutableState.update {
            it.copy(
                training = facts,
                failed = false,
                partner = found.partner.orNone(),
                note = found.note.orNone(),
            )
        }
    }

    private suspend fun suggest() =
        suggestions(log, state.mapNotNull { it.editing?.form?.partner }).collect { names ->
            changeFields { it.copy(suggestions = names) }
        }

    fun onAction(action: LogEntryAction) {
        val current = state.value
        // While something is written, everything waits for its outcome.
        if (current.closed || current.busy) return
        when (action) {
            LogEntryAction.Back -> back()
            LogEntryAction.Retry -> retry()
            LogEntryAction.Edit -> entry?.let { edit(HistoryForm.of(it)) }
            is LogEntryAction.PartnerChanged -> type(HistoryField.PARTNER, action.partner)
            is LogEntryAction.NoteChanged -> type(HistoryField.NOTE, action.note)
            LogEntryAction.Apply -> apply()
            LogEntryAction.ConfirmDiscard -> stopEditing()
            LogEntryAction.Delete -> mutableState.update { it.copy(deleteAsked = true, deleteFailed = false) }
            LogEntryAction.ConfirmDelete -> delete()
            LogEntryAction.DismissDialog ->
                mutableState.update { it.copy(deleteAsked = false, discardAsked = false) }
        }
    }

    private fun changeFields(change: (LogFieldsState) -> LogFieldsState) =
        mutableState.update { it.copy(editing = it.editing?.let(change)) }

    private fun back() {
        val form = state.value.editing?.form
        when {
            form == null -> close()
            form == entry?.let(HistoryForm::of) -> stopEditing()
            else -> mutableState.update { it.copy(discardAsked = true) }
        }
    }

    private fun edit(form: HistoryForm) {
        keep(form)
        mutableState.update { it.copy(editing = LogFieldsState(form), saveFailed = false, deleteFailed = false) }
    }

    private fun type(field: HistoryField, text: String) {
        changeFields { it.typed(field, text) }
        state.value.editing?.let { keep(it.form) }
    }

    private fun stopEditing() {
        dropDraft()
        mutableState.update { it.copy(editing = null, saveFailed = false, discardAsked = false) }
    }

    private fun apply() {
        val fields = state.value.editing ?: return
        val old = entry ?: return
        when (val result = fields.form.validate()) {
            is HistoryFormResult.Invalid -> mutableState.update {
                it.copy(
                    editing = fields.copy(errors = result.errors, refused = fields.refused + 1),
                    saveFailed = false,
                )
            }
            is HistoryFormResult.Valid -> write {
                if (history.edit(uuid, result.partner, result.note)) {
                    // At once; the log itself follows a moment later.
                    val facts = state.value.training
                    if (facts != null) show(old.copy(partner = result.partner, note = result.note), facts)
                    stopEditing()
                } else {
                    changeFields { it.copy(refused = it.refused + 1) }
                    mutableState.update { it.copy(saveFailed = true) }
                }
            }
        }
    }

    private fun delete() {
        if (!state.value.deleteAsked) return
        val deleted = entry
        write {
            if (history.delete(uuid)) {
                if (deleted != null) {
                    offerUndo(Undo(deleted.planName, Undo.Kind.TRAINING) { history.add(deleted) })
                }
                close()
            } else {
                mutableState.update { it.copy(deleteFailed = true) }
            }
        }
    }

    /** To the end, even if the user leaves the app meanwhile. */
    private fun write(block: suspend () -> Unit) {
        mutableState.update { it.copy(busy = true, saveFailed = false, deleteAsked = false) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                block()
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private fun close() {
        dropDraft()
        mutableState.update { it.copy(closed = true, deleteAsked = false, discardAsked = false) }
    }

    private fun draft(): HistoryForm? {
        if (drafts.get<String>(UUID) != uuid) return null
        return HistoryForm(drafts.get<String>(PARTNER).orEmpty(), drafts.get<String>(NOTE).orEmpty())
    }

    private fun keep(form: HistoryForm) {
        drafts[UUID] = uuid
        drafts[PARTNER] = form.partner.take(KEPT_CHARS)
        drafts[NOTE] = form.note.take(KEPT_CHARS)
    }

    private fun dropDraft() {
        if (drafts.get<String>(UUID) != uuid) return
        for (key in listOf(UUID, PARTNER, NOTE)) drafts.remove<String>(key)
    }

    // The page is left for good; a death of the process does not come by here.
    override fun onCleared() = dropDraft()
}
