// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.schedule

import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import java.time.LocalDate

fun weekdayOf(date: LocalDate): Weekday = Weekday.entries[date.dayOfWeek.value - 1]

/** Why the start page does not show the plan that should be due. */
sealed interface TodayHint {
    data class PlanMissing(val id: String) : TodayHint

    data class PlanNotStartable(val name: String) : TodayHint

    data object ScheduleInvalid : TodayHint
}

/** What the start page offers (SPEC 6.0, cases 2 to 4). Plans keep the order in which they were given. */
sealed interface Today {
    /** @property others the other plans that can be started */
    data class Due(val plan: Plan, val others: List<Plan>) : Today

    /** @property plans the plans that can be started; empty if there are plans but none of them can */
    data class Choose(val plans: List<Plan>, val hint: TodayHint? = null) : Today

    data object NoPlans : Today
}

/**
 * @param schedule `null` if there is no readable schedule
 * @param scheduleInvalid whether there is a schedule file that cannot be read (SPEC 4.10)
 * @param plans all readable plans
 */
fun resolveToday(
    date: LocalDate,
    schedule: Schedule?,
    scheduleInvalid: Boolean,
    plans: List<Plan>,
    exercises: Map<String, Exercise>,
): Today {
    if (plans.isEmpty()) return Today.NoPlans
    val startable = plans.filter { it.isStartable(exercises) }
    if (scheduleInvalid) return Today.Choose(startable, TodayHint.ScheduleInvalid)
    val id = schedule?.days?.get(weekdayOf(date)) ?: return Today.Choose(startable)
    val plan = plans.firstOrNull { it.id == id }
    return when {
        plan == null -> Today.Choose(startable, TodayHint.PlanMissing(id))
        plan !in startable -> Today.Choose(startable, TodayHint.PlanNotStartable(plan.name))
        else -> Today.Due(plan, startable - plan)
    }
}
