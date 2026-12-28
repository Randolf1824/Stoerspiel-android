// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun line(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

/** To the next phase. */
val SkipIcon: ImageVector = line("Skip") {
    moveTo(6f, 5f)
    lineToRelative(9f, 7f)
    lineToRelative(-9f, 7f)
    close()
    moveTo(18f, 5f)
    verticalLineToRelative(14f)
}

/** Back to the beginning of the phase. */
val RestartIcon: ImageVector = line("Restart") {
    moveTo(18f, 5f)
    lineToRelative(-9f, 7f)
    lineToRelative(9f, 7f)
    close()
    moveTo(6f, 5f)
    verticalLineToRelative(14f)
}

/** The filled pause symbol of the design system. */
val PauseIcon: ImageVector = ImageVector.Builder("Pause", 16.dp, 16.dp, 16f, 16f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(3.5f, 2.5f)
        horizontalLineToRelative(3f)
        verticalLineToRelative(11f)
        horizontalLineToRelative(-3f)
        close()
        moveTo(9.5f, 2.5f)
        horizontalLineToRelative(3f)
        verticalLineToRelative(11f)
        horizontalLineToRelative(-3f)
        close()
    }
}.build()
