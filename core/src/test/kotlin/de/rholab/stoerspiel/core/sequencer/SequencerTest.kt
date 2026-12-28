// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.sequencer

import de.rholab.stoerspiel.core.library.planTotal
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.PlanEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SequencerTest {
    private val exercises = mapOf(
        "a" to Exercise("a", "A", Category.WARMUP, Duration(30), playerSwitch = true),
        "b" to Exercise("b", "B", Category.TECHNIQUE, Duration(20)),
    )
    private val entries = listOf(PlanEntry("a", pauseAfter = Duration(60)), PlanEntry("b", pauseAfter = Duration(10)))

    private fun sequencer(countdown: Int? = 5, warning: Boolean = true) =
        Sequencer(phases(entries, exercises, countdown?.let(::Duration)), warning)

    /** Ticks every 100 ms up to [until] and returns the events with their time. */
    private fun Sequencer.run(from: Long, until: Long): List<Pair<Long, TrainingEvent>> =
        (from..until step 100).flatMap { now -> tick(now).map { now to it } }

    @Test
    fun thePhasesFollowSpec65() {
        assertEquals(
            listOf(
                Phase.Countdown(0, 5000),
                Phase.Run(0, 30_000, Player.A),
                Phase.Run(0, 30_000, Player.B),
                Phase.Pause(0, 60_000),
                Phase.Countdown(1, 5000),
                Phase.Run(1, 20_000, Player.A),
            ),
            phases(entries, exercises, Duration(5)),
        )
    }

    @Test
    fun thePhasesAddUpToTheTotalOfThePlan() {
        for (countdown in listOf(null, Duration(5))) {
            assertEquals(
                planTotal(entries, exercises, countdown).duration.seconds * 1000L,
                phases(entries, exercises, countdown).sumOf { it.durationMs },
            )
        }
    }

    @Test
    fun overridesOfTheEntryCount() {
        val result = phases(listOf(PlanEntry("a", Duration(10), playerSwitch = false)), exercises, null)

        assertEquals(listOf<Phase>(Phase.Run(0, 10_000, Player.A)), result)
    }

    @Test
    fun theSoundsOfAWholeEntry() {
        val sequencer = sequencer()
        val events = sequencer.start(0).map { 0L to it } + sequencer.run(0, 65_000)

        assertEquals(
            listOf(
                0L to TrainingEvent.PhaseStarted,
                2000L to TrainingEvent.CountdownBeep,
                3000L to TrainingEvent.CountdownBeep,
                4000L to TrainingEvent.CountdownBeep,
                5000L to TrainingEvent.RunStarted,
                25_000L to TrainingEvent.Warning,
                35_000L to TrainingEvent.PlayerSwitched,
                55_000L to TrainingEvent.Warning,
                65_000L to TrainingEvent.ExerciseEnded,
            ),
            events.filter { it.second != TrainingEvent.PhaseStarted || it.first == 0L },
        )
    }

    @Test
    fun theLastExerciseEndsWithThePlan() {
        val sequencer = sequencer(countdown = null, warning = false)
        // 30 + 30 + 60 + 20 s.
        val events = (sequencer.start(0) + sequencer.run(0, 141_000).map { it.second })
            .filter { it != TrainingEvent.PhaseStarted }

        assertEquals(
            listOf(
                TrainingEvent.RunStarted,
                TrainingEvent.PlayerSwitched,
                TrainingEvent.ExerciseEnded,
                TrainingEvent.RunStarted,
                TrainingEvent.PlanFinished,
            ),
            events,
        )
        assertTrue(sequencer.state.finished)
    }

    @Test
    fun noWarningInAPhaseOfTenSeconds() {
        val sequencer = Sequencer(phases(listOf(PlanEntry("b", Duration(10))), exercises, null), warning = true)
        sequencer.start(0)

        assertTrue(sequencer.run(0, 10_000).none { it.second == TrainingEvent.Warning })
    }

    @Test
    fun aLateTickDoesNotShiftTheFollowingPhases() {
        val sequencer = sequencer()
        sequencer.start(1000)
        sequencer.tick(1000 + 5000 + 30_000 + 2500)

        assertEquals(2, sequencer.state.index)
        assertEquals(27_500, sequencer.state.remainingMs)
        assertEquals(32_500, sequencer.state.activeMs[0])
    }

    @Test
    fun aPauseStopsTheTime() {
        val sequencer = sequencer()
        sequencer.start(0)
        sequencer.tick(8000)
        sequencer.pause(9000)
        sequencer.tick(100_000)
        assertEquals(26_000, sequencer.state.remainingMs)
        assertTrue(sequencer.state.paused)

        sequencer.resume(100_000)
        sequencer.tick(101_000)
        assertEquals(25_000, sequencer.state.remainingMs)
        assertEquals(5000, sequencer.state.activeMs[0])
    }

    @Test
    fun skippingLeadsToTheNextPhaseAndMarksTheExercise() {
        val sequencer = sequencer()
        sequencer.start(0)
        sequencer.skip(1000)
        assertEquals(1, sequencer.state.index)
        assertEquals(emptySet(), sequencer.state.skipped)

        sequencer.skip(3000)
        assertEquals(2, sequencer.state.index)
        assertEquals(30_000, sequencer.state.remainingMs)
        assertEquals(setOf(0), sequencer.state.skipped)
        assertEquals(2000, sequencer.state.activeMs[0])
    }

    @Test
    fun skippingWhilePausedStaysPaused() {
        val sequencer = sequencer()
        sequencer.start(0)
        sequencer.pause(1000)

        assertEquals(listOf<TrainingEvent>(), sequencer.skip(2000))
        assertEquals(1, sequencer.state.index)
        assertTrue(sequencer.state.paused)
    }

    @Test
    fun skippingTheLastPhaseEndsThePlan() {
        val sequencer = sequencer(countdown = null)
        sequencer.start(0)
        repeat(3) { sequencer.skip(0) }

        assertEquals(listOf<TrainingEvent>(TrainingEvent.PlanFinished), sequencer.skip(0))
        assertTrue(sequencer.state.finished)
    }

    @Test
    fun restartingGoesBackToTheBeginningOfThePhaseAndKeepsTheActiveTime() {
        val sequencer = sequencer()
        sequencer.start(0)
        sequencer.tick(9000)
        sequencer.restartPhase(9000)
        sequencer.tick(10_000)

        assertEquals(29_000, sequencer.state.remainingMs)
        assertEquals(5000, sequencer.state.activeMs[0])
    }

    @Test
    fun countsTheCompletedExercises() {
        val sequencer = sequencer(countdown = null)
        sequencer.start(0)
        sequencer.tick(60_000)

        assertEquals(1, sequencer.completedEntries())
    }

    /** Also without a sequencer, for a training that was interrupted (SPEC 6.5). */
    @Test
    fun tellsFromTheStateWhichEntriesAreComplete() {
        val phases = phases(entries, exercises, Duration(5))
        val sequencer = Sequencer(phases, warning = false)
        sequencer.start(0)
        sequencer.tick(64_999)
        assertEquals(emptySet(), completedEntries(phases, sequencer.state))

        sequencer.tick(65_000)
        assertEquals(setOf(0), completedEntries(phases, sequencer.state))

        sequencer.tick(135_000)
        assertEquals(setOf(0), completedEntries(phases, sequencer.state))

        sequencer.skip(136_000)
        assertTrue(sequencer.state.finished)
        assertEquals(setOf(0), completedEntries(phases, sequencer.state))
        assertEquals(1, sequencer.completedEntries())
    }

    @Test
    fun comesBackPausedWhereItWas() {
        val first = sequencer()
        first.start(0)
        first.tick(12_000)

        val second = Sequencer(phases(entries, exercises, Duration(5)), warning = true, restore = first.state)
        assertTrue(second.state.paused)
        assertEquals(1, second.state.index)
        assertEquals(23_000, second.state.remainingMs)

        second.resume(500_000)
        second.tick(501_000)
        assertEquals(22_000, second.state.remainingMs)
    }

    @Test
    fun aPlanThatIsOverHasNoNextPhase() {
        val sequencer = sequencer(countdown = null)
        sequencer.start(0)
        sequencer.tick(1_000_000)

        assertNull(sequencer.phase)
        assertEquals(emptyList(), sequencer.tick(1_000_100))
    }
}
