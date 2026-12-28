// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Point
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BallFlightTest {
    // 280 cm each: exactly 800 ms at the speed of the ball.
    private val there = Arrow(Point(-40, -140), Point(-40, 140))
    private val back = Arrow(Point(40, 140), Point(40, -140))
    private val flight = BallFlight.of(Diagram(arrows = listOf(there, back)))

    private fun at(millis: Long) = checkNotNull(flight.ballAt(millis)) { "no ball at $millis" }

    @Test
    fun theBallFliesAlongTheFirstArrow() {
        assertEquals(Vec(-40.0, -140.0), at(0))
        assertEquals(Vec(-40.0, 0.0), at(400))
    }

    @Test
    fun itGoesOnFromTheBounceToWhereItIsHitNext() {
        // 80 cm from the end of the first to the start of the second: the shortest leg, 250 ms.
        assertEquals(Vec(0.0, 140.0), at(800 + 125))
        assertEquals(Vec(40.0, 0.0), at(800 + 250 + 400))
    }

    @Test
    fun afterAShortPauseItStartsAgain() {
        val round = 800L + 250 + 800

        assertNull(flight.ballAt(round + 100))
        assertEquals(at(0), at(round + BALL_PAUSE_MILLIS))
    }

    @Test
    fun aRepeatedArrowIsFlownAsOftenAsItSays() {
        val twice = BallFlight.of(Diagram(arrows = listOf(there.copy(times = 2))))

        // There, 280 cm back to where it is hit, and there again.
        assertEquals(3 * 800L, twice.duration)
    }

    @Test
    fun theBallsAreFlownInTheOrderOfTheirNumbers() {
        val arrows = listOf(there.copy(n = 1, also = listOf(3)), back.copy(n = 2))

        // There, on to the other arrow and back, on again and there once more.
        assertEquals(800L + 250 + 800 + 250 + 800, BallFlight.of(Diagram(arrows = arrows)).duration)
    }

    @Test
    fun aBentArrowIsFollowedAlongItsCurve() {
        val bent = BallFlight.of(Diagram(arrows = listOf(there.copy(bend = 50))))

        assertTrue(checkNotNull(bent.ballAt(bent.duration / 2)).x < -100)
    }

    /** By number if every arrow has one, else in the order of the list. */
    @Test
    fun theNumbersGiveTheOrder() {
        val numbered = BallFlight.of(Diagram(arrows = listOf(there.copy(n = 2), back.copy(n = 1))))

        assertEquals(Vec(40.0, 140.0), numbered.ballAt(0))
    }

    @Test
    fun withoutArrowsThereIsNoBall() {
        assertNull(BallFlight.of(Diagram()).ballAt(500))
    }
    @Test
    fun withTwoHeadsTheBallComesBackAndGoesOnFromThere() {
        val next = Arrow(Point(-40, -60), Point(-40, 140))
        val both = BallFlight.of(Diagram(arrows = listOf(there.copy(both = true), next)))

        assertEquals(Vec(-40.0, 0.0), both.ballAt(800 + 400))
        // Back at the start after 1600 ms, then 80 cm on to where it is hit next.
        assertEquals(Vec(-40.0, -100.0), both.ballAt(1600 + 125))
    }
}
