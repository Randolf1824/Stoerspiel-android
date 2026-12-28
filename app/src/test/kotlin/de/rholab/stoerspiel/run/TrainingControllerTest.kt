// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import org.junit.Test
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal val SAMPLE_BUNDLE = Bundle(
    Plan("plan", "Plan", listOf(PlanEntry("a", pauseAfter = Duration(30)), PlanEntry("a"))),
    listOf(Exercise("a", "A", Category.WARMUP, Duration(20))),
)

class TrainingControllerTest {
    private var now = 0L
    private val played = mutableListOf<Tone>()
    private var awake: Long? = null
    private var published: RunningTraining? = null
    private val saved = mutableListOf<Snapshot>()
    private val results = mutableListOf<History>()

    private fun controller(
        request: TrainingRequest = TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 1000, ZoneOffset.UTC),
    ) = TrainingController(
        request,
        { now },
        played::add,
        { awake = it },
        { published = it },
        saved::add,
        results::add,
        wallClock = { 1000 + now },
    )

    private fun result() = results.single().entries.single()

    private fun played() = result().exercises.map { it.active.seconds to it.skipped }

    private fun TrainingController.runFor(millis: Long) {
        repeat((millis / 100).toInt()) {
            now += 100
            tick()
        }
    }

    @Test
    fun holdsTheWakeLockWhileTheTimeRuns() {
        val controller = controller()
        controller.start()
        // 5 + 20 + 30 + 5 + 20 s, and ten minutes on top (SPEC 6.5).
        assertEquals(80_000L + 600_000, awake)

        controller.pause()
        assertNull(awake)

        controller.resume()
        assertTrue(awake != null)

        controller.stop()
        assertNull(awake)
    }

    @Test
    fun playsTheSounds() {
        val controller = controller()
        controller.start()
        controller.runFor(5000)

        assertEquals(listOf(Tone.COUNTDOWN, Tone.COUNTDOWN, Tone.COUNTDOWN, Tone.START), played)
    }

    @Test
    fun savesTheStateAtEveryChangeAndEveryFewSeconds() {
        val controller = controller()
        controller.start()
        controller.runFor(16_000)

        // Start, end of the countdown, and every 5 s in the exercise.
        assertEquals(listOf(0, 1, 1, 1), saved.map { it.state.index })
        assertEquals(10_000, saved.last().state.elapsedMs)

        controller.pause()
        assertTrue(saved.last().state.paused)
    }

    /** SPEC 6.7 */
    @Test
    fun theEndOfThePlanGivesTheResult() {
        val offset = ZoneOffset.ofHours(9)
        val controller = controller(TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 1000, offset))
        controller.start()
        controller.runFor(81_000)

        assertNull(awake)
        assertTrue(published!!.state.finished)
        assertEquals(listOf(20 to false, 20 to false), played())
        assertEquals(false, result().aborted)
        assertEquals("1970-01-01T09:00:01+09:00", result().startedAt.format())
        assertEquals("1970-01-01T09:01:21+09:00", results.single().exportedAt.format())
        // What a file may hold: the result is read back like one.
        assertTrue(Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}").matches(result().uuid))
    }

    /** The clock went on since the last tick. */
    @Test
    fun endingCountsTheTimeUpToNow() {
        val controller = controller()
        controller.start()
        controller.runFor(12_000)
        val sounds = played.toList()
        now += 6_000

        controller.stop()

        assertNull(awake)
        assertEquals(listOf(13 to true, 0 to true), played())
        assertEquals(true, result().aborted)
        // The warning lies in those 6 s; nothing sounds any more.
        assertEquals(sounds, played)
    }

    @Test
    fun endingInAPauseCountsNothingMore() {
        val controller = controller()
        controller.start()
        controller.runFor(12_000)
        controller.pause()
        now += 60_000

        controller.stop()

        assertEquals(listOf(7 to true, 0 to true), played())
    }

    /** The plan was over before the user ended it. */
    @Test
    fun endingAfterTheLastSecondIsNoAbortion() {
        val controller = controller()
        controller.start()
        controller.runFor(79_000)
        now += 5_000

        controller.stop()

        assertEquals(false, result().aborted)
        assertEquals(listOf(20 to false, 20 to false), played())
        assertTrue(published!!.state.finished)
    }

    @Test
    fun thereIsOnlyOneResult() {
        val controller = controller()
        controller.start()
        controller.runFor(81_000)

        controller.stop()
        controller.tick()
        assertEquals(false, result().aborted)

        results.clear()
        val other = controller()
        other.start()
        other.stop()
        val states = saved.size
        now += 100_000
        other.stop()
        other.tick()
        other.skip()

        assertEquals(true, result().aborted)
        assertEquals(states, saved.size)
    }

    @Test
    fun aRestoredTrainingWaitsAndDoesNotSound() {
        val offset = ZoneOffset.ofHours(9)
        val first = controller(TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 1000, offset))
        first.start()
        first.runFor(12_000)
        val snapshot = saved.last()

        played.clear()
        awake = null
        val second = controller(snapshot.toRequest())
        second.start()
        second.runFor(5000)

        assertEquals(emptyList(), played)
        assertNull(awake)
        assertTrue(published!!.state.paused)
        assertEquals(snapshot.state.remainingMs, published!!.state.remainingMs)
        assertEquals(1000, saved.last().startedAt)
        // Also where the clock shows another time by now.
        assertEquals(offset, saved.last().offset)
    }
}
