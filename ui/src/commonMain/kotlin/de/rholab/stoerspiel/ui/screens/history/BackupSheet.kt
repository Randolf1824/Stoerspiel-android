// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.LoadingBar
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetCloser
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.icons.ChevronRightIcon
import de.rholab.stoerspiel.ui.icons.ExportIcon
import de.rholab.stoerspiel.ui.icons.ImportIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.share.Issues
import de.rholab.stoerspiel.ui.screens.share.Warnings
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// There may be an export for every day of many years. At first there are so few that the row below them is in view.
private const val FILES_AT_FIRST = 7
private const val FILES_MORE = 20

private const val UNREADABLE = "file.unreadable"

/**
 * Export and import of the training log in a sheet (SPEC 5.2, 6.7).
 *
 * @param state `null` if it is closed; the sheet then slides out with what it showed last
 */
@Composable
fun BackupSheet(state: BackupUiState?, onAction: (BackupAction) -> Unit) {
    val current by rememberUpdatedState(state)
    var last by remember { mutableStateOf(state) }
    if (state != null && state != last) last = state
    // The visit whose sheet is out of sight; its state may still be there for a moment.
    var gone by remember { mutableStateOf<Int?>(null) }
    val shown = last ?: return
    if (shown.visit != gone) {
        key(shown.visit) {
            AppSheet(
                onDismiss = {
                    gone = shown.visit
                    // Not if the app has closed it, or has opened it again since.
                    if (current?.visit == shown.visit) onAction(BackupAction.Close)
                },
            ) { closer ->
                LaunchedEffect(state == null) { if (state == null) closer.close {} }
                Step(shown, closer, onAction)
            }
        }
    }
    AppDialog(
        title = stringResource(Res.string.backup_replace_title),
        onDismissRequest = { onAction(BackupAction.Keep) },
        confirm = DialogAction(stringResource(Res.string.import_overwrite), { onAction(BackupAction.Replace) }),
        dismiss = DialogAction(stringResource(Res.string.editor_cancel), { onAction(BackupAction.Keep) }),
        visible = state?.replace == true,
    ) {
        Text(stringResource(Res.string.backup_replace_text, shown.exportName))
    }
}

@Composable
private fun Step(state: BackupUiState, closer: SheetCloser, onAction: (BackupAction) -> Unit) {
    when (val step = state.step) {
        BackupStep.Menu -> Menu(state, onAction)
        is BackupStep.Files -> Files(step.names, state, onAction)
        is BackupStep.Preview -> Preview(step, state, onAction)
        is BackupStep.Refused -> Refused(step, closer, onAction)
    }
}

@Composable
private fun Menu(state: BackupUiState, onAction: (BackupAction) -> Unit) {
    SheetHeader(stringResource(Res.string.backup_title))
    Explanation(stringResource(Res.string.backup_text))
    Problems(state)
    Work(state.work)
    val idle = state.work == null
    MenuRow(
        stringResource(Res.string.backup_export),
        if (state.log == LogAccess.EMPTY) {
            stringResource(Res.string.backup_export_empty)
        } else {
            stringResource(Res.string.backup_export_meta, "history/" + state.exportName)
        },
        ExportIcon,
        enabled = idle && state.log == LogAccess.READY,
    ) { onAction(BackupAction.Export) }
    MenuRow(
        stringResource(Res.string.backup_import),
        stringResource(Res.string.backup_import_meta),
        ImportIcon,
        enabled = idle,
        leadsOn = true,
        divider = false,
    ) { onAction(BackupAction.ChooseFile) }
}

@Composable
private fun MenuRow(
    title: String,
    meta: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leadsOn: Boolean = false,
    divider: Boolean = true,
    onClick: () -> Unit,
) = PlanRow(
    title = title,
    meta = meta,
    modifier = if (enabled) {
        Modifier
    } else {
        Modifier.alpha(StoerspielMotion.STATE_DISABLED).semantics(mergeDescendants = true) { disabled() }
    },
    onClick = onClick.takeIf { enabled },
    divider = divider,
    leading = icon?.let { { Icon(it, contentDescription = null) } },
    trailing = if (leadsOn) {
        { Icon(ChevronRightIcon, contentDescription = null, tint = StoerspielTheme.colors.mute) }
    } else {
        null
    },
)

@Composable
private fun Files(names: List<String>?, state: BackupUiState, onAction: (BackupAction) -> Unit) {
    var shown by remember { mutableStateOf(FILES_AT_FIRST) }
    SheetHeader(stringResource(Res.string.backup_import), meta = stringResource(Res.string.backup_files_meta))
    Work(state.work)
    when {
        names == null -> Notice(stringResource(Res.string.backup_files_failed))
        names.isEmpty() -> if (state.work == null) Explanation(stringResource(Res.string.backup_files_none))
    }
    val idle = state.work == null
    for (name in names.orEmpty().take(shown)) {
        FileRow(name, idle) { onAction(BackupAction.OpenFile(name)) }
    }
    if (names.orEmpty().size > shown) {
        FileRow(stringResource(Res.string.backup_files_older), idle, leadsOn = false) { shown += FILES_MORE }
    }
    MenuRow(
        stringResource(Res.string.backup_files_other),
        stringResource(Res.string.backup_files_other_meta),
        enabled = idle,
        leadsOn = true,
        divider = false,
    ) { onAction(BackupAction.PickFile) }
}

