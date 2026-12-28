// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Point

/** Which of the two players is left-handed (SPEC 4.5). */
data class Handedness(val leftA: Boolean = false, val leftB: Boolean = false) {
    /** With the roles changed: B stands on side A of the drawing. */
    fun swapped() = Handedness(leftB, leftA)
}

/**
 * The drawing as it is shown with left-handed players (SPEC 4.5): the half of such a player is mirrored at the long
 * axis, and the bend of an arrow follows the player who plays it. Hand, stroke and texts stay.
 */
fun Diagram.mirrored(hands: Handedness): Diagram = mirrored(hands.leftA, hands.leftB)

fun Diagram.mirrored(leftA: Boolean, leftB: Boolean): Diagram {
    fun left(point: Point) = point.y < 0 && leftA || point.y > 0 && leftB
    fun Point.turned() = if (left(this)) Point(-x, y) else this
    return Diagram(
        playerA = playerA?.turned(),
        playerB = playerB?.turned(),
        arrows = arrows.map {
            it.copy(from = it.from.turned(), to = it.to.turned(), bend = if (left(it.from)) -it.bend else it.bend)
        },
        markers = markers.map { it.copy(pos = it.pos.turned()) },
        strokes = strokes.map { it.copy(pos = it.pos.turned()) },
    )
}
