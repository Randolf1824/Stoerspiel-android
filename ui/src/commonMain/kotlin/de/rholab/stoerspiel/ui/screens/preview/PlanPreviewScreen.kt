// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.preview

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.BackButton
import de.rholab.stoerspiel.ui.components.FiguresTable
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.icons.PencilIcon
import de.rholab.stoerspiel.ui.icons.PlayIcon
import de.rholab.stoerspiel.ui.icons.ShareIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val NUMBER_WIDTH = 22.dp

/**
 * PlanVorschau of the design system: a plan with all its exercises and pauses; a pencil beside the name leads to the
 * editor, the button at the lower edge starts it (SPEC 6.0).
 */
@Composable
fun PlanPreviewScreen(
    state: PlanPreviewUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit = {},
) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.space4),
    ) {
        BackButton(stringResource(Res.string.editor_back), onBack, Modifier.padding(start = dimensions.space3))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = dimensions.space6),
        ) {
            when (state.status) {
                EditorStatus.LOADING -> Unit
                EditorStatus.MISSING -> Text(
                    stringResource(Res.string.plan_editor_missing),
                    Modifier.padding(vertical = dimensions.space5),
                    style = StoerspielTheme.typography.body,
                )
                EditorStatus.READY -> Plan(state, onEdit, onShare)
            }
            Spacer(Modifier.height(dimensions.space6))
        }
        if (state.status == EditorStatus.READY) Actions(state, onStart)
    }
}

/** The fixed bar at the lower edge. A plan with a missing exercise cannot be started (SPEC 4.8). */
@Composable
private fun Actions(state: PlanPreviewUiState, onStart: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Column(
        // The page lies over the bottom navigation, so it keeps clear of the system bar itself.
        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = dimensions.space6, vertical = dimensions.space3),
    ) {
        state.countdownSeconds?.let {
            Text(
                stringResource(Res.string.preview_countdown, it),
                Modifier.padding(bottom = dimensions.space3),
                color = StoerspielTheme.colors.mute,
                style = StoerspielTheme.typography.meta,
            )
        }
        PrimaryButton(
            stringResource(Res.string.preview_start),
            onStart,
            Modifier.fillMaxWidth(),
            haptic = HapticFeedbackType.Confirm,
            enabled = state.totalComplete,
            icon = PlayIcon,
        )
    }
}

@Composable
private fun Plan(state: PlanPreviewUiState, onEdit: () -> Unit, onShare: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(top = dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(state.name, Modifier.weight(1f).asHeading(), style = typography.title)
        // A plan with a missing exercise cannot be sent (SPEC 4.7).
        if (state.totalComplete) OutlineIconButton(ShareIcon, stringResource(Res.string.share_plan), onShare)
        OutlineIconButton(PencilIcon, stringResource(Res.string.plan_editor_title_edit), onEdit)
    }
    state.description?.let {
        Text(it, Modifier.padding(top = dimensions.space3), color = colors.mute, style = typography.bodySmall)
    }
    FiguresTable(
        state.total,
        stringResource(Res.string.plan_total),
        listOf(
            "${state.rows.size}" to pluralStringResource(Res.plurals.exercise_word, state.rows.size),
            "${state.pauses}" to pluralStringResource(Res.plurals.break_word, state.pauses),
        ),
        // The net reaches over the plate, so there is room around it.
        Modifier.fillMaxWidth().padding(top = dimensions.space9, bottom = dimensions.space5),
        // Numbers in normal weight (design-projekt.md, Schrift).
        numberWeight = FontWeight.Normal,
    )
    if (!state.totalComplete) Notice(stringResource(Res.string.preview_incomplete))
    state.rows.forEachIndexed { index, row ->
        val players = stringResource(if (row.switch) Res.string.plan_entry_switch else Res.string.plan_entry_single)
        PlanRow(
            title = row.title,
            meta = if (row.duration == null) stringResource(Res.string.plan_entry_missing) else players,
            divider = index < state.rows.lastIndex,
            leading = {
                Text(
                    "${row.number}",
                    Modifier.widthIn(min = NUMBER_WIDTH),
                    color = colors.accent,
                    style = typography.index.copy(fontWeight = FontWeight.Normal),
                )
            },
            trailing = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.duration?.let { Text(it, style = typography.body) }
                    row.pause?.let {
                        Text(
                            stringResource(Res.string.plan_entry_pause, it),
                            color = colors.mute,
                            style = typography.meta,
                        )
                    }
                }
            },
        )
    }
}
