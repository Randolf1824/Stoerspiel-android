// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Point
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiagramGeometryTest {
    private val up = Arrow(Point(0, -100), Point(0, 100))

    @Test
    fun aStraightArrowRunsFromStartToEnd() {
        val path = up.path()

        assertEquals(Vec(0.0, -100.0), path.at(0.0))
        assertEquals(Vec(0.0, 0.0), path.at(0.5))
        assertEquals(Vec(0.0, 100.0), path.at(1.0))
    }

    /** SPEC 4.5: + bends to the left in the direction of flight; the apex is bend % of half the length away. */
    @Test
    fun aPositiveBendCurvesToTheLeft() {
        assertEquals(Vec(-50.0, 0.0), up.copy(bend = 50).path().at(0.5))
        assertEquals(Vec(100.0, 0.0), up.copy(bend = -100).path().at(0.5))
        // Flying the other way, left is the other side.
        assertEquals(Vec(50.0, 0.0), Arrow(Point(0, 100), Point(0, -100), bend = 50).path().at(0.5))
    }

    @Test
    fun theDirectionAtTheEndFollowsTheCurve() {
        val straight = up.path().direction(1.0)
        assertEquals(Vec(0.0, 1.0), straight)

        val bent = up.copy(bend = 50).path().direction(1.0)
        assertTrue(bent.x > 0 && bent.y > 0, "arrives from the left: $bent")
        assertEquals(1.0, hypot(bent.x, bent.y), 1e-9)
    }

    @Test
    fun anArrowOfNoLengthHasNoNaN() {
        val path = Arrow(Point(5, 5), Point(5, 5), bend = 40).path()

        assertEquals(Vec(5.0, 5.0), path.at(0.5))
        assertEquals(Vec(0.0, 0.0), path.direction(1.0))
        assertTrue(path.beside(4.0).all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun theSideSpinLineKeepsItsDistance() {
        val line = up.path().beside(5.0)

        assertTrue(line.all { it.x == -5.0 }, "left of the direction of flight: $line")
        assertEquals(-100.0, line.first().y)
        assertEquals(100.0, line.last().y)
    }

    @Test
    fun theDistanceToAnArrowIsMeasuredToItsCurve() {
        assertEquals(10.0, up.path().distanceTo(Vec(10.0, 20.0)), 1e-9)
        assertEquals(50.0, up.path().distanceTo(Vec(0.0, 150.0)), 1e-9)
        assertTrue(up.copy(bend = 50).path().distanceTo(Vec(-50.0, 0.0)) < 0.5)
    }

    @Test
    fun theViewShowsAtLeastTheTable() {
        assertEquals(Bounds(-100.0, -165.0, 100.0, 165.0), viewBounds(Diagram()))
    }

    @Test
    fun theViewGrowsToWhatLiesBeside() {
        val diagram = Diagram(
            // Players are not shown, so they need no room.
            playerA = Point(0, -400),
            arrows = listOf(Arrow(Point(-250, 0), Point(0, -400))),
            markers = listOf(Marker(Point(0, 300), "M")),
        )

        val bounds = viewBounds(diagram)

        // A margin around the outermost points; the other sides stay centred so the table stays in the middle.
        assertEquals(Bounds(-270.0, -420.0, 270.0, 420.0), bounds)
    }

    @Test
    fun aBentArrowStaysInView() {
        val wide = Arrow(Point(0, -300), Point(0, 300), bend = 100)

        assertEquals(320.0, viewBounds(Diagram(arrows = listOf(wide))).right)
    }
    /** SPEC 4.5: the number stands left of the head, as seen on the screen. */
    @Test
    fun theNumberStandsLeftOfTheHead() {
        fun spot(from: Point, to: Point) =
            Diagram(arrows = listOf(Arrow(from, to, n = 1))).numberSpots().single()?.rounded()

        assertEquals(Vec(-15.0, 94.0), spot(Point(0, -100), Point(0, 100)))
        assertEquals(Vec(-15.0, -94.0), spot(Point(0, 100), Point(0, -100)))
        // A level arrow has no left side: above it.
        assertEquals(Vec(94.0, 15.0), spot(Point(-100, 0), Point(100, 0)))
        assertEquals(listOf<Vec?>(null), Diagram(arrows = listOf(Arrow(Point(0, 0), Point(0, 100)))).numberSpots())
    }

    @Test
    fun numbersOfArrowsWithTheSameEndDoNotCoverEachOther() {
        val arrow = Arrow(Point(0, -100), Point(0, 100), n = 1)

        val (first, second) = Diagram(arrows = listOf(arrow, arrow.copy(n = 2))).numberSpots().map { checkNotNull(it).rounded() }

        assertEquals(Vec(-15.0, 94.0), first)
        assertTrue((first - second).length() >= 19.0, "$second")
    }
    // To whole centimetres, as far as these numbers matter.
    private fun Vec.rounded() = Vec(kotlin.math.round(x), kotlin.math.round(y))
}
