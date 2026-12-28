// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.sequencer.Player
import de.rholab.stoerspiel.ui.screens.run.RunPhase
import de.rholab.stoerspiel.ui.screens.run.RunSegment
import org.junit.Test
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RunStateTest {
    private var training: RunningTraining? = null
    private var now = 0L

    private val controller = TrainingController(
        TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 0, ZoneOffset.UTC),
        { now },
        {},
        {},
        { training = it },
        {},
        {},
    ).also { it.start() }

    private fun after(millis: Long): de.rholab.stoerspiel.ui.screens.run.RunUiState {
        now = millis
        controller.tick()
        return runUiState(training!!, notificationHint = false)
    }

    @Test
    fun theCountdownNamesWhoBegins() {
        val state = after(1500)

        assertEquals(RunPhase.COUNTDOWN, state.phase)
        assertEquals("00:04", state.remaining)
        assertEquals(Player.A, state.player)
        assertEquals("A", state.exercise!!.name)
        assertEquals(1 to 2, state.number to state.count)
    }

    @Test
    fun aRunningExerciseShowsItsTimeAndTheNextOne() {
        val state = after(10_000)

        assertEquals(RunPhase.RUN, state.phase)
        assertEquals("00:15" to "00:20", state.remaining to state.phaseTotal)
        assertEquals("A", state.next!!.name)
        assertEquals(listOf(RunSegment(20_000f, 0.25f), RunSegment(20_000f, 0f)), state.segments)
    }

    @Test
    fun aPauseShowsWhatComes() {
        val state = after(30_000)

        assertEquals(RunPhase.PAUSE, state.phase)
        assertEquals(1, state.number)
        assertNull(state.player)
        assertNull(state.next)
        assertEquals("A", state.exercise!!.name)
    }

    /** SPEC 4.5: the drawing follows the person, also after the roles changed. */
    @Test
    fun theDrawingIsMirroredForTheLeftHander() {
        val drawn = Diagram(markers = listOf(Marker(Point(10, -100), "1")))
        val bundle = SAMPLE_BUNDLE.copy(
            exercises = SAMPLE_BUNDLE.exercises.map { it.copy(diagram = drawn, playerSwitch = true) },
        )
        val controller = TrainingController(
            TrainingRequest(bundle, TrainingOptions(countdown = null), 0, ZoneOffset.UTC),
            { 0 },
            {},
            {},
            { training = it },
            {},
            {},
        ).also { it.start() }
        val hands = bundle.exercises.associate { it.id to Handedness(leftA = true) }
        fun shown() = runUiState(training!!, notificationHint = false, hands)
        fun x() = shown().exercise!!.diagram!!.markers.single().pos.x

        assertEquals(-10, x())
        assertEquals(Handedness(leftA = true), shown().leftHanded)

        controller.skip()

        // B plays now and stands where the drawing has A; the left-handed A stands opposite.
        assertEquals(Player.B, shown().player)
        assertEquals(10, x())
        assertEquals(Handedness(leftA = true), shown().leftHanded)
    }

    /** For the moment until the form covers it (SPEC 6.7). */
    @Test
    fun theEndIsTheEndOfTheLastPhase() {
        val state = after(90_000)

        assertEquals(RunPhase.RUN, state.phase)
        assertEquals("00:00", state.remaining)
        assertEquals(2 to 2, state.number to state.count)
        assertEquals(listOf(1f, 1f), state.segments.map { it.done })
    }
}
