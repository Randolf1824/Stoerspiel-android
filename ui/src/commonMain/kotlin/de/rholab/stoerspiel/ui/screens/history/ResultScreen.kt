// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.FiguresTable
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.components.ShownWhenRefused
import de.rholab.stoerspiel.ui.components.TableCard
import de.rholab.stoerspiel.ui.icons.InfoIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.exercise.SaveBar
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The form after a training (SPEC 6.7). Only "Save" stays at the lower edge; everything else scrolls, so that the
 * fields have room above the keyboard and in landscape.
 */
@Composable
fun ResultScreen(state: ResultUiState, onAction: (ResultAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    val colors = StoerspielTheme.colors
    val training = state.training
    Surface(Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.ink) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = dimensions.space6)
                    .padding(top = dimensions.pageTop, bottom = dimensions.space3),
                verticalArrangement = Arrangement.spacedBy(dimensions.space5),
            ) {
                Column {
                    Text(training.planName, style = typography.bodySmall, color = colors.mute)
                    Text(
                        stringResource(if (training.aborted) Res.string.result_aborted else Res.string.result_done),
                        modifier = Modifier.asHeading(),
                        style = typography.display,
                        // One long word: with large type it would be broken apart.
                        autoSize = TextAutoSize.StepBased(20.sp, maxFontSize = typography.display.fontSize),
                        maxLines = 1,
                    )
                    Text(training.date, style = typography.bodySmall, color = colors.mute)
                }
                Figures(training)
                if (training.aborted) {
                    AbortedNote()
                    PlayedExercises(training.exercises)
                }
                LogFields(
                    state.fields,
                    onPartner = { onAction(ResultAction.PartnerChanged(it)) },
                    onNote = { onAction(ResultAction.NoteChanged(it)) },
                )
                Column {
                    ShownWhenRefused(state.fields.refused, state.saveFailed) {
                        if (state.saveFailed) Notice(stringResource(Res.string.result_save_failed))
                    }
                    SheetTextButton(stringResource(Res.string.result_discard)) { onAction(ResultAction.Discard) }
                }
            }
            SaveBar(state.saving) { onAction(ResultAction.Save) }
        }
    }
    AppDialog(
        title = stringResource(Res.string.result_discard_title),
        onDismissRequest = { onAction(ResultAction.DismissDialog) },
        confirm = DialogAction(
            stringResource(Res.string.discard_confirm),
            { onAction(ResultAction.ConfirmDiscard) },
        ),
        dismiss = DialogAction(
            stringResource(Res.string.result_discard_keep),
            { onAction(ResultAction.DismissDialog) },
        ),
        visible = state.discardAsked,
        content = { Text(stringResource(Res.string.result_discard_text)) },
    )
}

/** Side by side; with large type below each other, because the halves of the table get too narrow for the words. */
@Composable
internal fun Figures(training: TrainingFacts, modifier: Modifier = Modifier) {
    val activeTime = training.activeTime
    val total = training.total
    val counts = listOfNotNull(
        "${training.completed}" to pluralStringResource(Res.plurals.result_of_exercises, total, total),
        training.skipped?.let { "$it" to stringResource(Res.string.result_skipped) },
    )
    val typography = StoerspielTheme.typography
    val label = stringResource(Res.string.result_active_time)
    if (LocalDensity.current.fontScale <= LARGE_TYPE) {
        FiguresTable(activeTime, label, counts, modifier, numberWeight = FontWeight.Normal)
        return
    }
    TableCard(
        modifier.fillMaxWidth(),
        top = {
            Text(activeTime, style = typography.figure.copy(fontWeight = FontWeight.Normal))
            Text(label.uppercase(), color = StoerspielTheme.colors.tableMute, style = typography.label)
        },
        bottom = { for ((number, word) in counts) Text("$number $word", style = typography.bodySmall) },
    )
}

private const val LARGE_TYPE = 1.3f

/** Hinweiszeile of the design system. */
@Composable
private fun AbortedNote() {
    val dimensions = StoerspielTheme.dimensions
    Row(
        Modifier.fillMaxWidth().border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .padding(dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
    ) {
        Icon(InfoIcon, contentDescription = null)
        Text(stringResource(Res.string.result_aborted_note), style = StoerspielTheme.typography.bodySmall)
    }
}
