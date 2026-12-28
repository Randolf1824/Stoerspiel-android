// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

import androidx.compose.ui.text.font.FontWeight
import de.rholab.stoerspiel.ui.components.ResultMessage
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import de.rholab.stoerspiel.core.importing.ImportItem
import de.rholab.stoerspiel.core.importing.ImportType
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.BackButton
import de.rholab.stoerspiel.ui.components.FiguresTable
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.icons.ChevronRightIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.library.fileMessage
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// More of them would only be noise; the first ones tell what kind of thing it is.
private const val SHOWN_ISSUES = 5

/** The result of an import is said by a Snackbar, never by a dialog (design system, Popups). */
@Composable
fun ImportedMessage(modifier: Modifier = Modifier, visible: Boolean = true) =
    ResultMessage(stringResource(Res.string.import_done), modifier, visible)

/** Import-Vorschau and Import-Fehler of the design: nothing is written before "Take over" (SPEC 4.9). */
@Composable
fun ImportScreen(state: ImportUiState, onAction: (ImportAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val closeOnly = state.status == ImportStatus.REFUSED || state.status == ImportStatus.NOTHING_NEW
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = dimensions.space4),
    ) {
        BackButton(
            stringResource(if (closeOnly) Res.string.share_close else Res.string.scan_cancel),
            { onAction(ImportAction.Close) },
            Modifier.padding(start = dimensions.space3),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = dimensions.space6),
        ) {
            if (state.status == ImportStatus.REFUSED) Refused(state) else Preview(state, onAction)
            Spacer(Modifier.height(dimensions.space6))
        }
        if (state.status != ImportStatus.LOADING) {
            PrimaryButton(
                stringResource(if (closeOnly) Res.string.share_close else Res.string.import_confirm),
                { onAction(if (closeOnly) ImportAction.Close else ImportAction.Confirm) },
                Modifier.fillMaxWidth().padding(horizontal = dimensions.space6, vertical = dimensions.space3),
                enabled = !state.busy,
                haptic = if (closeOnly) null else HapticFeedbackType.Confirm,
            )
        }
    }
}

@Composable
private fun Refused(state: ImportUiState) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Text(
        stringResource(Res.string.import_refused_title),
        Modifier.padding(vertical = dimensions.space4).asHeading(),
        style = typography.title,
    )
    Text(
        when {
            state.origin == ImportOrigin.QR -> stringResource(Res.string.import_refused_code)
            state.fileName == null -> stringResource(Res.string.import_refused_unnamed)
            else -> stringResource(Res.string.import_refused_file, state.fileName)
        },
        Modifier.padding(bottom = dimensions.space5),
        style = typography.body,
    )
    Issues(state.issues)
}

/** Where and what, for every error: "Line 14, column 9 · entries[3].exercise". */
@Composable
internal fun Issues(issues: List<Issue>) {
    val dimensions = StoerspielTheme.dimensions
    for (issue in issues.take(SHOWN_ISSUES)) {
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        val position = issue.line?.let { stringResource(Res.string.import_position, it, issue.column ?: 1) }
        val where = listOfNotNull(position, issue.path.ifEmpty { null }).joinToString(" · ")
        Column(Modifier.padding(vertical = dimensions.space3)) {
            if (where.isNotEmpty()) {
                Text(where, color = StoerspielTheme.colors.mute, style = StoerspielTheme.typography.meta)
            }
            Text(fileMessage(issue.code, issue.args), style = StoerspielTheme.typography.bodySmall)
        }
    }
    val more = issues.size - SHOWN_ISSUES
    if (more > 0) {
        Text(
            stringResource(Res.string.import_more, more),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.meta,
        )
    }
}

