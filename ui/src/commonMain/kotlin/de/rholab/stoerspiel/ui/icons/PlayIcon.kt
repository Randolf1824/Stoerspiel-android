// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** The filled start symbol of the design system. */
val PlayIcon: ImageVector = ImageVector.Builder(
    name = "Play",
    defaultWidth = 16.dp,
    defaultHeight = 16.dp,
    viewportWidth = 16f,
    viewportHeight = 16f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(4f, 2.5f)
        verticalLineToRelative(11f)
        lineToRelative(9f, -5.5f)
        close()
    }
}.build()
