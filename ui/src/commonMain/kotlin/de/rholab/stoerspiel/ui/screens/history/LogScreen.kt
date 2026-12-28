// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import de.rholab.stoerspiel.ui.components.EmptyState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.dashedBorder
import de.rholab.stoerspiel.ui.components.shortLabel
import de.rholab.stoerspiel.ui.icons.MoreIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// From here on the time stands below the name, which would break within words beside it.
internal const val LARGE_TEXT = 1.4f

private val DAY_WIDTH = 40.dp

// Room for two digits also with large type, so that all names begin at the same place.
private val DAY_DIGITS = 25.sp

/** All saved trainings, newest first, in groups of a month (SPEC 6.7). */
@Composable
fun LogScreen(state: LogUiState, onAction: (LogAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        Row(
            // As high as the page heads that have a button at their end.
            Modifier.fillMaxWidth().heightIn(min = dimensions.touchMin).padding(horizontal = dimensions.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.nav_log),
                Modifier.weight(1f).semantics { heading() },
                style = StoerspielTheme.typography.title,
            )
            OutlineIconButton(MoreIcon, stringResource(Res.string.backup_title), { onAction(LogAction.BackUp) })
        }
        when (state.status) {
            LogStatus.LOADING -> Unit
            LogStatus.FAILED -> LogFailed(Modifier.padding(dimensions.space6)) { onAction(LogAction.Retry) }
            LogStatus.READY -> if (state.months.isEmpty()) NoTrainings(onAction) else Trainings(state, onAction)
        }
    }
}

@Composable
private fun Trainings(state: LogUiState, onAction: (LogAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val largeText = LocalDensity.current.fontScale >= LARGE_TEXT
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimensions.space6, end = dimensions.space6, bottom = dimensions.space6),
    ) {
        // Always the first item, even without a line: the list stays at its first item by the key, so a new training
        // comes into view below this one instead of being pushed out at the top.
        item(key = "summary", contentType = "summary") { state.summary?.let { Summary(it) } }
        for (month in state.months) {
            item(key = month.key, contentType = "month") {
                Text(
                    month.title.uppercase(),
                    Modifier.padding(top = dimensions.space5, bottom = dimensions.space1).semantics {
                        heading()
                        // Not the capitals, which some screen readers spell out.
                        contentDescription = month.title
                    },
                    color = StoerspielTheme.colors.mute,
                    style = StoerspielTheme.typography.label,
                )
            }
            itemsIndexed(month.rows, { _, row -> row.uuid }, { _, _ -> "training" }) { index, row ->
                Training(row, divider = index < month.rows.lastIndex, largeText) { onAction(LogAction.Open(row.uuid)) }
            }
        }
    }
}

@Composable
private fun Summary(line: MonthLine) {
    val time = if (line.hours > 0) {
        stringResource(Res.string.log_hours, line.hours, line.minutes)
    } else {
        stringResource(Res.string.log_minutes, line.minutes)
    }
    val trainings = pluralStringResource(Res.plurals.log_trainings, line.trainings, line.trainings)
    Text(
        stringResource(Res.string.log_summary, line.month, trainings, time),
        color = StoerspielTheme.colors.mute,
        style = StoerspielTheme.typography.bodySmall,
    )
}

@Composable
private fun Training(row: LogRow, divider: Boolean, largeText: Boolean, onClick: () -> Unit) {
    val typography = StoerspielTheme.typography
    val time = @Composable { Text(row.activeTime, style = typography.bodySmall) }
    val partner = partnerText(row.partner)
    val dayWidth = maxOf(DAY_WIDTH, with(LocalDensity.current) { DAY_DIGITS.toDp() })
    PlanRow(
        title = row.planName,
        meta = if (row.aborted) stringResource(Res.string.log_aborted) + " · " + partner else partner,
        onClick = onClick,
        divider = divider,
        metaIcon = WarningIcon.takeIf { row.aborted },
        leading = {
            Column(
                Modifier.widthIn(min = dayWidth).clearAndSetSemantics { contentDescription = row.date },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${row.day}", style = typography.counter)
                Text(
                    stringResource(row.weekday.shortLabel),
                    color = StoerspielTheme.colors.mute,
                    style = typography.meta,
                )
            }
        },
        trailing = time.takeUnless { largeText },
        details = time.takeIf { largeText },
    )
}

@Composable
private fun partnerText(partner: String?): String =
    if (partner == null) stringResource(Res.string.log_alone) else stringResource(Res.string.log_with, partner)

/** LeererZustand of the design system: the outline of the list that is missing. */
@Composable
private fun NoTrainings(onAction: (LogAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    EmptyState(
        stringResource(Res.string.log_empty_title),
        Modifier.padding(dimensions.space6),
        stringResource(Res.string.log_empty_text),
    ) {
        PrimaryButton(
            stringResource(Res.string.log_empty_action),
            { onAction(LogAction.ShowToday) },
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
        )
    }
}

/** Hinweiszeile of the design system: stays until the log can be read. */
@Composable
internal fun LogFailed(modifier: Modifier = Modifier, onRetry: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Row(
        modifier.fillMaxWidth().border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .padding(horizontal = 14.dp, vertical = dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(WarningIcon, contentDescription = null)
        Column {
            Text(stringResource(Res.string.log_failed), style = typography.bodySmall)
            Text(
                stringResource(Res.string.starter_retry),
                Modifier.padding(top = 4.dp).heightIn(min = dimensions.touchMin)
                    .clip(StoerspielTheme.shape)
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(vertical = dimensions.space3),
                style = typography.button,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}
