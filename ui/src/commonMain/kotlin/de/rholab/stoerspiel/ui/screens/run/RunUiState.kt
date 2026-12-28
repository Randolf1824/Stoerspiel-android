// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.run

import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.sequencer.Player

enum class RunPhase { COUNTDOWN, RUN, PAUSE }

/** One exercise in the progress bar: as wide as it is long, filled as far as it is [done] (0 to 1). */
data class RunSegment(val weight: Float, val done: Float)

/** @property duration of all players together, as `mm:ss` */
data class RunExercise(
    val id: String,
    val name: String,
    val category: Category,
    val duration: String,
    val switch: Boolean = false,
    val diagram: Diagram? = null,
    val description: String? = null,
)

/**
 * @property number of the current exercise, from 1; in a pause the one before it
 * @property exercise the one being played or counted down to; in a pause the one that comes
 * @property next the one after [exercise]
 * @property player who plays or begins; `null` in a pause
 * @property leftHanded of the players themselves at [exercise]; its drawing already shows them
 * @property phaseTotal the length of the whole phase
 * @property notificationHint notifications are not allowed and the user was not told yet
 */
data class RunUiState(
    val phase: RunPhase,
    val planName: String,
    val number: Int = 1,
    val count: Int = 1,
    val segments: List<RunSegment> = emptyList(),
    val exercise: RunExercise? = null,
    val next: RunExercise? = null,
    val player: Player? = null,
    val remaining: String = "",
    val phaseTotal: String = "",
    val paused: Boolean = false,
    val notificationHint: Boolean = false,
    val leftHanded: Handedness = Handedness(),
)

sealed interface RunAction {
    data object Pause : RunAction

    data object Resume : RunAction

    /** To the next phase; also "start now" and "end the pause". */
    data object Skip : RunAction

    data object Restart : RunAction

    /** Already confirmed. */
    data object Stop : RunAction

    data object AllowNotifications : RunAction

    data class LeftHanded(val exerciseId: String, val hands: Handedness) : RunAction
}
