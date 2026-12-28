// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * Schalter of the design system: a square-cornered track, no pill. Only the picture: the whole row around it is the
 * touch area (`Modifier.toggleable` on the row).
 */
@Composable
fun AppSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    val offset by animateDpAsState(
        targetValue = if (checked) THUMB_ON else THUMB_OFF,
        animationSpec = StoerspielMotion.select(),
    )
    val fill by animateColorAsState(
        if (checked) colors.buttonBg else colors.buttonBg.copy(alpha = 0f),
        StoerspielMotion.select(),
    )
    val border by animateColorAsState(if (checked) colors.buttonBg else colors.mute, StoerspielMotion.select())
    val thumb by animateColorAsState(if (checked) colors.buttonFg else colors.mute, StoerspielMotion.select())
    Box(
        modifier.size(TRACK_WIDTH, TRACK_HEIGHT)
            .background(fill, StoerspielTheme.shape)
            .border(1.5.dp, border, StoerspielTheme.shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = offset).size(THUMB)
                .background(thumb, RoundedCornerShape(THUMB_RADIUS)),
        )
    }
}

private val TRACK_WIDTH = 52.dp
private val TRACK_HEIGHT = 32.dp
private val THUMB = 24.dp
private val THUMB_RADIUS = 6.dp
private val THUMB_OFF = 4.dp
private val THUMB_ON = TRACK_WIDTH - THUMB - 4.dp
