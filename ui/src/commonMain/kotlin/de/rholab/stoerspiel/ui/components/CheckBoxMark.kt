// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** The box at the end of a row with several choices. Only the picture: the whole row is the touch area. */
@Composable
fun CheckBoxMark(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    val border by animateColorAsState(if (checked) colors.ink else colors.rule, StoerspielMotion.select())
    val width by animateDpAsState(if (checked) 1.5.dp else 1.dp, StoerspielMotion.select())
    val tick by animateFloatAsState(if (checked) 1f else 0f, StoerspielMotion.select())
    Box(
        modifier.size(24.dp).border(width, border, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(CheckIcon, contentDescription = null, Modifier.size(18.dp).graphicsLayer { alpha = tick })
    }
}
