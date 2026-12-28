// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import de.rholab.stoerspiel.core.editing.DurationStepper
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.Duration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.feltToggle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.AppSwitch
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.icons.PencilIcon
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.editor_duration
import de.rholab.stoerspiel.ui.resources.editor_duration_hint
import de.rholab.stoerspiel.ui.resources.editor_less_time
import de.rholab.stoerspiel.ui.resources.editor_more_time
import de.rholab.stoerspiel.ui.resources.editor_player_switch_title
import de.rholab.stoerspiel.ui.resources.editor_title_edit
import de.rholab.stoerspiel.ui.components.LeftHandedSwitches
import de.rholab.stoerspiel.ui.resources.entry_apply
import de.rholab.stoerspiel.ui.resources.entry_changed
import de.rholab.stoerspiel.ui.resources.entry_default
import de.rholab.stoerspiel.ui.resources.entry_default_single
import de.rholab.stoerspiel.ui.resources.entry_default_switch
import de.rholab.stoerspiel.ui.resources.entry_label
import de.rholab.stoerspiel.ui.resources.entry_pause
import de.rholab.stoerspiel.ui.resources.entry_pause_last
import de.rholab.stoerspiel.ui.resources.entry_pause_less
import de.rholab.stoerspiel.ui.resources.entry_pause_more
import de.rholab.stoerspiel.ui.resources.entry_pause_none
import de.rholab.stoerspiel.ui.resources.entry_remove
import de.rholab.stoerspiel.ui.resources.entry_switch_off
import de.rholab.stoerspiel.ui.resources.entry_switch_on
import de.rholab.stoerspiel.ui.resources.entry_total
import de.rholab.stoerspiel.ui.resources.plan_entry_missing
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.exercise.STEP_SECONDS
import de.rholab.stoerspiel.ui.screens.exercise.StepButton
import de.rholab.stoerspiel.ui.screens.exercise.TextDialog
import de.rholab.stoerspiel.ui.screens.exercise.errorMessage
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

private enum class TimeField { DURATION, PAUSE }

