// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * LeererZustand of the design system: the outline of the list that is missing, what is the case, a sentence about it
 * and, where the page has no button for it already, what to do.
 */
@Composable
internal fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        modifier.fillMaxWidth()
            .dashedBorder(StoerspielTheme.colors.mute)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(dimensions.space2),
    ) {
        Text(title, Modifier.asHeading(), style = StoerspielTheme.typography.section)
        if (text != null) {
            Text(text, color = StoerspielTheme.colors.mute, style = StoerspielTheme.typography.bodySmall)
        }
        actions()
    }
}
