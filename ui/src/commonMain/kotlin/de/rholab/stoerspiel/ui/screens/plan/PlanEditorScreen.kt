// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import de.rholab.stoerspiel.ui.components.PageHeader
import de.rholab.stoerspiel.ui.components.EmptyState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import de.rholab.stoerspiel.core.editing.PlanField
import de.rholab.stoerspiel.core.editing.PlanFormError
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.OutlineButton
import de.rholab.stoerspiel.ui.components.ShownWhenRefused
import de.rholab.stoerspiel.ui.components.SlidingPage
import de.rholab.stoerspiel.ui.icons.PlusIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.resources.editor_cancel
import de.rholab.stoerspiel.ui.resources.plan_add_exercise
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.NameField
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.exercise.SaveBar
import de.rholab.stoerspiel.ui.screens.exercise.TextDialog
import de.rholab.stoerspiel.ui.screens.exercise.ValueRow
import de.rholab.stoerspiel.ui.screens.exercise.errorMessage
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

private enum class Dialog { DESCRIPTION, ID }

/**
 * The plan editor (SPEC 6.4), built like the exercise editor (design-projekt.md, Formulare): the name on the
 * page, the entries as a list with their times and the total, "Save" always in reach, no top bar.
 */
@Composable
fun PlanEditorScreen(state: PlanEditorUiState, onAction: (PlanEditorAction) -> Unit) {
    SlidingPage(state.picker, below = { Editor(state, onAction) }) { ExercisePicker(it, onAction) }
    state.entrySheet?.let { EntrySheet(it, onAction) }
    DiscardDialog(state.discardAsked, onAction)
}

@Composable
private fun Editor(state: PlanEditorUiState, onAction: (PlanEditorAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        Column(Modifier.weight(1f)) {
            PageHeader(
                if (state.status != EditorStatus.READY) {
                    ""
                } else {
                    stringResource(
                        if (state.isNew) Res.string.plan_editor_title_new else Res.string.plan_editor_title_edit,
                    )
                },
            ) { onAction(PlanEditorAction.Back) }
            when (state.status) {
                EditorStatus.LOADING -> Unit
                EditorStatus.MISSING -> Text(
                    stringResource(Res.string.plan_editor_missing),
                    Modifier.padding(horizontal = dimensions.space6, vertical = dimensions.space5),
                    style = StoerspielTheme.typography.body,
                )
                EditorStatus.READY -> Form(state, onAction, Modifier.weight(1f))
            }
        }
        if (state.status == EditorStatus.READY) SaveBar(state.saving) { onAction(PlanEditorAction.Save) }
    }
}

