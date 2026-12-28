// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.exercise

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.PageHeader
import de.rholab.stoerspiel.ui.components.felt
import androidx.compose.ui.draw.alpha
import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.editing.ExerciseField
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.AppTextField
import de.rholab.stoerspiel.ui.components.CheckBoxMark
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetCloser
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.components.ShownWhenRefused
import de.rholab.stoerspiel.ui.components.SlidingPage
import de.rholab.stoerspiel.ui.diagram.DiagramView
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.icons.ChevronIcon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.builder.DiagramBuilderScreen
import de.rholab.stoerspiel.ui.screens.library.icon
import de.rholab.stoerspiel.ui.screens.library.label
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.ui.theme.pressScale
import org.jetbrains.compose.resources.stringResource

internal const val DIALOG_FIELD_TAG = "dialog-field"

private val ROW_HEIGHT = 64.dp
internal const val STEP_SECONDS = 30

private enum class Picker { CATEGORY, PLAY_STYLES, RUBBERS, LANGUAGE, DESCRIPTION, DURATION, ID }

/**
 * The exercise editor (SPEC 6.2). The diagram builder (6.3) slides in over it.
 *
 * Made for players of every age (design-projekt.md): the page holds what is needed every time (name, category,
 * duration,
 * switch); everything else is a row with its current value that opens one choice in a window. Rows are at least 56 dp
 * tall, "Save" stays at the bottom, errors stand at their row with an icon and text and not in red. No top bar.
 */
@Composable
fun ExerciseEditorScreen(state: ExerciseEditorUiState, onAction: (ExerciseEditorAction) -> Unit) {
    SlidingPage(state.builder, below = { Editor(state, onAction) }) { builder ->
        DiagramBuilderScreen(builder, { onAction(ExerciseEditorAction.DiagramEdited(it)) }) {
            onAction(ExerciseEditorAction.CloseDiagram)
        }
    }
    DiscardDialog(state.discardAsked, onAction)
}

@Composable
private fun Editor(state: ExerciseEditorUiState, onAction: (ExerciseEditorAction) -> Unit) {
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
                    stringResource(if (state.isNew) Res.string.editor_title_new else Res.string.editor_title_edit)
                },
            ) { onAction(ExerciseEditorAction.Back) }
            when (state.status) {
                EditorStatus.LOADING -> Unit
                EditorStatus.MISSING -> Text(
                    stringResource(Res.string.editor_missing),
                    Modifier.padding(horizontal = dimensions.space6, vertical = dimensions.space5),
                    style = StoerspielTheme.typography.body,
                )
                EditorStatus.READY -> Form(state, onAction, Modifier.weight(1f))
            }
        }
        if (state.status == EditorStatus.READY) SaveBar(state.saving) { onAction(ExerciseEditorAction.Save) }
    }
}

@Composable
internal fun SaveBar(saving: Boolean, onSave: () -> Unit) =
    BottomBar(stringResource(Res.string.editor_save), enabled = !saving, onClick = onSave)

/** The main action of a page, always in reach at its lower edge (design-projekt.md, Formulare). */
@Composable
internal fun BottomBar(text: String, enabled: Boolean, onClick: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxWidth().background(StoerspielTheme.colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        PrimaryButton(
            text,
            onClick,
            Modifier.fillMaxWidth().padding(horizontal = dimensions.space6, vertical = dimensions.space3),
            enabled = enabled,
            haptic = HapticFeedbackType.Confirm,
        )
    }
}

