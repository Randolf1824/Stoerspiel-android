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

// Line icons on a 24 dp grid (the design system, Icons). The colour is replaced by the tint of `Icon`.
internal fun lineIcon(name: String, draw: PathBuilder.() -> Unit): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).path(
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 1.6f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = draw,
).build()

/** A table seen from above, cut by the net. */
val TodayIcon: ImageVector by lazy {
    lineIcon("Today") {
        moveTo(5f, 4f)
        lineTo(19f, 4f)
        lineTo(19f, 20f)
        lineTo(5f, 20f)
        close()
        moveTo(3.5f, 12f)
        lineTo(20.5f, 12f)
    }
}

/** Two sheets, one behind the other. */
val LibraryIcon: ImageVector by lazy {
    lineIcon("Library") {
        moveTo(6f, 3.5f)
        lineTo(16f, 3.5f)
        lineTo(16f, 17f)
        lineTo(6f, 17f)
        close()
        moveTo(8.5f, 20.5f)
        lineTo(19f, 20.5f)
        lineTo(19f, 7f)
    }
}

/** Lines of a list. */
val LogIcon: ImageVector by lazy { svgIcon("Log", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01") }

/** Two sliders. */
val SettingsIcon: ImageVector by lazy {
    lineIcon("Settings") {
        moveTo(4f, 8f)
        lineTo(20f, 8f)
        moveTo(4f, 16f)
        lineTo(20f, 16f)
        moveTo(14f, 5.5f)
        lineTo(14f, 10.5f)
        moveTo(9f, 13.5f)
        lineTo(9f, 18.5f)
    }
}
