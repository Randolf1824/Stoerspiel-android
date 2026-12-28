// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.today

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.MiniTable
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.components.TableCard
import de.rholab.stoerspiel.ui.components.dashedBorder
import de.rholab.stoerspiel.ui.icons.PlayIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The start page (SPEC 6.0): one tap to the training, no statistics. */
@Composable
fun TodayScreen(state: TodayUiState, onAction: (TodayAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dimensions.space6)
            .padding(top = dimensions.pageTop, bottom = dimensions.space6),
    ) {
        Text(state.date.uppercase(), color = StoerspielTheme.colors.mute, style = typography.label)
        Text(stringResource(Res.string.nav_today), Modifier.padding(top = 10.dp).asHeading(), style = typography.display)
        // Before everything else (SPEC 6.0).
        state.resume?.let { ResumeBox(it, onAction) }
        when (state.status) {
            TodayStatus.LOADING -> Unit
            TodayStatus.FAILED -> Text(
                stringResource(Res.string.library_failed),
                Modifier.padding(top = dimensions.space5),
                style = typography.body,
            )
            TodayStatus.NO_PLANS -> {
                state.notice?.let { NoticeBox(it) { onAction(TodayAction.OpenSchedule) } }
                NoPlans({ onAction(TodayAction.NewPlan) }) { onAction(TodayAction.ScanPlan) }
            }
            TodayStatus.READY -> Plans(state, onAction)
        }
    }
}

@Composable
private fun Plans(state: TodayUiState, onAction: (TodayAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    state.notice?.let { NoticeBox(it) { onAction(TodayAction.OpenSchedule) } }
    val due = state.due
    if (due != null) DueCard(due, onAction)
    val heading = if (due == null) Res.string.today_choose else Res.string.today_more
    if (due == null || state.plans.isNotEmpty()) {
        Text(
            stringResource(heading),
            Modifier.padding(top = dimensions.space9, bottom = dimensions.space1),
            style = StoerspielTheme.typography.section,
        )
    }
    if (due == null && state.plans.isEmpty()) {
        Text(stringResource(Res.string.today_none_startable), style = StoerspielTheme.typography.bodySmall)
    }
    state.plans.forEachIndexed { index, plan ->
        PlanRow(
            title = plan.name,
            meta = figures(plan.entries, plan.total),
            onClick = { onAction(TodayAction.Preview(plan.id)) },
            divider = index < state.plans.lastIndex,
            leading = { MiniTable() },
        )
    }
}

@Composable
private fun figures(entries: Int, total: String) =
    "$entries " + pluralStringResource(Res.plurals.exercise_word, entries) + " · " + total

/** The plan of the day on the table: the net parts what it is from the button that starts it. */
@Composable
private fun DueCard(plan: DuePlan, onAction: (TodayAction) -> Unit) {
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    val preview = { onAction(TodayAction.Preview(plan.id)) }
    TableCard(
        // Anywhere on the table leads to the details; only the start button does something else.
        Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space6)
            .clickable(role = Role.Button, onClick = preview),
        top = {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        stringResource(Res.string.plan_card_label).uppercase(),
                        color = colors.tableMute,
                        style = typography.label,
                    )
                    Text(
                        stringResource(Res.string.today_details),
                        color = colors.tableMute,
                        style = typography.meta,
                        textDecoration = TextDecoration.Underline,
                    )
                }
                Text(plan.name, Modifier.padding(top = 8.dp), style = typography.section)
                Text(
                    figures(plan.exercises.size, plan.total),
                    Modifier.padding(top = 6.dp),
                    color = colors.tableMute,
                    style = typography.bodySmall,
                )
                Text(
                    plan.exercises.joinToString(" · "),
                    Modifier.padding(top = 12.dp),
                    style = typography.bodySmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        bottom = {
            PrimaryButton(
                stringResource(Res.string.start_training),
                { onAction(TodayAction.Start(plan.id)) },
                Modifier.fillMaxWidth(),
                haptic = HapticFeedbackType.Confirm,
                icon = PlayIcon,
                onTable = true,
            )
        },
    )
}

@Composable
private fun ResumeBox(resume: TodayResume, onAction: (TodayAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Column(
        Modifier.fillMaxWidth().padding(top = dimensions.space5)
            .border(1.5.dp, StoerspielTheme.colors.ink, StoerspielTheme.shape)
            .padding(dimensions.space4),
    ) {
        Text(stringResource(Res.string.resume_title).uppercase(), style = typography.label)
        Text(resume.plan, Modifier.padding(top = dimensions.space2), style = typography.section)
        Text(
            stringResource(
                Res.string.resume_text,
                resume.number,
                resume.count,
                resume.exercise,
                resume.remaining,
                resume.started,
            ),
            Modifier.padding(top = dimensions.space1),
            color = StoerspielTheme.colors.mute,
            style = typography.bodySmall,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = dimensions.space4),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.run_stop),
                Modifier.weight(1f).heightIn(min = dimensions.touchMin)
                    .clip(StoerspielTheme.shape)
                    .clickable(role = Role.Button) { onAction(TodayAction.EndResume) }
                    .padding(vertical = dimensions.space3),
                style = typography.button,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(
                stringResource(Res.string.resume_continue),
                { onAction(TodayAction.Resume) },
                Modifier.weight(1f),
                haptic = HapticFeedbackType.Confirm,
            )
        }
    }
}

/** Hinweiszeile of the design system: stays until the state is put right. */
@Composable
private fun NoticeBox(notice: TodayNotice, onOpenSchedule: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(top = dimensions.space5)
            .border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .padding(horizontal = 14.dp, vertical = dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(WarningIcon, contentDescription = null)
        Column {
            Text(
                when (notice) {
                    is TodayNotice.PlanMissing -> stringResource(Res.string.today_plan_missing, notice.id)
                    is TodayNotice.PlanNotStartable ->
                        stringResource(Res.string.today_plan_not_startable, notice.name)
                    TodayNotice.ScheduleInvalid -> stringResource(Res.string.today_schedule_invalid)
                },
                style = typography.bodySmall,
            )
            Text(
                stringResource(Res.string.today_open_schedule),
                Modifier.padding(top = 4.dp).heightIn(min = dimensions.touchMin)
                    .clip(StoerspielTheme.shape)
                    .clickable(role = Role.Button, onClick = onOpenSchedule)
                    .padding(vertical = dimensions.space3),
                style = typography.button,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}

/** LeererZustand of the design system: the outline of the table that is missing, and one thing to do. */
@Composable
private fun NoPlans(onCreate: () -> Unit, onReceive: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Column(
        Modifier.fillMaxWidth().padding(top = dimensions.space5)
            .dashedBorder(StoerspielTheme.colors.mute)
            .padding(dimensions.tableInset)
            .dashedBorder(StoerspielTheme.colors.mute)
            .padding(horizontal = 18.dp, vertical = 22.dp),
    ) {
        Text(stringResource(Res.string.today_empty_title), style = typography.section)
        Text(
            stringResource(Res.string.today_empty_text),
            Modifier.padding(top = dimensions.space2),
            color = StoerspielTheme.colors.mute,
            style = typography.bodySmall,
        )
        Spacer(Modifier.height(dimensions.space5))
        PrimaryButton(stringResource(Res.string.today_create), onCreate, Modifier.fillMaxWidth())
        SheetTextButton(stringResource(Res.string.today_receive), onReceive)
    }
}
