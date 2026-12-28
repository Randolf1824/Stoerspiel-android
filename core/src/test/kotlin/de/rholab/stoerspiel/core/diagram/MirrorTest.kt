// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.StrokeLabel
import kotlin.test.Test
import kotlin.test.assertEquals

class MirrorTest {
    private val diagram = Diagram(
        playerA = Point(10, -200),
        playerB = Point(20, 200),
        arrows = listOf(
            Arrow(Point(-40, -150), Point(50, 90), bend = 20),
            Arrow(Point(30, 150), Point(-60, -90), bend = -10, hand = Hand.FH),
        ),
        markers = listOf(Marker(Point(60, 0), "1"), Marker(Point(60, 100), "2")),
        strokes = listOf(StrokeLabel(Point(40, -60), Hand.BH)),
    )

    @Test
    fun nothingChangesForTwoRightHanders() = assertEquals(diagram, diagram.mirrored(false, false))

    @Test
    fun theHalfOfALeftHandedAIsMirrored() = assertEquals(
        Diagram(
            playerA = Point(-10, -200),
            playerB = Point(20, 200),
            arrows = listOf(
                Arrow(Point(40, -150), Point(50, 90), bend = -20),
                Arrow(Point(30, 150), Point(60, -90), bend = -10, hand = Hand.FH),
            ),
            markers = listOf(Marker(Point(60, 0), "1"), Marker(Point(60, 100), "2")),
            strokes = listOf(StrokeLabel(Point(-40, -60), Hand.BH)),
        ),
        diagram.mirrored(leftA = true, leftB = false),
    )

    @Test
    fun theHalfOfALeftHandedBIsMirrored() = assertEquals(
        Diagram(
            playerA = Point(10, -200),
            playerB = Point(-20, 200),
            arrows = listOf(
                Arrow(Point(-40, -150), Point(-50, 90), bend = 20),
                Arrow(Point(-30, 150), Point(-60, -90), bend = 10, hand = Hand.FH),
            ),
            markers = listOf(Marker(Point(60, 0), "1"), Marker(Point(-60, 100), "2")),
            strokes = listOf(StrokeLabel(Point(40, -60), Hand.BH)),
        ),
        diagram.mirrored(leftA = false, leftB = true),
    )

    /** While B plays, B stands where the drawing has A. */
    @Test
    fun changedRolesSwapTheHands() {
        assertEquals(Handedness(leftA = false, leftB = true), Handedness(leftA = true).swapped())
    }
}
