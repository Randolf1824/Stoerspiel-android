// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.today

enum class TodayStatus { LOADING, FAILED, READY, NO_PLANS }

/** The plan that is due today. */
data class DuePlan(val id: String, val name: String, val exercises: List<String>, val total: String)

data class TodayPlanRow(val id: String, val name: String, val entries: Int, val total: String)

sealed interface TodayNotice {
    data class PlanMissing(val id: String) : TodayNotice

    data class PlanNotStartable(val name: String) : TodayNotice

    data object ScheduleInvalid : TodayNotice
}

/** A training whose process died (SPEC 6.5). */
data class TodayResume(
    val plan: String,
    val number: Int,
    val count: Int,
    val exercise: String,
    val remaining: String,
    val started: String,
)

/**
 * @property due `null` if no plan is due today
 * @property plans the other plans that can be started
 */
data class TodayUiState(
    val status: TodayStatus,
    val date: String = "",
    val due: DuePlan? = null,
    val plans: List<TodayPlanRow> = emptyList(),
    val notice: TodayNotice? = null,
    val resume: TodayResume? = null,
)

sealed interface TodayAction {
    data class Start(val id: String) : TodayAction

    data class Preview(val id: String) : TodayAction

    data object OpenSchedule : TodayAction

    data object NewPlan : TodayAction

    /** A plan of somebody else, from a QR code (SPEC 6.6). */
    data object ScanPlan : TodayAction

    data object Resume : TodayAction

    /** Its result then waits in the form (SPEC 6.7). */
    data object EndResume : TodayAction
}
