// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.diagram

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.Vec

/**
 * Where a centimetre of the table lies on the screen. [bounds] fit into [size]; player A is at the bottom.
 */
data class DiagramViewport(val size: Size, val bounds: Bounds) {
    /** Pixels per centimetre. */
    val scale: Float = minOf(size.width / bounds.width.toFloat(), size.height / bounds.height.toFloat())

    private val middle = Offset(size.width / 2, size.height / 2)

    fun toScreen(point: Vec) = Offset(middle.x + point.x.toFloat() * scale, middle.y - point.y.toFloat() * scale)

    fun toCm(point: Offset) =
        Vec(((point.x - middle.x) / scale).toDouble(), ((middle.y - point.y) / scale).toDouble())
}
