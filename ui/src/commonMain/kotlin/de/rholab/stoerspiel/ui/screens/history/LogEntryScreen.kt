// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.BackButton
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.OutlineButton
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.ShownWhenRefused
import de.rholab.stoerspiel.ui.components.SlidingPage
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.icons.PencilIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.BottomBar
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One training of the log (SPEC 6.7). The page where partner and note are changed slides in over it. */
@Composable
fun LogEntryScreen(state: LogEntryUiState, onAction: (LogEntryAction) -> Unit) {
    // Without the training there is nothing the texts could be saved to.
    SlidingPage(state.editing.takeUnless { state.failed }, below = { Details(state, onAction) }) { fields ->
        Editing(state, fields, onAction)
    }
    Question(
        state.discardAsked,
        Res.string.discard_title,
        Res.string.log_discard_text,
        Res.string.discard_confirm to { onAction(LogEntryAction.ConfirmDiscard) },
        Res.string.discard_keep to { onAction(LogEntryAction.DismissDialog) },
    )
    Question(
        state.deleteAsked,
        Res.string.log_delete_title,
        Res.string.log_delete_text,
        Res.string.delete_confirm to { onAction(LogEntryAction.ConfirmDelete) },
        Res.string.editor_cancel to { onAction(LogEntryAction.DismissDialog) },
        haptic = HapticFeedbackType.Reject,
    )
}

@Composable
private fun Question(
    visible: Boolean,
    title: StringResource,
    text: StringResource,
    confirm: Pair<StringResource, () -> Unit>,
    dismiss: Pair<StringResource, () -> Unit>,
    haptic: HapticFeedbackType? = null,
) = AppDialog(
    visible = visible,
    title = stringResource(title),
    onDismissRequest = dismiss.second,
    confirm = DialogAction(stringResource(confirm.first), confirm.second, haptic = haptic),
    dismiss = DialogAction(stringResource(dismiss.first), dismiss.second),
    content = { Text(stringResource(text)) },
)

@Composable
private fun Details(state: LogEntryUiState, onAction: (LogEntryAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.space4),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = dimensions.space3, end = dimensions.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(stringResource(Res.string.editor_back), { onAction(LogEntryAction.Back) })
            Spacer(Modifier.weight(1f))
            if (state.training != null) {
                OutlineIconButton(
                    BinIcon,
                    stringResource(Res.string.log_delete),
                    { onAction(LogEntryAction.Delete) },
                )
            }
        }
        // Above what scrolls, so that it is seen from everywhere, like the button that led to it.
        if (state.deleteFailed) {
            Column(Modifier.padding(horizontal = dimensions.space6)) {
                Notice(stringResource(Res.string.log_delete_failed))
            }
        }
        if (state.failed) {
            LogFailed(Modifier.padding(dimensions.space6)) { onAction(LogEntryAction.Retry) }
        }
        state.training?.let { training ->
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    // The page lies over the bottom navigation, so it keeps clear of the system bar itself.
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = dimensions.space6)
                    .padding(top = dimensions.space3, bottom = dimensions.space6),
            ) {
                Training(training)
                Texts(state, onAction)
            }
        }
    }
}

@Composable
private fun Training(training: TrainingFacts) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Text(training.date, color = StoerspielTheme.colors.mute, style = typography.bodySmall)
    Text(
        training.planName,
        Modifier.padding(top = dimensions.space1).semantics { heading() },
        style = typography.title,
    )
    if (training.aborted) {
        Row(
            Modifier.padding(top = dimensions.space2),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(WarningIcon, contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(Res.string.log_aborted), style = typography.bodySmall)
        }
    }
    // The net reaches over the plate, so there is room around it.
    Figures(training, Modifier.padding(vertical = dimensions.space6))
    PlayedExercises(training.exercises)
}

@Composable
private fun Texts(state: LogEntryUiState, onAction: (LogEntryAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxWidth().padding(top = dimensions.space5),
        verticalArrangement = Arrangement.spacedBy(dimensions.space4),
    ) {
        Labelled(Res.string.log_partner, state.partner, Res.string.log_alone)
        Labelled(Res.string.log_note, state.note, Res.string.log_no_note)
        OutlineButton(
            stringResource(Res.string.log_edit),
            PencilIcon,
            { onAction(LogEntryAction.Edit) },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Labelled(label: StringResource, text: String?, none: StringResource) {
    val colors = StoerspielTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space1)) {
        Text(stringResource(label).uppercase(), color = colors.mute, style = StoerspielTheme.typography.label)
        Text(
            text ?: stringResource(none),
            color = if (text == null) colors.mute else colors.ink,
            style = StoerspielTheme.typography.body,
        )
    }
}

/** Partner and note, which count only with "Apply". */
@Composable
private fun Editing(state: LogEntryUiState, fields: LogFieldsState, onAction: (LogEntryAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        val title = @Composable { modifier: Modifier ->
            Text(stringResource(Res.string.log_edit_title), modifier.semantics { heading() }, style = typography.title)
        }
        val back = @Composable { modifier: Modifier ->
            BackButton(stringResource(Res.string.editor_back), { onAction(LogEntryAction.Back) }, modifier)
        }
        if (LocalDensity.current.fontScale >= LARGE_TEXT) {
            // Beside "Back" the words of the title would be broken apart.
            back(Modifier.padding(start = dimensions.space3))
            title(Modifier.padding(horizontal = dimensions.space6))
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = dimensions.space6, end = dimensions.space4),
                horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                title(Modifier.weight(1f))
                back(Modifier)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = dimensions.space6)
                .padding(top = dimensions.space2, bottom = dimensions.space5),
            verticalArrangement = Arrangement.spacedBy(dimensions.space5),
        ) {
            state.training?.let {
                Text(
                    it.planName + " · " + it.date,
                    color = StoerspielTheme.colors.mute,
                    style = typography.bodySmall,
                )
            }
            LogFields(
                fields,
                onPartner = { onAction(LogEntryAction.PartnerChanged(it)) },
                onNote = { onAction(LogEntryAction.NoteChanged(it)) },
            )
            ShownWhenRefused(fields.refused, state.saveFailed) {
                if (state.saveFailed) Notice(stringResource(Res.string.log_edit_failed))
            }
        }
        BottomBar(stringResource(Res.string.entry_apply), enabled = !state.busy) { onAction(LogEntryAction.Apply) }
    }
}
