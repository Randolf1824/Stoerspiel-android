// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.sequencer.Player
import de.rholab.stoerspiel.ui.screens.run.RunExercise
import de.rholab.stoerspiel.ui.screens.run.RunPhase
import de.rholab.stoerspiel.ui.screens.run.RunSegment
import de.rholab.stoerspiel.ui.screens.run.RunUiState

object RunSamples {
    private val falkenberg = RunExercise("falkenberg", "Falkenberg", Category.FOOTWORK, "10:00", switch = true, diagram = DiagramSamples.drawing)
    private val push = RunExercise("push", "Push – topspin", Category.TECHNIQUE, "08:00", switch = true)

    val running = RunUiState(
        RunPhase.RUN,
        "Forehand basics",
        number = 2,
        count = 3,
        segments = listOf(RunSegment(6f, 1f), RunSegment(10f, 0.13f), RunSegment(8f, 0f)),
        exercise = falkenberg,
        next = push,
        player = Player.A,
        remaining = "03:42",
        phaseTotal = "05:00",
    )

    val countdown = running.copy(phase = RunPhase.COUNTDOWN, remaining = "00:03", phaseTotal = "00:05")

    val pause = running.copy(
        phase = RunPhase.PAUSE,
        number = 1,
        player = null,
        next = push,
        remaining = "00:47",
        phaseTotal = "01:00",
    )
}
