// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.history.HistoryFormResult
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.run.PendingResult
import de.rholab.stoerspiel.run.SessionSnapshotStore
import de.rholab.stoerspiel.ui.screens.history.LogFieldsState
import de.rholab.stoerspiel.ui.screens.history.ResultAction
import de.rholab.stoerspiel.ui.screens.history.ResultUiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val UUID = "result_uuid"
private const val PARTNER = "result_partner"
private const val NOTE = "result_note"

sealed interface ResultState {
    /** The app has just started. */
    data object Loading : ResultState

    data object None : ResultState

    /** Nothing else can be done before it is saved or discarded (SPEC 6.7). */
    data class Form(val screen: ResultUiState) : ResultState
}

/**
 * The form after a training. What was typed survives turning the phone and the death of the process in [kept]; the
 * training itself is in [sessions].
 */
class ResultViewModel(
    private val sessions: SessionSnapshotStore,
    private val history: HistoryRepository,
    private val kept: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ResultState>(ResultState.Loading)
    val state: StateFlow<ResultState> = mutableState.asStateFlow()

    private val form get() = (state.value as? ResultState.Form)?.screen

    init {
        viewModelScope.launch {
            sessions.result.collectLatest { result ->
                when (result) {
                    PendingResult.Loading -> Unit
                    PendingResult.None -> mutableState.value = ResultState.None
                    is PendingResult.Waiting -> {
                        val fields = LogFieldsState(typedFor(result.entry.uuid))
                        mutableState.value = ResultState.Form(ResultUiState(factsOf(result.entry, uiLocale()), fields))
                        suggest()
                    }
                }
            }
        }
    }

    fun onAction(action: ResultAction) {
        when (action) {
            is ResultAction.PartnerChanged -> type(HistoryField.PARTNER, action.partner)
            is ResultAction.NoteChanged -> type(HistoryField.NOTE, action.note)
            ResultAction.Save -> save()
            ResultAction.Discard -> change { if (it.saving) it else it.copy(discardAsked = true) }
            ResultAction.DismissDialog -> change { it.copy(discardAsked = false) }
            ResultAction.ConfirmDiscard -> if (form?.saving == false) waiting()?.let { sessions.settle(it.uuid) }
        }
    }

    private fun waiting() = (sessions.result.value as? PendingResult.Waiting)?.entry

    private fun change(change: (ResultUiState) -> ResultUiState) =
        mutableState.update { if (it is ResultState.Form) ResultState.Form(change(it.screen)) else it }

    private fun type(field: HistoryField, text: String) {
        if (form == null) return
        kept[if (field == HistoryField.PARTNER) PARTNER else NOTE] = text.take(KEPT_CHARS)
        change { it.copy(fields = it.fields.typed(field, text)) }
    }

    /** Empty for another training than the last one. */
    private fun typedFor(uuid: String): HistoryForm {
        if (kept.get<String>(UUID) != uuid) {
            kept[UUID] = uuid
            kept[PARTNER] = ""
            kept[NOTE] = ""
        }
        return HistoryForm(kept.get<String>(PARTNER).orEmpty(), kept.get<String>(NOTE).orEmpty())
    }

    private suspend fun suggest() {
        val partner = state.map { (it as? ResultState.Form)?.screen?.fields?.form?.partner.orEmpty() }
        suggestions(history.state, partner).collect { names ->
            change { it.copy(fields = it.fields.copy(suggestions = names)) }
        }
    }

    private fun save() {
        val screen = form ?: return
        val entry = waiting() ?: return
        if (screen.saving) return
        when (val result = screen.fields.form.validate()) {
            is HistoryFormResult.Invalid -> change {
                it.copy(
                    fields = it.fields.copy(errors = result.errors, refused = it.fields.refused + 1),
                    saveFailed = false,
                )
            }
            is HistoryFormResult.Valid -> {
                change { it.copy(saving = true, saveFailed = false, fields = it.fields.copy(errors = emptyList())) }
                // First the log, then the result is dropped: the other way round a crash would lose it. Both, even if
                // the user leaves the app meanwhile.
                viewModelScope.launch {
                    withContext(NonCancellable) {
                        if (history.add(entry.copy(partner = result.partner, note = result.note))) {
                            sessions.settle(entry.uuid)
                        } else {
                            change {
                                val fields = it.fields.copy(refused = it.fields.refused + 1)
                                it.copy(saving = false, saveFailed = true, fields = fields)
                            }
                        }
                    }
                }
            }
        }
    }
}