@Composable
private fun Preview(state: ImportUiState, onAction: (ImportAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    val colors = StoerspielTheme.colors
    Text(
        when (state.origin) {
            ImportOrigin.QR ->
                pluralStringResource(Res.plurals.import_from_codes, state.parts, state.parts)
            ImportOrigin.FILE -> stringResource(Res.string.import_from_file)
            ImportOrigin.EXAMPLES -> stringResource(Res.string.import_from_app)
        },
        Modifier.padding(top = dimensions.space3),
        color = colors.mute,
        style = typography.meta,
    )
    Text(
        state.title ?: stringResource(Res.string.import_examples),
        Modifier.asHeading(),
        style = typography.title,
    )
    state.error?.let {
        Notice(
            stringResource(
                when (it) {
                    ImportError.CHANGED -> Res.string.import_changed
                    ImportError.FAILED -> Res.string.import_failed
                    ImportError.FAILED_PARTLY -> Res.string.import_failed_partly
                },
            ),
        )
    }
    if (state.status == ImportStatus.LOADING) return
    FiguresTable(
        "${state.exercises}",
        pluralStringResource(Res.plurals.exercise_word, state.exercises),
        listOf(
            "${state.added}" to stringResource(Res.string.import_new),
            "${state.conflicts.size}" to
                pluralStringResource(Res.plurals.conflict_word, state.conflicts.size),
        ),
        Modifier.fillMaxWidth().padding(top = dimensions.space9, bottom = dimensions.space5),
        // Numbers in normal weight (design-projekt.md, Schrift).
        numberWeight = FontWeight.Normal,
    )
    if (state.status == ImportStatus.NOTHING_NEW) {
        Text(stringResource(Res.string.import_nothing_new), style = typography.body)
    }
    var choosing by remember { mutableStateOf<ImportItem?>(null) }
    state.conflicts.forEachIndexed { index, item ->
        val kind = stringResource(
            if (item.key.type == ImportType.PLAN) Res.string.import_plan_differs
            else Res.string.import_exercise_differs,
        )
        val choice = stringResource(label(item.resolution ?: Resolution.KEEP_BOTH))
        PlanRow(
            title = item.name,
            meta = "$kind\n$choice",
            onClick = { choosing = item },
            divider = index < state.conflicts.lastIndex,
            trailing = { Icon(ChevronRightIcon, null, tint = colors.mute) },
        )
    }
    Warnings(state.warnings)
    choosing?.let { item ->
        ChoiceSheet(item, { choosing = null }) { onAction(ImportAction.Choose(item.key, it)) }
    }
}

/** Only unknown fields are dropped; an unused exercise, for example, is imported all the same. */
@Composable
internal fun Warnings(warnings: List<Issue>) {
    val dimensions = StoerspielTheme.dimensions
    val (dropped, noted) = warnings.partition { it.code == "schema.unknown_field" }
    for ((heading, issues) in listOf(Res.string.import_dropped to dropped, Res.string.import_notes to noted)) {
        if (issues.isEmpty()) continue
        Text(
            stringResource(heading),
            Modifier.padding(top = dimensions.space5, bottom = dimensions.space2),
            style = StoerspielTheme.typography.bodySmall,
        )
        Issues(issues)
    }
}

private fun label(resolution: Resolution): StringResource = when (resolution) {
    Resolution.KEEP_BOTH -> Res.string.import_keep_both
    Resolution.OVERWRITE -> Res.string.import_overwrite
    Resolution.SKIP -> Res.string.import_skip
}

private fun explanation(resolution: Resolution): StringResource = when (resolution) {
    Resolution.KEEP_BOTH -> Res.string.import_keep_both_text
    Resolution.OVERWRITE -> Res.string.import_overwrite_text
    Resolution.SKIP -> Res.string.import_skip_text
}

@Composable
private fun ChoiceSheet(item: ImportItem, onDismiss: () -> Unit, onChoose: (Resolution) -> Unit) {
    AppSheet(onDismiss = onDismiss) { closer ->
        SheetHeader(item.name)
        for (resolution in item.options) {
            HorizontalDivider(color = StoerspielTheme.colors.rule)
            Row(
                Modifier.fillMaxWidth().heightIn(min = StoerspielTheme.dimensions.space9 * 2)
                    .semantics { selected = resolution == item.resolution }
                    .clickable(null, RowPressIndication, role = Role.RadioButton) { closer.close { onChoose(resolution) } },
                horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(label(resolution)), style = StoerspielTheme.typography.body)
                    Text(
                        stringResource(explanation(resolution)),
                        color = StoerspielTheme.colors.mute,
                        style = StoerspielTheme.typography.bodySmall,
                    )
                }
                Box(Modifier.padding(end = StoerspielTheme.dimensions.space2)) {
                    if (resolution == item.resolution) Icon(CheckIcon, null)
                }
            }
        }
    }
}