@Composable
private fun Form(state: PlanEditorUiState, onAction: (PlanEditorAction) -> Unit, modifier: Modifier) {
    val dimensions = StoerspielTheme.dimensions
    val form = state.form
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf(Rect.Zero) }
    var dragging by remember { mutableStateOf(false) }
    @Composable fun errorsOf(field: PlanField) = state.errors.filter { it.field == field }.map { it.message() }

    // The first error in the order of the page; what concerns the whole file stands at the end.
    val first = listOf(PlanField.NAME, PlanField.ENTRIES, PlanField.DESCRIPTION, PlanField.ID)
        .firstOrNull { field -> state.errors.any { it.field == field } }

    Column(
        modifier.fillMaxWidth()
            .onGloballyPositioned { viewport = it.boundsInWindow() }
            .verticalScroll(scroll, enabled = !dragging)
            .padding(horizontal = dimensions.space6),
        verticalArrangement = Arrangement.spacedBy(dimensions.space2),
    ) {
        Spacer(Modifier.height(dimensions.space2))
        ShownWhenRefused(state.refused, first == PlanField.NAME) {
            NameField(form.name, errorsOf(PlanField.NAME)) { onAction(PlanEditorAction.NameChanged(it)) }
        }

        // With large type the two do not fit on one line; the total then goes below.
        FlowRow(
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.Bottom,
        ) {
            Text(
                stringResource(Res.string.library_entries, state.entries.size),
                color = StoerspielTheme.colors.mute,
                style = StoerspielTheme.typography.label,
            )
            Text(
                if (state.totalComplete) {
                    stringResource(Res.string.plan_total_pauses, state.total)
                } else {
                    stringResource(Res.string.plan_total_partial, state.total)
                },
                color = StoerspielTheme.colors.mute,
                style = StoerspielTheme.typography.meta,
            )
        }
        if (state.entries.isEmpty()) {
            EmptyState(stringResource(Res.string.plan_no_entries), Modifier.padding(vertical = dimensions.space3))
        }
        EntryList(state.entries, scroll, { viewport }, { dragging = it }, onAction)
        val entries = errorsOf(PlanField.ENTRIES)
        ShownWhenRefused(state.refused, first == PlanField.ENTRIES) { for (message in entries) Notice(message) }
        OutlineButton(
            stringResource(Res.string.plan_add_exercise),
            PlusIcon,
            { onAction(PlanEditorAction.OpenPicker) },
            Modifier.fillMaxWidth().padding(top = dimensions.space2),
        )
        if (state.entries.any { it.pauseIgnored }) Notice(stringResource(Res.string.plan_pause_ignored))

        Text(
            stringResource(Res.string.editor_section_more),
            Modifier.padding(top = dimensions.space5),
            style = StoerspielTheme.typography.section,
        )
        ShownWhenRefused(state.refused, first == PlanField.DESCRIPTION) {
            ValueRow(
                label = stringResource(Res.string.editor_description),
                value = form.description.lineSequence().firstOrNull { it.isNotBlank() }
                    ?: stringResource(Res.string.editor_none),
                errors = errorsOf(PlanField.DESCRIPTION),
            ) { dialog = Dialog.DESCRIPTION }
        }
        ShownWhenRefused(state.refused, first == PlanField.ID) {
            ValueRow(
                label = stringResource(Res.string.editor_id),
                value = form.id,
                errors = errorsOf(PlanField.ID),
                // The id of an existing plan is not typed; it follows the name (SPEC 6.2).
                actionText = if (state.isNew) stringResource(Res.string.editor_id_change) else null,
                onClick = if (state.isNew) ({ dialog = Dialog.ID }) else null,
            )
        }

        if (state.droppedFields.isNotEmpty()) {
            Notice(stringResource(Res.string.editor_dropped, state.droppedFields.joinToString(", ")))
        }
        val file = errorsOf(PlanField.FILE)
        ShownWhenRefused(state.refused, first == null && (file.isNotEmpty() || state.saveFailed)) {
            for (message in file) Notice(message)
            if (state.saveFailed) Notice(stringResource(Res.string.editor_save_failed))
        }
        Spacer(Modifier.height(dimensions.space6))
    }

    when (dialog) {
        Dialog.DESCRIPTION -> TextDialog(
            stringResource(Res.string.editor_description),
            form.description,
            singleLine = false,
            onDismiss = { dialog = null },
        ) {
            onAction(PlanEditorAction.DescriptionChanged(it))
            dialog = null
        }
        Dialog.ID -> TextDialog(
            stringResource(Res.string.editor_id),
            form.id,
            singleLine = true,
            onDismiss = { dialog = null },
        ) {
            onAction(PlanEditorAction.IdChanged(it))
            dialog = null
        }
        null -> Unit
    }
}

@Composable
private fun PlanFormError.message(): String = errorMessage(code, args)

@Composable
private fun DiscardDialog(visible: Boolean, onAction: (PlanEditorAction) -> Unit) {
    AppDialog(
        visible = visible,
        title = stringResource(Res.string.discard_title),
        onDismissRequest = { onAction(PlanEditorAction.DismissDialog) },
        confirm = DialogAction(
            stringResource(Res.string.discard_confirm),
            { onAction(PlanEditorAction.ConfirmDiscard) },
        ),
        dismiss = DialogAction(stringResource(Res.string.discard_keep), { onAction(PlanEditorAction.DismissDialog) }),
        content = { Text(stringResource(Res.string.plan_discard_text)) },
    )
}
