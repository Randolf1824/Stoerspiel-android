// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.sequencer.Sequencer
import de.rholab.stoerspiel.core.sequencer.SequencerState
import de.rholab.stoerspiel.core.sequencer.phases
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is counted (SPEC 6.7). */
class TrainingResultTest {
    private val exercises = listOf(
        Exercise("a", "Übung A", Category.WARMUP, Duration(30), playerSwitch = true),
        Exercise("b", "Übung B", Category.TECHNIQUE, Duration(20)),
    )
    private val plan = Plan(
        "p",
        "Mein Plan",
        listOf(PlanEntry("a", pauseAfter = Duration(60)), PlanEntry("b"), PlanEntry("a", playerSwitch = false)),
    )
    private val bundle = Bundle(plan, exercises)
    private val fiveSeconds = Duration(5)
    private val start = time("2026-10-21T18:05:00+02:00")

    private fun result(
        aborted: Boolean = true,
        countdown: Duration? = fiveSeconds,
        training: Sequencer.() -> Unit,
    ): HistoryEntry {
        val sequencer = Sequencer(phases(plan.entries, exercises.associateBy { it.id }, countdown), warning = false)
        sequencer.start(0)
        sequencer.training()
        return trainingResult(bundle, countdown, sequencer.state, start, uuid(1), aborted)
    }

    private fun HistoryEntry.active() = exercises.map { it.active.seconds }

    private fun HistoryEntry.skipped() = exercises.map { it.skipped }

    @Test
    fun `a whole training`() {
        val expected = HistoryEntry(
            uuid(1),
            start,
            "p",
            "Mein Plan",
            Duration(110),
            aborted = false,
            exercises = listOf(
                HistoryExercise("a", "Übung A", Duration(60), skipped = false),
                HistoryExercise("b", "Übung B", Duration(20), skipped = false),
                HistoryExercise("a", "Übung A", Duration(30), skipped = false),
            ),
        )

        assertEquals(expected, result(aborted = false) { tick(1_000_000) })
        assertEquals(expected, result(aborted = false, countdown = null) { tick(1_000_000) })
    }

    @Test
    fun `an exercise skipped as a whole or in part keeps its time`() {
        val entry = result(aborted = false) {
            skip(5_000 + 30_000 + 10_000) // Player B has played 10 of 30 s.
            skip(45_000) // the pause
            skip(45_000) // the countdown
            skip(45_000) // all of the second exercise
            tick(1_000_000)
        }

        assertEquals(listOf(40, 0, 30), entry.active())
        assertEquals(listOf(true, true, false), entry.skipped())
        assertEquals(Duration(70), entry.totalDuration)
        assertEquals(false, entry.aborted)
    }

    @Test
    fun `skipping only player A is not a complete exercise`() {
        val entry = result {
            skip(5_000)
            tick(36_000)
        }

        assertEquals(listOf(30, 0, 0), entry.active())
        assertEquals(listOf(true, true, true), entry.skipped())
    }

    @Test
    fun `skipping countdown and pause changes nothing`() {
        val entry = result {
            skip(0)
            tick(60_000)
            skip(61_000)
        }

        assertEquals(listOf(60, 0, 0), entry.active())
        assertEquals(listOf(false, true, true), entry.skipped())
    }

    @Test
    fun `aborted while an exercise runs`() {
        val duringA = result { tick(5_000 + 12_000) }
        assertEquals(listOf(12, 0, 0), duringA.active())
        assertEquals(listOf(true, true, true), duringA.skipped())
        assertEquals(true, duringA.aborted)

        val afterA = result { tick(5_000 + 30_000) }
        assertEquals(listOf(30, 0, 0), afterA.active())
        assertEquals(listOf(true, true, true), afterA.skipped())
    }

    @Test
    fun `aborted in the countdown`() {
        val first = result { tick(3_000) }
        assertEquals(listOf(0, 0, 0), first.active())
        assertEquals(listOf(true, true, true), first.skipped())
        assertEquals(Duration(0), first.totalDuration)

        val second = result { tick(5_000 + 60_000 + 60_000 + 2_000) }
        assertEquals(listOf(60, 0, 0), second.active())
        assertEquals(listOf(false, true, true), second.skipped())
    }

    @Test
    fun `aborted in the pause after an exercise`() {
        val entry = result { tick(5_000 + 60_000 + 10_000) }

        assertEquals(listOf(60, 0, 0), entry.active())
        assertEquals(listOf(false, true, true), entry.skipped())
    }

    @Test
    fun `stopped time does not count and a repeated phase counts again`() {
        val entry = result {
            pause(5_000 + 10_000)
            resume(500_000)
            restartPhase(501_000)
            tick(504_000)
        }

        assertEquals(listOf(14, 0, 0), entry.active())
    }

    @Test
    fun `every time is rounded down and the total is the sum of what is shown`() {
        val entry = result(countdown = null) {
            skip(1_900)
            skip(1_900) // player B
            skip(1_900) // the pause
            skip(3_800) // 1.9 s of the second exercise
            tick(5_700) // 1.9 s of the third
        }

        assertEquals(listOf(1, 1, 1), entry.active())
        assertEquals(Duration(3), entry.totalDuration)
    }

    /** "Beenden" for a training that was interrupted: there is only the saved state (SPEC 6.5). */
    private fun fromSaved(activeMs: List<Long>, index: Int, countdown: Duration? = fiveSeconds): HistoryEntry {
        val state = SequencerState(index, 0, 0, paused = true, finished = false, activeMs = activeMs, skipped = setOf())
        return trainingResult(bundle, countdown, state, start, uuid(1), aborted = true)
    }

    @Test
    fun `a saved state is enough`() {
        // The index counts the countdowns as well: without them it is a later exercise.
        for ((index, countdown) in listOf(5 to fiveSeconds, 3 to null)) {
            val entry = fromSaved(listOf(60_000, 4_000), index, countdown)

            assertEquals(listOf(60, 4, 0), entry.active())
            assertEquals(listOf(false, true, true), entry.skipped())
        }
    }

    @Test
    fun `times end at 24 hours`() {
        val day = 24 * 60 * 60
        val entry = fromSaved(listOf(day * 1000L + 5_000, 7_000, Long.MAX_VALUE), index = 0)

        assertEquals(listOf(day, 7, day), entry.active())
        assertEquals(Duration(day), entry.totalDuration)
    }

    @Test
    fun `a damaged saved state does no harm`() {
        val entry = fromSaved(listOf(-5_000), index = -3)

        assertEquals(listOf(0, 0, 0), entry.active())
        assertEquals(listOf(true, true, true), entry.skipped())
    }
}
