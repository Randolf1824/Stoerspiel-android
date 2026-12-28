// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.schedule

import de.rholab.stoerspiel.ui.components.PageHeader
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.MiniTable
import de.rholab.stoerspiel.ui.components.SheetCloser
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.components.label
import de.rholab.stoerspiel.ui.components.shortLabel
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.icons.ChevronIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.BottomBar
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

private val ROW_HEIGHT = 64.dp
private val DAY_WIDTH = 32.dp
private val TABLE_WIDTH = 30.dp

/** The week schedule (SPEC 6.8): seven days from Monday, a plan or no training for each. */
@Composable
fun ScheduleScreen(state: ScheduleUiState, onAction: (ScheduleAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        Column(Modifier.weight(1f)) {
            PageHeader(stringResource(Res.string.schedule_title)) { onAction(ScheduleAction.Back) }
            when (state.status) {
                EditorStatus.LOADING -> Unit
                EditorStatus.MISSING -> Text(
                    stringResource(Res.string.library_failed),
                    Modifier.padding(horizontal = dimensions.space6, vertical = dimensions.space5),
                    style = StoerspielTheme.typography.body,
                )
                EditorStatus.READY -> Week(state, onAction, Modifier.weight(1f))
            }
        }
        if (state.status == EditorStatus.READY) {
            BottomBar(stringResource(Res.string.editor_save), enabled = !state.saving) {
                onAction(ScheduleAction.Save)
            }
        }
    }
    state.picking?.let { PlanSheet(it, state, onAction) }
    AppDialog(
        visible = state.discardAsked,
        title = stringResource(Res.string.discard_title),
        onDismissRequest = { onAction(ScheduleAction.DismissDialog) },
        confirm = DialogAction(stringResource(Res.string.discard_confirm), { onAction(ScheduleAction.ConfirmDiscard) }),
        dismiss = DialogAction(stringResource(Res.string.discard_keep), { onAction(ScheduleAction.DismissDialog) }),
        content = { Text(stringResource(Res.string.schedule_discard_text)) },
    )
    AppDialog(
        visible = state.replaceAsked,
        title = stringResource(Res.string.schedule_replace_title),
        onDismissRequest = { onAction(ScheduleAction.DismissDialog) },
        confirm = DialogAction(
            stringResource(Res.string.schedule_replace_confirm),
            { onAction(ScheduleAction.ConfirmReplace) },
        ),
        dismiss = DialogAction(stringResource(Res.string.editor_cancel), { onAction(ScheduleAction.DismissDialog) }),
        content = { Text(stringResource(Res.string.schedule_replace_text)) },
    )
}

@Composable
private fun Week(state: ScheduleUiState, onAction: (ScheduleAction) -> Unit, modifier: Modifier) {
    val dimensions = StoerspielTheme.dimensions
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = dimensions.space6)) {
        Text(
            stringResource(Res.string.schedule_intro),
            Modifier.padding(top = dimensions.space2, bottom = dimensions.space4),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.bodySmall,
        )
        if (state.invalidFile) Notice(stringResource(Res.string.schedule_invalid))
        for (row in state.days) Day(row) { onAction(ScheduleAction.OpenDay(row.day)) }
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        if (state.droppedFields.isNotEmpty()) {
            Notice(stringResource(Res.string.editor_dropped, state.droppedFields.joinToString(", ")))
        }
        if (state.saveFailed) Notice(stringResource(Res.string.editor_save_failed))
    }
}

@Composable
private fun Day(row: DayRow, onClick: () -> Unit) {
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    val name = stringResource(row.day.label)
    Column(Modifier.fillMaxWidth().clickable(null, RowPressIndication, role = Role.Button, onClick = onClick)) {
        HorizontalDivider(color = colors.rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).padding(vertical = StoerspielTheme.dimensions.space2),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(row.day.shortLabel),
                Modifier.widthIn(min = DAY_WIDTH).semantics { contentDescription = name },
                style = typography.index,
            )
            Box(Modifier.size(TABLE_WIDTH, 36.dp)) { if (row.planId != null) MiniTable() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (row.planName == null) {
                    Text(stringResource(Res.string.schedule_none), color = colors.mute, style = typography.body)
                } else {
                    Text(row.planName, style = typography.body)
                }
                row.problem?.let { problem ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(WarningIcon, contentDescription = null, Modifier.size(16.dp))
                        Text(
                            stringResource(
                                when (problem) {
                                    DayProblem.MISSING -> Res.string.schedule_missing
                                    DayProblem.NOT_STARTABLE -> Res.string.schedule_not_startable
                                },
                            ),
                            style = typography.meta,
                        )
                    }
                }
                if (row.today) {
                    Text(stringResource(Res.string.nav_today), color = colors.accent, style = typography.meta)
                }
            }
            Icon(ChevronIcon, contentDescription = null, Modifier.size(18.dp), tint = colors.mute)
        }
    }
}

/** "No training" and every plan; a tap chooses and closes. */
@Composable
private fun PlanSheet(day: Weekday, state: ScheduleUiState, onAction: (ScheduleAction) -> Unit) {
    val chosen = state.days.firstOrNull { it.day == day }?.planId
    AppSheet(onDismiss = { onAction(ScheduleAction.ClosePicker) }) { closer ->
        SheetHeader(stringResource(day.label), label = stringResource(Res.string.schedule_title))
        Choice(stringResource(Res.string.schedule_none), null, chosen == null, closer) {
            onAction(ScheduleAction.ChoosePlan(null))
        }
        for (plan in state.choices) {
            val hint = if (plan.startable) null else stringResource(Res.string.schedule_not_startable)
            Choice(plan.name, hint, chosen == plan.id, closer) { onAction(ScheduleAction.ChoosePlan(plan.id)) }
        }
    }
}

@Composable
private fun Choice(title: String, hint: String?, selected: Boolean, closer: SheetCloser, choose: () -> Unit) {
    val colors = StoerspielTheme.colors
    Column {
        HorizontalDivider(color = colors.rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .selectable(selected, null, RowPressIndication, role = Role.RadioButton) { closer.close(choose) }
                .padding(vertical = StoerspielTheme.dimensions.space2),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = StoerspielTheme.typography.body)
                if (hint != null) Text(hint, color = colors.mute, style = StoerspielTheme.typography.meta)
            }
            if (selected) Icon(CheckIcon, contentDescription = null, Modifier.size(20.dp))
        }
    }
}
