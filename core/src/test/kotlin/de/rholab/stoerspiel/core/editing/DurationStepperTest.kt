// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.model.Duration
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** The + and − buttons of the duration counter (SPEC 6.2): steps of 30 s within 0:30–60:00. */
class DurationStepperTest {
    private fun step(from: Int?, seconds: Int) = DurationStepper.step(from?.let { Duration(it) }, seconds).seconds

    @Test
    fun stepsInHalfMinutes() {
        assertEquals(330, step(300, 30))
        assertEquals(270, step(300, -30))
    }

    @Test
    fun stopsAtThirtySecondsAndAtSixtyMinutes() {
        assertEquals(30, step(30, -30))
        assertEquals(30, step(45, -30))
        assertEquals(3600, step(3590, 30))
        assertEquals(3600, step(3600, 30))
    }

    @Test
    fun aValueBelowTheRangeJumpsUpToThirtySecondsAndStaysWhenGoingDown() {
        // Files may hold 5 s to 30 s (SPEC 4.2); the value is kept until the user changes it upwards.
        assertEquals(30, step(10, 30))
        assertEquals(10, step(10, -30))
        assertEquals(5, step(5, -30))
    }

    @Test
    fun startsAtFiveMinutesWhenThereIsNoValue() {
        assertEquals(330, step(null, 30))
        assertEquals(270, step(null, -30))
    }
}