@Composable
private fun Form(state: ExerciseEditorUiState, onAction: (ExerciseEditorAction) -> Unit, modifier: Modifier) {
    val dimensions = StoerspielTheme.dimensions
    val form = state.form
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    @Composable fun errorsOf(field: ExerciseField) = state.errors.filter { it.field == field }.map { it.message() }

    // The first error in the order of the page; what concerns the whole file stands at the end.
    val first = listOf(
        ExerciseField.NAME,
        ExerciseField.CATEGORY,
        ExerciseField.DURATION,
        ExerciseField.DESCRIPTION,
        ExerciseField.ID,
    ).firstOrNull { field -> state.errors.any { it.field == field } }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = dimensions.space6),
        verticalArrangement = Arrangement.spacedBy(dimensions.space2),
    ) {
        Spacer(Modifier.height(dimensions.space2))
        ShownWhenRefused(state.refused, first == ExerciseField.NAME) {
            NameField(form.name, errorsOf(ExerciseField.NAME)) { onAction(ExerciseEditorAction.NameChanged(it)) }
        }

        ShownWhenRefused(state.refused, first == ExerciseField.CATEGORY) {
            ValueRow(
                label = stringResource(Res.string.library_category),
                value = form.category?.let { stringResource(it.label) } ?: stringResource(Res.string.editor_category_none),
                errors = errorsOf(ExerciseField.CATEGORY),
            ) { picker = Picker.CATEGORY }
        }

        ShownWhenRefused(state.refused, first == ExerciseField.DURATION) {
            DurationRow(state, errorsOf(ExerciseField.DURATION), onAction) { picker = Picker.DURATION }
        }

        val drawing = form.diagram
        ValueRow(
            label = stringResource(Res.string.editor_diagram),
            value = if (drawing == null) {
                stringResource(Res.string.editor_none)
            } else {
                stringResource(Res.string.editor_diagram_arrows, drawing.arrows.size)
            },
        ) { onAction(ExerciseEditorAction.OpenDiagram) }
        if (drawing != null) {
            DiagramView(
                drawing,
                Modifier.fillMaxWidth().height(240.dp).clickable(role = Role.Button) {
                    onAction(ExerciseEditorAction.OpenDiagram)
                },
                animated = state.builder == null,
            )
        }

        // The code shows the saved exercise, so it is only offered when that is what the page shows.
        if (!state.isNew && !state.dirty) {
            ValueRow(
                label = stringResource(Res.string.share_exercise_label),
                value = stringResource(Res.string.share_exercise),
            ) { onAction(ExerciseEditorAction.Share) }
        }

        Text(
            stringResource(Res.string.editor_section_more),
            Modifier.padding(top = dimensions.space5),
            style = StoerspielTheme.typography.section,
        )
        ValueRow(
            label = stringResource(Res.string.library_play_style),
            value = form.playStyles.names(PlayStyle.entries) { stringResource(it.label) },
        ) { picker = Picker.PLAY_STYLES }
        ValueRow(
            label = stringResource(Res.string.library_rubber),
            value = form.rubbers.names(Rubber.entries) { stringResource(it.label) },
        ) { picker = Picker.RUBBERS }
        ValueRow(label = stringResource(Res.string.editor_language), value = form.language.text()) {
            picker = Picker.LANGUAGE
        }
        ShownWhenRefused(state.refused, first == ExerciseField.DESCRIPTION) {
            ValueRow(
                label = stringResource(Res.string.editor_description),
                value = form.description.lineSequence().firstOrNull { it.isNotBlank() }
                    ?: stringResource(Res.string.editor_none),
                errors = errorsOf(ExerciseField.DESCRIPTION),
            ) { picker = Picker.DESCRIPTION }
        }
        ShownWhenRefused(state.refused, first == ExerciseField.ID) {
            ValueRow(
                label = stringResource(Res.string.editor_id),
                value = form.id,
                errors = errorsOf(ExerciseField.ID),
                // The id of an existing exercise is not typed; it follows the name (SPEC 6.2).
                actionText = if (state.isNew) stringResource(Res.string.editor_id_change) else null,
                onClick = if (state.isNew) ({ picker = Picker.ID }) else null,
            )
        }

        if (state.droppedFields.isNotEmpty()) {
            Notice(stringResource(Res.string.editor_dropped, state.droppedFields.joinToString(", ")))
        }
        val file = errorsOf(ExerciseField.FILE)
        ShownWhenRefused(state.refused, first == null && (file.isNotEmpty() || state.saveFailed)) {
            for (message in file) Notice(message)
            if (state.saveFailed) Notice(stringResource(Res.string.editor_save_failed))
        }
        Spacer(Modifier.height(dimensions.space6))
    }

    when (picker) {
        Picker.CATEGORY -> ChoiceSheet(stringResource(Res.string.library_category), { picker = null }) { closer ->
            for (category in Category.entries) {
                val chosen = form.category == category
                ChoiceRow(stringResource(category.label), chosen, multiple = false, icon = category.icon) {
                    closer.close { onAction(ExerciseEditorAction.CategoryChosen(category)) }
                }
            }
        }
        Picker.PLAY_STYLES -> MultiChoiceSheet(
            stringResource(Res.string.library_play_style),
            PlayStyle.entries,
            form.playStyles,
            { stringResource(it.label) },
            icon = { it.icon },
            onDismiss = { picker = null },
        ) { chosen ->
            for (style in PlayStyle.entries) {
                if ((style in chosen) != (style in form.playStyles)) onAction(ExerciseEditorAction.TogglePlayStyle(style))
            }
        }
        Picker.RUBBERS -> MultiChoiceSheet(
            stringResource(Res.string.library_rubber),
            Rubber.entries,
            form.rubbers,
            { stringResource(it.label) },
            icon = { it.icon },
            onDismiss = { picker = null },
        ) { chosen ->
            for (rubber in Rubber.entries) {
                if ((rubber in chosen) != (rubber in form.rubbers)) onAction(ExerciseEditorAction.ToggleRubber(rubber))
            }
        }
        Picker.LANGUAGE -> ChoiceSheet(stringResource(Res.string.editor_language), { picker = null }) { closer ->
            for (language in listOf(null) + Language.entries) {
                ChoiceRow(language.text(), selected = form.language == language, multiple = false) {
                    closer.close { onAction(ExerciseEditorAction.LanguageChosen(language)) }
                }
            }
        }
        Picker.DESCRIPTION -> TextDialog(
            title = stringResource(Res.string.editor_description),
            initial = form.description,
            singleLine = false,
            onDismiss = { picker = null },
        ) {
            onAction(ExerciseEditorAction.DescriptionChanged(it))
            picker = null
        }
        Picker.DURATION -> TextDialog(
            title = stringResource(Res.string.editor_duration),
            hint = stringResource(Res.string.editor_duration_hint),
            initial = form.duration,
            singleLine = true,
            onDismiss = { picker = null },
        ) {
            onAction(ExerciseEditorAction.DurationChanged(it))
            picker = null
        }
        Picker.ID -> TextDialog(
            title = stringResource(Res.string.editor_id),
            initial = form.id,
            singleLine = true,
            onDismiss = { picker = null },
        ) {
            onAction(ExerciseEditorAction.IdChanged(it))
            picker = null
        }
        null -> Unit
    }
}

