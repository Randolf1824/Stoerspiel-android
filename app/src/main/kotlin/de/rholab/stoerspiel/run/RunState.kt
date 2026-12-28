// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.diagram.mirrored
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.sequencer.Phase
import de.rholab.stoerspiel.core.sequencer.Player
import de.rholab.stoerspiel.ui.screens.run.RunExercise
import de.rholab.stoerspiel.ui.screens.run.RunPhase
import de.rholab.stoerspiel.ui.screens.run.RunSegment
import de.rholab.stoerspiel.ui.screens.run.RunUiState

/** A started second counts, so that 00:00 is never seen while time is left. */
internal fun remainingTime(millis: Long) = clockTime(Duration(((millis + 999) / 1000).toInt()))

/** What the timer shows of [training]. Once it is over, the end of its last phase until the form is there. */
internal fun runUiState(
    training: RunningTraining,
    notificationHint: Boolean,
    leftHanded: Map<String, Handedness> = emptyMap(),
): RunUiState {
    val state = training.state
    val plan = training.bundle.plan
    val exercises = training.bundle.exercises.associateBy { it.id }
    fun exercise(index: Int, rolesChanged: Boolean = false): RunExercise? {
        val entry = plan.entries.getOrNull(index) ?: return null
        val exercise = exercises.getValue(entry.exercise)
        val switch = entry.playerSwitch ?: exercise.playerSwitch
        val seconds = (entry.duration ?: exercise.duration).seconds * if (switch) 2 else 1
        val hands = leftHanded[exercise.id] ?: Handedness()
        val shown = if (rolesChanged) hands.swapped() else hands
        return RunExercise(
            exercise.id,
            exercise.name,
            exercise.category,
            clockTime(Duration(seconds)),
            switch,
            exercise.diagram?.mirrored(shown),
            exercise.description,
        )
    }
    val phase = training.phases[state.index.coerceAtMost(training.phases.lastIndex)]
    val pause = phase is Phase.Pause
    // How far each exercise is: its played phases against all of them.
    val segments = plan.entries.indices.map { entry ->
        val runs = training.phases.withIndex().filter { it.value.entry == entry && it.value is Phase.Run }
        val whole = runs.sumOf { it.value.durationMs }
        val done = runs.sumOf { (index, run) ->
            when {
                index < state.index -> run.durationMs
                index == state.index -> state.elapsedMs
                else -> 0
            }
        }
        RunSegment(whole.toFloat(), if (whole == 0L) 0f else done.toFloat() / whole)
    }
    return RunUiState(
        when (phase) {
            is Phase.Countdown -> RunPhase.COUNTDOWN
            is Phase.Run -> RunPhase.RUN
            is Phase.Pause -> RunPhase.PAUSE
        },
        plan.name,
        number = phase.entry + 1,
        count = plan.entries.size,
        segments = segments,
        exercise = exercise(
            if (pause) phase.entry + 1 else phase.entry,
            rolesChanged = phase is Phase.Run && phase.player == Player.B,
        ),
        next = if (pause) null else exercise(phase.entry + 1),
        player = when (phase) {
            is Phase.Run -> phase.player
            is Phase.Countdown -> Player.A
            is Phase.Pause -> null
        },
        remaining = remainingTime(state.remainingMs),
        phaseTotal = clockTime(Duration((phase.durationMs / 1000).toInt())),
        paused = state.paused,
        notificationHint = notificationHint,
        leftHanded = plan.entries.getOrNull(if (pause) phase.entry + 1 else phase.entry)
            ?.let { leftHanded[it.exercise] } ?: Handedness(),
    )
}
