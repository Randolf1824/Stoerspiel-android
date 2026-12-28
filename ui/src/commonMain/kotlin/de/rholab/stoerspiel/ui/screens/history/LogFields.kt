// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.history.HistoryFormError
import de.rholab.stoerspiel.ui.components.AppTextField
import de.rholab.stoerspiel.ui.components.ShownWhenRefused
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.exercise.errorMessage
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

internal const val PARTNER_FIELD = "log-partner"
internal const val NOTE_FIELD = "log-note"

/**
 * What the user types about a training, right after it or later (SPEC 6.7).
 *
 * @property suggestions partners of earlier trainings that fit what is typed
 * @property refused counts the refused saves; each new one scrolls to the first error
 */
data class LogFieldsState(
    val form: HistoryForm = HistoryForm(),
    val suggestions: List<String> = emptyList(),
    val errors: List<HistoryFormError> = emptyList(),
    val refused: Int = 0,
)

/** Partner with the suggestions as rows below it, and the note. */
@Composable
internal fun LogFields(state: LogFieldsState, onPartner: (String) -> Unit, onNote: (String) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val first = HistoryField.entries.firstOrNull { field -> state.errors.any { it.field == field } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dimensions.space5)) {
        Column {
            ShownWhenRefused(state.refused, first == HistoryField.PARTNER) {
                AppTextField(
                    stringResource(Res.string.log_partner),
                    state.form.partner,
                    onPartner,
                    Modifier.testTag(PARTNER_FIELD),
                    error = state.has(HistoryField.PARTNER),
                )
                Errors(state, HistoryField.PARTNER)
            }
            Suggestions(state.suggestions, onPartner)
        }
        ShownWhenRefused(state.refused, first == HistoryField.NOTE) {
            AppTextField(
                stringResource(Res.string.log_note),
                state.form.note,
                onNote,
                Modifier.testTag(NOTE_FIELD),
                singleLine = false,
                minLines = 3,
                placeholder = stringResource(Res.string.log_note_hint),
                error = state.has(HistoryField.NOTE),
            )
            Errors(state, HistoryField.NOTE)
        }
    }
}

private fun LogFieldsState.has(field: HistoryField) = errors.any { it.field == field }

@Composable
private fun Errors(state: LogFieldsState, field: HistoryField) {
    for (error in state.errors.filter { it.field == field }) Notice(errorMessage(error.code, error.args))
}

@Composable
private fun Suggestions(names: List<String>, onChosen: (String) -> Unit) {
    val focus = LocalFocusManager.current
    for (name in names) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(interactionSource = null, indication = RowPressIndication, role = Role.Button) {
                    onChosen(name)
                    // Done with this field: the keyboard makes room for the rest.
                    focus.clearFocus()
                }
                .padding(vertical = StoerspielTheme.dimensions.space3),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(name, style = StoerspielTheme.typography.body)
        }
        HorizontalDivider(color = StoerspielTheme.colors.rule)
    }
}
