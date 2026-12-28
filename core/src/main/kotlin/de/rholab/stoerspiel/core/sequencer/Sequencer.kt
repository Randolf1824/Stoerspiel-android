// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.sequencer

import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.PlanEntry

enum class Player { A, B }

/** One stretch of time of a training (SPEC 6.5). [entry] is the index in the plan. */
sealed interface Phase {
    val entry: Int
    val durationMs: Long

    data class Countdown(override val entry: Int, override val durationMs: Long) : Phase

    data class Run(override val entry: Int, override val durationMs: Long, val player: Player) : Phase

    /** The pause after [entry]. */
    data class Pause(override val entry: Int, override val durationMs: Long) : Phase
}

/**
 * The phases of a plan, one after the other. Every exercise of the plan must be there.
 *
 * @param countdown before every entry; `null` if it is turned off
 */
fun phases(entries: List<PlanEntry>, exercises: Map<String, Exercise>, countdown: Duration?): List<Phase> =
    entries.flatMapIndexed { index, entry ->
        val exercise = requireNotNull(exercises[entry.exercise]) { "missing exercise" }
        val run = (entry.duration ?: exercise.duration).millis
        buildList {
            if (countdown != null) add(Phase.Countdown(index, countdown.millis))
            add(Phase.Run(index, run, Player.A))
            if (entry.playerSwitch ?: exercise.playerSwitch) add(Phase.Run(index, run, Player.B))
            val pause = entry.pauseAfter
            if (pause != null && index < entries.lastIndex) add(Phase.Pause(index, pause.millis))
        }
    }

private val Duration.millis get() = seconds * 1000L

/** What can be heard (SPEC 6.5, Töne), and [PhaseStarted] for every change of phase. */
enum class TrainingEvent {
    PhaseStarted,
    CountdownBeep,

    /** Player A begins an exercise. */
    RunStarted,
    Warning,
    PlayerSwitched,
    ExerciseEnded,
    PlanFinished,
}

/**
 * @property index of the current phase; the number of phases once [finished]
 * @property activeMs played time per entry of the plan
 * @property skipped entries of which a part was skipped
 */
data class SequencerState(
    val index: Int,
    val elapsedMs: Long,
    val remainingMs: Long,
    val paused: Boolean,
    val finished: Boolean,
    val activeMs: List<Long>,
    val skipped: Set<Int>,
)

/**
 * Entries of which every [Phase.Run] ran to its end without skipping (SPEC 6.7). A saved [state] is enough, but
 * [phases] must be those it was made with: its index counts the countdowns as well.
 */
fun completedEntries(phases: List<Phase>, state: SequencerState): Set<Int> =
    phases.withIndex().filter { it.value is Phase.Run }.groupBy { it.value.entry }
        .filter { (entry, runs) -> entry !in state.skipped && runs.all { it.index < state.index } }.keys

// "Vorwarnung": none in a phase of 10 s or less (SPEC 6.5), none in a countdown or pause.
private const val WARNING_MS = 10_000L
private const val BEEPS = 3

/**
 * Walks through the phases of a training. It has no clock of its own: every call gets the time of a monotonic clock.
 *
 * @param restore a state saved earlier; the training then waits, paused, where it was
 */
class Sequencer(
    val phases: List<Phase>,
    private val warning: Boolean,
    restore: SequencerState? = null,
) {
    private var index = restore?.index?.coerceIn(0, phases.size) ?: 0
    private var elapsed = restore?.elapsedMs?.coerceIn(0, phases.getOrNull(index)?.durationMs ?: 0) ?: 0L
    private var paused = restore != null
    private val active = LongArray(phases.maxOfOrNull { it.entry + 1 } ?: 0) { restore?.activeMs?.getOrNull(it) ?: 0 }
    private val skipped = restore?.skipped.orEmpty().toMutableSet()

    /** Time of the last call; time since then is not counted yet. */
    private var last = 0L

    val phase: Phase? get() = phases.getOrNull(index)

    val state: SequencerState
        get() = SequencerState(
            index,
            elapsed,
            remainingMs = phase?.let { it.durationMs - elapsed } ?: 0,
            paused = paused,
            finished = index >= phases.size,
            activeMs = active.toList(),
            skipped = skipped.toSet(),
        )

    /** Number of entries whose exercise was played to its end without skipping. */
    fun completedEntries(): Int = completedEntries(phases, state).size

    fun start(now: Long): List<TrainingEvent> {
        last = now
        return buildList { enter(this) }
    }

    fun tick(now: Long): List<TrainingEvent> {
        var passed = (now - last).coerceAtLeast(0)
        last = now
        if (paused) return emptyList()
        val events = mutableListOf<TrainingEvent>()
        while (true) {
            val current = phase ?: break
            val step = minOf(passed, current.durationMs - elapsed)
            sounds(current, elapsed, elapsed + step, events)
            elapsed += step
            passed -= step
            if (current is Phase.Run) active[current.entry] += step
            if (elapsed < current.durationMs) break
            index++
            elapsed = 0
            end(current, events)
            enter(events)
        }
        return events
    }

    fun pause(now: Long): List<TrainingEvent> {
        val events = tick(now)
        paused = true
        return events
    }

    fun resume(now: Long) {
        last = now
        paused = false
    }

    /** Ends the current phase at once. While paused nothing sounds and the next phase waits. */
    fun skip(now: Long): List<TrainingEvent> {
        val events = tick(now).toMutableList()
        val current = phase ?: return events
        if (current is Phase.Run) skipped += current.entry
        index++
        elapsed = 0
        val next = mutableListOf<TrainingEvent>()
        enter(next)
        events += if (paused) next.filter { it == TrainingEvent.PlanFinished } else next
        return events
    }

    fun restartPhase(now: Long): List<TrainingEvent> {
        val events = tick(now).toMutableList()
        if (phase == null) return events
        elapsed = 0
        if (!paused) enter(events)
        return events
    }

    /** The sounds within a phase, for the time from [from] up to and including [to]. */
    private fun sounds(phase: Phase, from: Long, to: Long, events: MutableList<TrainingEvent>) {
        fun crossed(at: Long) = at in (from + 1)..to
        when (phase) {
            is Phase.Countdown -> for (left in BEEPS downTo 1) {
                val at = phase.durationMs - left * 1000L
                if (at > 0 && crossed(at)) events += TrainingEvent.CountdownBeep
            }
            is Phase.Run -> if (warning && phase.durationMs > WARNING_MS && crossed(phase.durationMs - WARNING_MS)) {
                events += TrainingEvent.Warning
            }
            is Phase.Pause -> Unit
        }
    }

    /** The end of an exercise; a change of player is not one. */
    private fun end(done: Phase, events: MutableList<TrainingEvent>) {
        if (done !is Phase.Run || phase == null) return
        if (phase?.entry != done.entry || phase is Phase.Pause) events += TrainingEvent.ExerciseEnded
    }

    private fun enter(events: MutableList<TrainingEvent>) {
        val next = phase
        if (next == null) {
            events += TrainingEvent.PlanFinished
            return
        }
        events += TrainingEvent.PhaseStarted
        when {
            next is Phase.Run && next.player == Player.B -> events += TrainingEvent.PlayerSwitched
            next is Phase.Run -> events += TrainingEvent.RunStarted
            // A countdown of 3 s or less begins with its first beep.
            next is Phase.Countdown && next.durationMs <= BEEPS * 1000L -> events += TrainingEvent.CountdownBeep
        }
    }
}
