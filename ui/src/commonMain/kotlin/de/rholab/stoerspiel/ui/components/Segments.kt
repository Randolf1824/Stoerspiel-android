// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** Segmente of the design system: one of two to four values; equally wide, 48 dp, the chosen one filled. */
@Composable
fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
    ) {
        labels.forEachIndexed { index, label ->
            val chosen = index == selected
            val fill by animateColorAsState(
                if (chosen) colors.buttonBg else colors.bg.copy(alpha = 0f),
                StoerspielMotion.select(),
            )
            val text by animateColorAsState(if (chosen) colors.buttonFg else colors.ink, StoerspielMotion.select())
            val border by animateColorAsState(if (chosen) colors.buttonBg else colors.rule, StoerspielMotion.select())
            Box(
                Modifier.weight(1f).heightIn(min = StoerspielTheme.dimensions.touchMin)
                    .clip(StoerspielTheme.shape)
                    .background(fill)
                    .border(1.dp, border, StoerspielTheme.shape)
                    .selectable(
                        chosen,
                        role = Role.RadioButton,
                        onClick = felt(HapticFeedbackType.SegmentTick) { onSelect(index) },
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val style = StoerspielTheme.typography.bodySmall
                // One line per word at most: a word that would be broken makes the label smaller instead.
                Text(
                    label,
                    color = text,
                    style = style,
                    textAlign = TextAlign.Center,
                    maxLines = label.count { it == ' ' } + 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
                )
            }
        }
    }
}