/** "All" if nothing is chosen: an exercise without a choice is suitable for all (SPEC 4.3). */
@Composable
private fun <T> Set<T>.names(all: List<T>, name: @Composable (T) -> String): String =
    if (isEmpty()) stringResource(Res.string.editor_all) else all.filter { it in this }.map { name(it) }.joinToString(", ")

@Composable
private fun Language?.text(): String = when (this) {
    null -> stringResource(Res.string.editor_language_none)
    Language.DE -> stringResource(Res.string.language_de)
    Language.EN -> stringResource(Res.string.language_en)
}

@Composable
internal fun NameField(value: String, errors: List<String>, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space1)) {
        AppTextField(
            label = stringResource(Res.string.editor_name),
            value = value,
            onValueChange = onChange,
            error = errors.isNotEmpty(),
        )
        for (error in errors) Notice(error)
    }
}

/** A line with its current value; a tap opens the choice. */
@Composable
internal fun ValueRow(
    label: String,
    value: String,
    errors: List<String> = emptyList(),
    actionText: String? = null,
    onClick: (() -> Unit)?,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT)
                .then(if (onClick == null) Modifier else Modifier.clickable(
                    interactionSource = null,
                    indication = RowPressIndication,
                    role = Role.Button,
                    onClick = onClick,
                )),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = StoerspielTheme.colors.mute, style = StoerspielTheme.typography.bodySmall)
                Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis, style = StoerspielTheme.typography.body)
            }
            if (actionText != null) Text(actionText, style = StoerspielTheme.typography.body)
            if (onClick != null) Icon(ChevronIcon, contentDescription = null, tint = StoerspielTheme.colors.mute)
        }
        for (error in errors) Notice(error)
        HorizontalDivider(color = StoerspielTheme.colors.rule)
    }
}

/** A line that does something when tapped (no value to show). */
@Composable
internal fun ActionRow(label: String, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT)
                .clickable(null, RowPressIndication, role = Role.Button, onClick = onClick),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), style = StoerspielTheme.typography.body)
            Icon(ChevronIcon, contentDescription = null, tint = StoerspielTheme.colors.mute)
        }
        HorizontalDivider(color = StoerspielTheme.colors.rule)
    }
}

@Composable
private fun DurationRow(
    state: ExerciseEditorUiState,
    errors: List<String>,
    onAction: (ExerciseEditorAction) -> Unit,
    onType: () -> Unit,
) {
    val dimensions = StoerspielTheme.dimensions
    val duration = state.form.parsedDuration()
    Column {
        Text(
            stringResource(Res.string.editor_duration),
            Modifier.padding(top = dimensions.space2),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimensions.space3)) {
            StepButton(
                "−",
                stringResource(Res.string.editor_less_time),
                enabled = duration == null || duration.seconds > STEP_SECONDS,
            ) {
                onAction(ExerciseEditorAction.StepDuration(-STEP_SECONDS))
            }
            Text(
                // What was typed, as long as it is not a time.
                duration?.let(::clockTime) ?: state.form.duration,
                Modifier.weight(1f).heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onType)
                    .padding(vertical = dimensions.space3),
                textAlign = TextAlign.Center,
                style = StoerspielTheme.typography.counter,
            )
            StepButton(
                "+",
                stringResource(Res.string.editor_more_time),
                enabled = duration == null || duration.seconds < DurationRange.TRAINING.max.seconds,
            ) {
                onAction(ExerciseEditorAction.StepDuration(STEP_SECONDS))
            }
        }
        for (error in errors) Notice(error)
        HorizontalDivider(Modifier.padding(top = dimensions.space2), color = StoerspielTheme.colors.rule)
    }
}

