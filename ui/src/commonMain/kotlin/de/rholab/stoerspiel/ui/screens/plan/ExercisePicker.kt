// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import de.rholab.stoerspiel.ui.resources.empty_search_filters
import de.rholab.stoerspiel.ui.resources.empty_search
import de.rholab.stoerspiel.ui.resources.empty_filters
import de.rholab.stoerspiel.ui.resources.empty_exercises
import de.rholab.stoerspiel.ui.components.PageHeader
import de.rholab.stoerspiel.ui.components.EmptyState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.editing.PlanForm
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.CheckBoxMark
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SearchField
import de.rholab.stoerspiel.ui.icons.FilterIcon
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.library_filter
import de.rholab.stoerspiel.ui.resources.library_filter_hint
import de.rholab.stoerspiel.ui.resources.library_no_exercises
import de.rholab.stoerspiel.ui.resources.library_no_match
import de.rholab.stoerspiel.ui.resources.library_search_exercises
import de.rholab.stoerspiel.ui.resources.library_show_exercises
import de.rholab.stoerspiel.ui.resources.picker_add
import de.rholab.stoerspiel.ui.resources.picker_full
import de.rholab.stoerspiel.ui.resources.picker_title
import de.rholab.stoerspiel.ui.screens.exercise.BottomBar
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.screens.library.ActiveFilters
import de.rholab.stoerspiel.ui.screens.library.FilterGroups
import de.rholab.stoerspiel.ui.screens.library.icon
import de.rholab.stoerspiel.ui.screens.library.label
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Exercises of the library are chosen and added to the plan (SPEC 6.4). */
@Composable
internal fun ExercisePicker(picker: ExercisePickerState, onAction: (PlanEditorAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    // Kept here as in the library, so that typing does not wait for the state to come back.
    var query by remember { mutableStateOf(picker.query) }
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        PageHeader(stringResource(Res.string.picker_title)) { onAction(PlanEditorAction.ClosePicker) }
        Row(
            Modifier.padding(start = dimensions.space6, end = dimensions.space6, top = dimensions.space4),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchField(
                value = query,
                hint = stringResource(Res.string.library_search_exercises),
                onValueChange = {
                    query = it
                    onAction(PlanEditorAction.PickerSearch(it))
                },
                modifier = Modifier.weight(1f),
            )
            OutlineIconButton(
                FilterIcon,
                stringResource(Res.string.library_filter),
                { onAction(PlanEditorAction.PickerToggleFilters) },
            )
        }
        Rows(picker, onAction, Modifier.weight(1f))
        BottomBar(
            if (picker.chosen == 0) {
                stringResource(Res.string.picker_title)
            } else {
                pluralStringResource(Res.plurals.picker_add, picker.chosen, picker.chosen)
            },
            enabled = picker.chosen > 0,
        ) { onAction(PlanEditorAction.AddPicked) }
    }
    if (picker.filtersOpen) PickerFilters(picker, onAction)
}

@Composable
private fun Rows(picker: ExercisePickerState, onAction: (PlanEditorAction) -> Unit, modifier: Modifier) {
    val dimensions = StoerspielTheme.dimensions
    val filtered = picker.categories.isNotEmpty() || picker.playStyles.isNotEmpty() || picker.rubbers.isNotEmpty()
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = dimensions.space6)) {
        if (filtered) {
            item {
                ActiveFilters(
                    picker.categories,
                    picker.playStyles,
                    picker.rubbers,
                    onCategory = { onAction(PlanEditorAction.PickerToggleCategory(it)) },
                    onPlayStyle = { onAction(PlanEditorAction.PickerTogglePlayStyle(it)) },
                    onRubber = { onAction(PlanEditorAction.PickerToggleRubber(it)) },
                    onClear = { onAction(PlanEditorAction.PickerClearFilters) },
                )
            }
        }
        if (picker.full) item { Notice(stringResource(Res.string.picker_full, PlanForm.MAX_ENTRIES)) }
        items(picker.rows, key = { it.id }) { row -> Choice(row) { onAction(PlanEditorAction.PickExercise(row.id)) } }
        if (picker.rows.isEmpty()) {
            item {
                val narrowed = filtered || picker.query.isNotEmpty()
                EmptyState(
                    stringResource(if (narrowed) Res.string.library_no_match else Res.string.library_no_exercises),
                    Modifier.padding(vertical = dimensions.space5),
                    when {
                        picker.query.isNotEmpty() && filtered -> stringResource(Res.string.empty_search_filters, picker.query)
                        picker.query.isNotEmpty() -> stringResource(Res.string.empty_search, picker.query)
                        narrowed -> stringResource(Res.string.empty_filters)
                        else -> stringResource(Res.string.empty_exercises)
                    },
                )
            }
        }
    }
}

@Composable
private fun Choice(row: PickerRow, onToggle: () -> Unit) {
    val colors = StoerspielTheme.colors
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .toggleable(
                    value = row.chosen,
                    interactionSource = null,
                    indication = RowPressIndication,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                ),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckBoxMark(row.chosen)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.name, style = StoerspielTheme.typography.body)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(row.category.icon, contentDescription = null, Modifier.size(16.dp), tint = colors.mute)
                    Text(
                        stringResource(row.category.label),
                        style = StoerspielTheme.typography.meta,
                        color = colors.mute,
                    )
                }
            }
            Text(
                row.duration,
                style = StoerspielTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.mute,
            )
        }
        HorizontalDivider(color = colors.rule)
    }
}

/** The filters of the library in a sheet; they take effect at once. */
@Composable
private fun PickerFilters(picker: ExercisePickerState, onAction: (PlanEditorAction) -> Unit) {
    AppSheet(onDismiss = { onAction(PlanEditorAction.PickerToggleFilters) }) { closer ->
        Text(stringResource(Res.string.library_filter), style = StoerspielTheme.typography.section)
        FilterGroups(
            picker.categories,
            picker.playStyles,
            picker.rubbers,
            onCategory = { onAction(PlanEditorAction.PickerToggleCategory(it)) },
            onPlayStyle = { onAction(PlanEditorAction.PickerTogglePlayStyle(it)) },
            onRubber = { onAction(PlanEditorAction.PickerToggleRubber(it)) },
        )
        Text(
            stringResource(Res.string.library_filter_hint),
            Modifier.padding(top = StoerspielTheme.dimensions.space3),
            style = StoerspielTheme.typography.meta,
            color = StoerspielTheme.colors.mute,
        )
        PrimaryButton(
            pluralStringResource(Res.plurals.library_show_exercises, picker.rows.size, picker.rows.size),
            { closer.close {} },
            Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space6),
        )
    }
}
