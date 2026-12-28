// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.library

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.PlanEntry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The total time of a plan (SPEC 6.4, 6.5): countdown + duration × players + pause for every entry. */
class PlanTotalTest {
    private fun ex(id: String, seconds: Int, switch: Boolean = false) =
        Exercise(id, id, Category.TECHNIQUE, Duration(seconds), playerSwitch = switch)

    private val exercises = listOf(ex("a", 300, switch = true), ex("b", 300), ex("c", 120)).associateBy { it.id }
    private val countdown = Duration(5)

    @Test
    fun threeExercisesWithSwitchPauseAndCountdown() {
        val entries = listOf(
            PlanEntry("a", pauseAfter = Duration(60)),
            PlanEntry("b", playerSwitch = true),
            PlanEntry("a"),
        )
        // 3 × 5 s + 3 × 10:00, the pause after the last entry does not count: 15 + 1800 + 60
        val total = planTotal(entries, exercises, countdown)
        assertEquals(Duration(31 * 60 + 15), total.duration)
        assertTrue(total.complete)
    }

    @Test
    fun withoutCountdown() {
        assertEquals(Duration(600), planTotal(listOf(PlanEntry("a")), exercises, null).duration)
    }

    @Test
    fun anOverrideOfTheDurationWinsAndASwitchOverrideCanTurnTheSwitchOff() {
        val entries = listOf(PlanEntry("a", duration = Duration(60), playerSwitch = false))
        assertEquals(Duration(60), planTotal(entries, exercises, null).duration)
    }

    @Test
    fun aPauseAfterTheLastEntryIsIgnored() {
        val entries = listOf(PlanEntry("b", pauseAfter = Duration(60)))
        assertEquals(Duration(300), planTotal(entries, exercises, null).duration)
    }

    @Test
    fun aMissingExerciseGivesTheSumOfTheRestAndIsMarkedIncomplete() {
        val entries = listOf(
            PlanEntry("b", pauseAfter = Duration(30)),
            PlanEntry("gone", pauseAfter = Duration(30)),
            PlanEntry("c"),
        )
        val total = planTotal(entries, exercises, countdown)
        // b: 5 + 300 + 30, gone: only its pause 30, c: 5 + 120
        assertEquals(Duration(490), total.duration)
        assertFalse(total.complete)
    }

    @Test
    fun anEmptyPlanTakesNoTime() {
        assertEquals(Duration(0), planTotal(emptyList(), exercises, countdown).duration)
    }
}
