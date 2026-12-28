// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.schedule

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus

/** Why the plan of a day does not count (SPEC 4.8). */
enum class DayProblem { MISSING, NOT_STARTABLE }

/** @property planName the name of the plan, or its id if there is no such plan */
data class DayRow(
    val day: Weekday,
    val planId: String? = null,
    val planName: String? = null,
    val problem: DayProblem? = null,
    val today: Boolean = false,
)

data class PlanChoice(val id: String, val name: String, val startable: Boolean = true)

/**
 * @property picking the day whose plan is being chosen
 * @property invalidFile there is a schedule file the app cannot read; saving replaces it (SPEC 4.10)
 */
data class ScheduleUiState(
    val status: EditorStatus,
    val days: List<DayRow> = emptyList(),
    val choices: List<PlanChoice> = emptyList(),
    val picking: Weekday? = null,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val invalidFile: Boolean = false,
    val droppedFields: List<String> = emptyList(),
    val discardAsked: Boolean = false,
    val replaceAsked: Boolean = false,
)

sealed interface ScheduleAction {
    data class OpenDay(val day: Weekday) : ScheduleAction

    /** [id] is `null` for "no training". */
    data class ChoosePlan(val id: String?) : ScheduleAction

    data object ClosePicker : ScheduleAction

    data object Save : ScheduleAction

    data object ConfirmReplace : ScheduleAction

    data object Back : ScheduleAction

    data object ConfirmDiscard : ScheduleAction

    data object DismissDialog : ScheduleAction
}
