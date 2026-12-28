// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

/**
 * What is known about a training that is over (SPEC 6.7), right after it and in the log.
 *
 * @property date day and time of the start, as it was at that place
 * @property activeTime as `mm:ss`
 * @property completed of [total] exercises
 * @property skipped `null` for an aborted training
 */
data class TrainingFacts(
    val planName: String,
    val date: String,
    val activeTime: String,
    val completed: Int,
    val total: Int,
    val skipped: Int?,
    val aborted: Boolean = false,
    val exercises: List<PlayedExercise> = emptyList(),
)
