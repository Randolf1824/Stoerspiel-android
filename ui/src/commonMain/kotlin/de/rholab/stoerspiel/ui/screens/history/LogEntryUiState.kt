// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

/**
 * One training of the log (SPEC 6.7).
 *
 * @property training `null` until it is read
 * @property failed the log cannot be read, and there is nothing to show yet
 * @property partner `null` if there is none, as is [note]
 * @property editing the fields for partner and note, `null` while they are not being changed
 * @property closed it is deleted; the page still shows it while it leaves
 */
data class LogEntryUiState(
    val training: TrainingFacts? = null,
    val failed: Boolean = false,
    val partner: String? = null,
    val note: String? = null,
    val editing: LogFieldsState? = null,
    val busy: Boolean = false,
    val saveFailed: Boolean = false,
    val deleteFailed: Boolean = false,
    val deleteAsked: Boolean = false,
    val discardAsked: Boolean = false,
    val closed: Boolean = false,
) {
    /** For while something else covers the page; they come back afterwards. */
    fun withoutQuestions() = copy(deleteAsked = false, discardAsked = false)
}

sealed interface LogEntryAction {
    data object Back : LogEntryAction

    data object Retry : LogEntryAction

    data object Edit : LogEntryAction

    data class PartnerChanged(val partner: String) : LogEntryAction

    data class NoteChanged(val note: String) : LogEntryAction

    data object Apply : LogEntryAction

    data object ConfirmDiscard : LogEntryAction

    data object Delete : LogEntryAction

    data object ConfirmDelete : LogEntryAction

    data object DismissDialog : LogEntryAction
}
