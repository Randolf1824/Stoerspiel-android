// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * PlanZeile of the design system, for a plan in a list and for an exercise within a plan.
 *
 * @param leading a [MiniTable] or the number of the exercise
 * @param trailing what stands at the right, such as the duration
 * @param details further lines below [meta]
 * @param metaIcon a small symbol before [meta], which names it
 * @param divider false for the last row of a list
 */
@Composable
fun PlanRow(
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    divider: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    details: (@Composable () -> Unit)? = null,
    metaIcon: ImageVector? = null,
) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Column(modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(
        interactionSource = null,
        indication = RowPressIndication,
        onClick = onClick,
    ))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = dimensions.space2),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = typography.body)
                if (meta.isNotEmpty()) Row(
                    horizontalArrangement = Arrangement.spacedBy(dimensions.space1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (metaIcon != null) {
                        Icon(metaIcon, contentDescription = null, Modifier.size(16.dp), StoerspielTheme.colors.mute)
                    }
                    Text(meta, color = StoerspielTheme.colors.mute, style = typography.meta)
                }
                details?.invoke()
            }
            trailing?.invoke()
        }
        if (divider) {
            HorizontalDivider(color = StoerspielTheme.colors.rule)
        }
    }
}
