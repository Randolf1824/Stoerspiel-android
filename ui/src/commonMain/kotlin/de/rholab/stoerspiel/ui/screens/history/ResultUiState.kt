// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

/** A training that is over and waits to be saved or discarded (SPEC 6.7). */
data class ResultUiState(
    val training: TrainingFacts,
    val fields: LogFieldsState = LogFieldsState(),
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val discardAsked: Boolean = false,
)

sealed interface ResultAction {
    data class PartnerChanged(val partner: String) : ResultAction

    data class NoteChanged(val note: String) : ResultAction

    data object Save : ResultAction

    data object Discard : ResultAction

    data object DismissDialog : ResultAction

    data object ConfirmDiscard : ResultAction
}
