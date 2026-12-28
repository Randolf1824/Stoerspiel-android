// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** Length of the movement of the indicator; as long as the lists below slide (design-projekt.md). */
const val TAB_SLIDE_MILLIS = 250

/**
 * Reiter of the design system: equally wide tabs, the chosen one in `ink` and 600 with a 2 dp line below, a hairline
 * across the whole width. The line slides with the lists.
 */
@Composable
fun Tabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val tabWidth = maxWidth / labels.size
        val position by animateDpAsState(
            targetValue = tabWidth * selected,
            animationSpec = tween(TAB_SLIDE_MILLIS, easing = LinearOutSlowInEasing),
        )
        Row {
            labels.forEachIndexed { index, label ->
                val chosen = index == selected
                val color by animateColorAsState(if (chosen) colors.ink else colors.mute, StoerspielMotion.select())
                val source = remember { MutableInteractionSource() }
                // The whole cell is the touch target; the press layer is a rounded area inside it.
                Box(
                    Modifier.weight(1f).heightIn(min = StoerspielTheme.dimensions.touchMin)
                        .selectable(chosen, source, indication = null, role = Role.Tab, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.matchParentSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .clip(StoerspielTheme.shape)
                            .indication(source, LocalIndication.current),
                    )
                    Text(
                        label,
                        style = StoerspielTheme.typography.body,
                        fontWeight = FontWeight(if (chosen) 600 else 400),
                        color = color,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.align(Alignment.BottomStart), color = colors.rule)
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = position).width(tabWidth).height(2.dp)
                .background(colors.ink),
        )
    }
}
