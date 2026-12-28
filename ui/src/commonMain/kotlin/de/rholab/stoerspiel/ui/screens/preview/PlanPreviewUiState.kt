// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.preview

import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus

/**
 * @property title the name of the exercise, or its id if it is missing
 * @property duration with a player switch for both players; `null` if the exercise is missing
 */
data class PreviewRow(
    val number: Int,
    val title: String,
    val duration: String?,
    val switch: Boolean = false,
    val pause: String? = null,
)

/** @property totalComplete `false` if an exercise is missing, so that [total] is only a part */
data class PlanPreviewUiState(
    val status: EditorStatus,
    val name: String = "",
    val description: String? = null,
    val total: String = "",
    val totalComplete: Boolean = true,
    val pauses: Int = 0,
    val rows: List<PreviewRow> = emptyList(),
    val countdownSeconds: Int? = null,
)
