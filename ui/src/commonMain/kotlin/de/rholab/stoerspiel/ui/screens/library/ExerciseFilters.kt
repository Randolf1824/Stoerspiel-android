// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.components.RemovableChip
import de.rholab.stoerspiel.ui.components.SelectChip
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.library_category
import de.rholab.stoerspiel.ui.resources.library_clear_all
import de.rholab.stoerspiel.ui.resources.library_play_style
import de.rholab.stoerspiel.ui.resources.library_remove_filter
import de.rholab.stoerspiel.ui.resources.library_rubber
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The chosen exercise filters above a list, each removable, and "Clear all". */
@Composable
internal fun ActiveFilters(
    categories: Set<Category>,
    playStyles: Set<PlayStyle>,
    rubbers: Set<Rubber>,
    onCategory: (Category) -> Unit,
    onPlayStyle: (PlayStyle) -> Unit,
    onRubber: (Rubber) -> Unit,
    onClear: () -> Unit,
) {
    val remove = stringResource(Res.string.library_remove_filter)
    FlowRow(
        Modifier.padding(top = StoerspielTheme.dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        for (category in Category.entries.filter { it in categories }) {
            RemovableChip(stringResource(category.label), remove) { onCategory(category) }
        }
        for (style in PlayStyle.entries.filter { it in playStyles }) {
            RemovableChip(stringResource(style.label), remove) { onPlayStyle(style) }
        }
        for (rubber in Rubber.entries.filter { it in rubbers }) {
            RemovableChip(stringResource(rubber.label), remove) { onRubber(rubber) }
        }
        Box(
            Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin).clip(StoerspielTheme.shape)
                .clickable(role = Role.Button, onClick = onClear)
                .padding(horizontal = StoerspielTheme.dimensions.space2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(Res.string.library_clear_all),
                style = StoerspielTheme.typography.bodySmall,
                color = StoerspielTheme.colors.mute,
                textDecoration = TextDecoration.Underline,
            )
        }
    }
}

/** Category, play style and rubber as chips, for the filter sheets (SPEC 6.1). */
@Composable
internal fun FilterGroups(
    categories: Set<Category>,
    playStyles: Set<PlayStyle>,
    rubbers: Set<Rubber>,
    onCategory: (Category) -> Unit,
    onPlayStyle: (PlayStyle) -> Unit,
    onRubber: (Rubber) -> Unit,
) {
    ChipGroup(
        Res.string.library_category, Category.entries, { it.label }, { it.icon }, { it in categories }, onCategory,
    )
    ChipGroup(
        Res.string.library_play_style, PlayStyle.entries, { it.label }, { it.icon }, { it in playStyles }, onPlayStyle,
    )
    ChipGroup(Res.string.library_rubber, Rubber.entries, { it.label }, { it.icon }, { it in rubbers }, onRubber)
}

@Composable
internal fun GroupTitle(title: StringResource) {
    Text(
        stringResource(title).uppercase(),
        Modifier.padding(top = StoerspielTheme.dimensions.space5, bottom = StoerspielTheme.dimensions.space2),
        style = StoerspielTheme.typography.label,
        color = StoerspielTheme.colors.mute,
    )
}

@Composable
private fun <T> ChipGroup(
    title: StringResource,
    values: List<T>,
    label: (T) -> StringResource,
    icon: (T) -> ImageVector,
    selected: (T) -> Boolean,
    onClick: (T) -> Unit,
) {
    GroupTitle(title)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
    ) {
        for (value in values) {
            SelectChip(stringResource(label(value)), selected(value), { onClick(value) }, icon = icon(value))
        }
    }
}