@Composable
private fun FileRow(text: String, enabled: Boolean, leadsOn: Boolean = true, onClick: () -> Unit) =
    MenuRow(text, "", enabled = enabled, leadsOn = leadsOn, onClick = onClick)

@Composable
private fun Preview(step: BackupStep.Preview, state: BackupUiState, onAction: (BackupAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    SheetHeader(stringResource(Res.string.backup_preview), meta = step.fileName)
    Problems(state)
    if (step.new != null && step.known != null) {
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        Column(
            Modifier.padding(vertical = dimensions.space4),
            verticalArrangement = Arrangement.spacedBy(dimensions.space2),
        ) {
            Text(pluralStringResource(Res.plurals.backup_new, step.new, step.new), style = typography.body)
            Text(
                stringResource(Res.string.backup_known, step.known),
                color = StoerspielTheme.colors.mute,
                style = typography.body,
            )
            if (step.new == 0) Text(stringResource(Res.string.import_nothing_new), style = typography.body)
        }
    }
    Warnings(step.warnings)
    Work(state.work)
    val new = step.new ?: 0
    PrimaryButton(
        if (new == 0) {
            stringResource(Res.string.import_confirm)
        } else {
            pluralStringResource(Res.plurals.backup_take_over, new, new)
        },
        { onAction(BackupAction.TakeOver) },
        Modifier.fillMaxWidth().padding(top = dimensions.space4),
        enabled = new > 0 && state.work == null,
        haptic = HapticFeedbackType.Confirm,
    )
    if (state.work == null) {
        SheetTextButton(stringResource(Res.string.editor_back)) { onAction(BackupAction.ChooseFile) }
    }
}

@Composable
private fun Refused(step: BackupStep.Refused, closer: SheetCloser, onAction: (BackupAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val unreadable = step.issues.singleOrNull()?.code == UNREADABLE
    SheetHeader(stringResource(Res.string.import_refused_title), meta = step.fileName.takeIf { unreadable })
    Text(
        when {
            unreadable -> stringResource(Res.string.backup_unreadable)
            step.fileName == null -> stringResource(Res.string.backup_refused_unnamed)
            else -> stringResource(Res.string.backup_refused_file, step.fileName)
        },
        Modifier.padding(bottom = dimensions.space4),
        style = StoerspielTheme.typography.body,
    )
    if (!unreadable) Issues(step.issues)
    PrimaryButton(
        stringResource(Res.string.share_close),
        { closer.close {} },
        Modifier.fillMaxWidth().padding(top = dimensions.space4),
    )
    SheetTextButton(stringResource(Res.string.editor_back)) { onAction(BackupAction.ChooseFile) }
}

@Composable
private fun Explanation(text: String) = Text(
    text,
    Modifier.padding(bottom = StoerspielTheme.dimensions.space4),
    color = StoerspielTheme.colors.mute,
    style = StoerspielTheme.typography.bodySmall,
)

/** What went wrong, and a log that cannot be read, which stands for itself. */
@Composable
private fun Problems(state: BackupUiState) {
    val message = when (state.error) {
        BackupError.TOO_LARGE -> Res.string.backup_too_large
        BackupError.REFUSED -> Res.string.backup_refused
        BackupError.LOG_UNREADABLE -> Res.string.log_failed
        BackupError.EXPORT_FAILED -> Res.string.backup_failed
        BackupError.EXPORT_FAILED_PARTLY -> Res.string.backup_failed_partly
        BackupError.IMPORT_FAILED -> Res.string.import_failed
        null -> Res.string.log_failed.takeIf { state.log == LogAccess.FAILED }
    }
    if (message != null) Notice(stringResource(message))
}

@Composable
private fun Work(work: BackupWork?) {
    val text = when (work) {
        BackupWork.LISTING -> Res.string.backup_listing
        BackupWork.READING -> Res.string.backup_reading
        BackupWork.EXPORTING -> Res.string.backup_exporting
        BackupWork.IMPORTING -> Res.string.backup_importing
        null -> return
    }
    LoadingBar(stringResource(text))
}

/** The text for a Snackbar. */
@Composable
fun BackupMessage.text(): String = when (this) {
    BackupMessage.Exported -> stringResource(Res.string.backup_exported)
    is BackupMessage.Imported -> pluralStringResource(Res.plurals.backup_imported, count, count)
}