/** The settings of one entry (EinstellSheet of the design system, SPEC 6.4). */
@Composable
internal fun EntrySheet(entry: EntrySheetState, onAction: (PlanEditorAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val colors = StoerspielTheme.colors
    var typing by rememberSaveable { mutableStateOf<TimeField?>(null) }
    AppSheet(onDismiss = { onAction(PlanEditorAction.CloseEntry) }) { closer ->
        val edit = stringResource(Res.string.editor_title_edit)
        SheetHeader(
            title = entry.title,
            label = stringResource(Res.string.entry_label, entry.number, entry.count),
            meta = entry.defaultDuration?.let {
                stringResource(
                    if (entry.defaultSwitch) Res.string.entry_default_switch else Res.string.entry_default_single,
                    it,
                )
            },
            action = if (entry.missing) {
                null
            } else {
                {
                    // The sheet slides out first, or it would lie over the editor of the exercise.
                    OutlineIconButton(PencilIcon, edit, {
                        closer.close { onAction(PlanEditorAction.OpenExercise(entry.exerciseId)) }
                    })
                }
            },
        )
        if (entry.missing) {
            Notice(stringResource(Res.string.plan_entry_missing))
        } else {
            TimeSetting(
                label = stringResource(Res.string.editor_duration),
                value = entry.duration.orEmpty(),
                note = if (entry.durationChanged) {
                    stringResource(Res.string.entry_changed, entry.defaultDuration.orEmpty())
                } else {
                    stringResource(Res.string.entry_default)
                },
                highlighted = entry.durationChanged,
                error = entry.timeError,
                less = stringResource(Res.string.editor_less_time),
                more = stringResource(Res.string.editor_more_time),
                onStep = { if (entry.canShorten || it > 0) onAction(PlanEditorAction.EntryStep(it)) },
                onType = { typing = TimeField.DURATION },
                canLess = entry.canShorten,
                canMore = entry.duration != LONGEST,
            )
            SwitchSetting(entry.switch) { onAction(PlanEditorAction.EntrySwitch(it)) }
        }

        entry.leftHanded?.let { hands ->
            LeftHandedSwitches(hands) { onAction(PlanEditorAction.EntryLeftHanded(it)) }
        }

        TimeSetting(
            label = stringResource(Res.string.entry_pause),
            value = entry.pause ?: stringResource(Res.string.entry_pause_none),
            error = entry.pauseError,
            less = stringResource(Res.string.entry_pause_less),
            more = stringResource(Res.string.entry_pause_more),
            onStep = { if (entry.pause != null || it > 0) onAction(PlanEditorAction.PauseStep(it)) },
            onType = { typing = TimeField.PAUSE },
            canLess = entry.pause != null,
            canMore = entry.pause != LONGEST,
        )
        if (entry.last) Notice(stringResource(Res.string.entry_pause_last))

        entry.total?.let {
            Row(Modifier.fillMaxWidth().padding(top = dimensions.space4), Arrangement.SpaceBetween) {
                val style = StoerspielTheme.typography.meta
                Text(stringResource(Res.string.entry_total), style = style, color = colors.mute)
                Text(it, style = style, color = colors.mute)
            }
        }
        PrimaryButton(
            stringResource(Res.string.entry_apply),
            { closer.close { onAction(PlanEditorAction.ApplyEntry) } },
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
            haptic = HapticFeedbackType.Confirm,
        )
        SheetTextButton(stringResource(Res.string.entry_remove)) {
            closer.close { onAction(PlanEditorAction.RemoveEntry) }
        }
    }
    typing?.let { field ->
        val duration = field == TimeField.DURATION
        TextDialog(
            stringResource(if (duration) Res.string.editor_duration else Res.string.entry_pause),
            (if (duration) entry.duration else entry.pause).orEmpty(),
            singleLine = true,
            onDismiss = { typing = null },
            hint = stringResource(Res.string.editor_duration_hint),
        ) {
            onAction(if (duration) PlanEditorAction.EntryTime(it) else PlanEditorAction.PauseTime(it))
            typing = null
        }
    }
}

/** Where the stepper ends, as it is shown. */
private val LONGEST = clockTime(Duration(DurationStepper.MAX_SECONDS))

/** A time as a counter `– 05:00 +`; a tap on the number allows typing (design-projekt.md, Formulare). */
@Composable
private fun TimeSetting(
    label: String,
    value: String,
    error: String?,
    less: String,
    more: String,
    onStep: (Int) -> Unit,
    onType: () -> Unit,
    canLess: Boolean,
    canMore: Boolean,
    note: String? = null,
    highlighted: Boolean = false,
) {
    val dimensions = StoerspielTheme.dimensions
    val colors = StoerspielTheme.colors
    HorizontalDivider(color = colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = dimensions.space2),
        horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = StoerspielTheme.typography.body)
            if (note != null) {
                Text(
                    note,
                    style = StoerspielTheme.typography.meta,
                    color = if (highlighted) colors.accent else colors.mute,
                )
            }
        }
        StepButton("−", less, enabled = canLess) { onStep(-STEP_SECONDS) }
        Text(
            value,
            Modifier.widthIn(min = 72.dp).heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onType)
                .padding(vertical = dimensions.space3),
            textAlign = TextAlign.Center,
            style = StoerspielTheme.typography.counter,
        )
        StepButton("+", more, enabled = canMore) { onStep(STEP_SECONDS) }
    }
    if (error != null) {
        val range = DurationRange.TRAINING
        Notice(errorMessage(error, mapOf("min" to range.min.format(), "max" to range.max.format())))
    }
}

@Composable
private fun SwitchSetting(on: Boolean, onChange: (Boolean) -> Unit) {
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(
                value = on,
                interactionSource = null,
                indication = RowPressIndication,
                role = Role.Switch,
                onValueChange = feltToggle(onChange),
            ),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.editor_player_switch_title), style = StoerspielTheme.typography.body)
            Text(
                stringResource(if (on) Res.string.entry_switch_on else Res.string.entry_switch_off),
                style = StoerspielTheme.typography.meta,
                color = StoerspielTheme.colors.mute,
            )
        }
        AppSwitch(on)
    }
}
