// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.diagram.Tool
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel

object DiagramSamples {
    val drawing = Diagram(
        arrows = listOf(
            Arrow(Point(-40, -150), Point(40, 90), 1, Hand.FH, Stroke.TOPSPIN, listOf(Spin.TOP, Spin.SIDE), 30),
            Arrow(Point(50, 150), Point(-40, -90), 2, Hand.BH, Stroke.PUSH, listOf(Spin.BACK)),
            Arrow(
                Point(-60, 150), Point(-30, -60), 3, Hand.FH, Stroke.BLOCK,
                both = true,
            ),
        ),
        strokes = listOf(StrokeLabel(Point(60, -140), Hand.BH, Stroke.COUNTER)),
    )

    /** Arrows that join, one played twice and one with two-digit numbers. */
    val repeated = DiagramEdit(
        Diagram(
            arrows = listOf(
                Arrow(Point(-40, -140), Point(40, 90), 9, spin = listOf(Spin.TOP), times = 2),
                Arrow(Point(40, 90), Point(-50, -120), 11, spin = listOf(Spin.BACK), times = 2),
                Arrow(Point(-70, -120), Point(-70, 100), 13, also = listOf(15, 17)),
                Arrow(Point(60, -100), Point(20, 120), 14, spin = listOf(Spin.TOP)),
            ),
        ),
    )

    val empty = DiagramEdit(Diagram())
    val drawn = DiagramEdit(drawing)
    val selecting = drawn.withTool(Tool.SELECT)
    val arrowSheet = selecting.select(DiagramItem.ArrowItem(0))
    val strokeSheet = selecting.select(DiagramItem.StrokeItem(0))
}