@Composable
internal fun StepButton(symbol: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(56.dp)
            .pressScale(source)
            // At its limit it stays where it is, faint.
            .alpha(if (enabled) 1f else StoerspielMotion.STATE_DISABLED)
            .clip(StoerspielTheme.shape)
            .border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = felt(HapticFeedbackType.SegmentTick, onClick),
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = StoerspielTheme.typography.section)
    }
}

/** A hint or an error: icon and ink text, never colour alone (the design system). */
@Composable
internal fun Notice(message: String) {
    Row(
        Modifier.padding(vertical = StoerspielTheme.dimensions.space1),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
    ) {
        Icon(WarningIcon, contentDescription = null)
        Text(message, style = StoerspielTheme.typography.bodySmall)
    }
}

/** One option of a choice: a 56 dp row with a hairline above, a tick when chosen; a box around it for several. */
@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    multiple: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val colors = StoerspielTheme.colors
    Column {
        HorizontalDivider(color = colors.rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(
                value = selected,
                interactionSource = null,
                indication = RowPressIndication,
                role = if (multiple) Role.Checkbox else Role.RadioButton,
                onValueChange = { onClick() },
            ),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, Modifier.size(24.dp))
            Text(label, Modifier.weight(1f), style = StoerspielTheme.typography.body)
            if (multiple) {
                CheckBoxMark(selected)
            } else if (selected) {
                Icon(CheckIcon, contentDescription = null, Modifier.size(22.dp))
            }
        }
    }
}

/** A single choice in a sheet: a tap chooses, and the sheet slides out (design-projekt.md, Formulare). */
@Composable
private fun ChoiceSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.(SheetCloser) -> Unit) {
    AppSheet(onDismiss) { closer ->
        SheetHeader(title)
        content(closer)
    }
}

/**
 * Several choices in a sheet. The choice is a draft that counts only with "Done"; a swipe, a tap beside the sheet or
 * Back leave everything as it was (EinstellSheet).
 */
@Composable
private fun <T> MultiChoiceSheet(
    title: String,
    options: List<T>,
    chosen: Set<T>,
    label: @Composable (T) -> String,
    icon: (T) -> ImageVector,
    onDismiss: () -> Unit,
    onDone: (Set<T>) -> Unit,
) {
    var draft by remember { mutableStateOf(chosen) }
    AppSheet(onDismiss) { closer ->
        SheetHeader(title, meta = stringResource(Res.string.editor_all_hint))
        for (option in options) {
            ChoiceRow(label(option), option in draft, multiple = true, icon = icon(option)) {
                draft = if (option in draft) draft - option else draft + option
            }
        }
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        PrimaryButton(
            stringResource(Res.string.editor_done),
            { closer.close { onDone(draft) } },
            Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space5),
        )
    }
}

/** A text to write in a sheet; it counts only with "Done". */
@Composable
internal fun TextDialog(
    title: String,
    initial: String,
    singleLine: Boolean,
    onDismiss: () -> Unit,
    hint: String? = null,
    onDone: (String) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    AppSheet(onDismiss) { closer ->
        AppTextField(
            label = title,
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.testTag(DIALOG_FIELD_TAG),
            placeholder = hint,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 4,
        )
        PrimaryButton(
            stringResource(Res.string.editor_done),
            { closer.close { onDone(draft) } },
            Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space6),
        )
        SheetTextButton(stringResource(Res.string.editor_cancel)) { closer.close {} }
    }
}

@Composable
private fun DiscardDialog(visible: Boolean, onAction: (ExerciseEditorAction) -> Unit) {
    AppDialog(
        visible = visible,
        title = stringResource(Res.string.discard_title),
        onDismissRequest = { onAction(ExerciseEditorAction.DismissDialog) },
        confirm = DialogAction(
            stringResource(Res.string.discard_confirm),
            { onAction(ExerciseEditorAction.ConfirmDiscard) },
        ),
        dismiss = DialogAction(
            stringResource(Res.string.discard_keep),
            { onAction(ExerciseEditorAction.DismissDialog) },
        ),
        content = { Text(stringResource(Res.string.discard_text)) },
    )
}
