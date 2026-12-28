// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.core.audio.tone
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.sequencer.Sequencer
import de.rholab.stoerspiel.core.sequencer.TrainingEvent
import de.rholab.stoerspiel.core.sequencer.phases

private const val SAVE_EVERY_MS = 5000L
private const val WAKE_RESERVE_MS = 10 * 60_000L

/**
 * What the service does with a training, without anything of Android in it. Not thread safe: one thread calls it.
 *
 * @param clock monotonic, in milliseconds
 * @param awake holds the wake lock for this long at most; `null` releases it
 * @param save the state for after a death of the process
 * @param finish the result, once: at the end of the plan or when the user ends the training (SPEC 6.7). Nothing is
 *   saved after it.
 * @param wallClock for the time of the end
 */
class TrainingController(
    private val request: TrainingRequest,
    private val clock: () -> Long,
    private val play: (Tone) -> Unit,
    private val awake: (Long?) -> Unit,
    private val publish: (RunningTraining) -> Unit,
    private val save: (Snapshot) -> Unit,
    private val finish: (History) -> Unit,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val uuid: () -> String = ::newUuid,
) {
    private val exercises = request.bundle.exercises.associateBy { it.id }
    private val sequencer = Sequencer(
        phases(request.bundle.plan.entries, exercises, request.options.countdown),
        request.options.warning,
        request.restore,
    )
    private val total = sequencer.phases.sumOf { it.durationMs }
    private var savedAt = 0L
    private var held = false
    private var over = false

    fun start() = act { if (request.restore == null) sequencer.start(clock()) else emptyList() }

    fun pause() = act { sequencer.pause(clock()) }

    fun resume() = act {
        sequencer.resume(clock())
        emptyList()
    }

    fun skip() = act { sequencer.skip(clock()) }

    fun restartPhase() = act { sequencer.restartPhase(clock()) }

    fun tick() {
        if (over) return
        val events = sequencer.tick(clock())
        after(events, changed = events.any { it == TrainingEvent.PhaseStarted || it == TrainingEvent.PlanFinished })
    }

    /** The user ends the training. The time since the last tick still counts, but nothing sounds any more. */
    fun stop() {
        if (over) return
        val events = sequencer.tick(clock())
        if (sequencer.state.finished) return after(events, changed = true)
        awake(null)
        conclude(aborted = true)
    }

    private fun conclude(aborted: Boolean) {
        over = true
        finish(snapshot().finish(aborted, uuid(), wallClock()))
    }

    private fun snapshot() =
        Snapshot(request.bundle, request.options, request.startedAt, request.offset, sequencer.state)

    private fun act(command: () -> List<TrainingEvent>) {
        if (!over) after(command(), changed = true)
    }

    private fun after(events: List<TrainingEvent>, changed: Boolean) {
        events.mapNotNull { it.tone() }.forEach(play)
        val state = sequencer.state
        val running = !state.paused && !state.finished
        // Acquiring again would only move the timeout.
        if (running != held) {
            held = running
            awake(if (running) total + WAKE_RESERVE_MS else null)
        }
        if (state.finished) {
            conclude(aborted = false)
        } else if (changed || running && clock() - savedAt >= SAVE_EVERY_MS) {
            savedAt = clock()
            save(snapshot())
        }
        publish(RunningTraining(request.bundle, sequencer.phases, state))
    }
}
