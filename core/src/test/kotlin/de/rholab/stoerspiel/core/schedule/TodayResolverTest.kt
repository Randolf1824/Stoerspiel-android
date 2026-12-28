// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.schedule

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC 6.0, cases 2 to 4. 2026-12-22 is a Tuesday. */
class TodayResolverTest {
    private val tuesday = LocalDate.of(2026, 12, 22)
    private val exercises = mapOf("a" to Exercise("a", "A", Category.TECHNIQUE, Duration(60)))
    private val basics = Plan("basics", "Basics", listOf(PlanEntry("a")))
    private val serve = Plan("serve", "Serve", listOf(PlanEntry("a")))
    private val broken = Plan("broken", "Broken", listOf(PlanEntry("gone")))
    private val all = listOf(basics, serve, broken)

    private fun resolve(schedule: Schedule?, plans: List<Plan> = all, invalid: Boolean = false) =
        resolveToday(tuesday, schedule, invalid, plans, exercises)

    private fun on(day: Weekday, id: String) = Schedule(mapOf(day to id))

    @Test
    fun theWeekdayOfADate() {
        assertEquals(Weekday.TUE, weekdayOf(tuesday))
        assertEquals(Weekday.SUN, weekdayOf(LocalDate.of(2026, 12, 27)))
        assertEquals(Weekday.MON, weekdayOf(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun theStartablePlanOfTodayIsDueAndTheOtherStartableOnesFollow() {
        assertEquals(Today.Due(basics, listOf(serve)), resolve(on(Weekday.TUE, "basics")))
    }

    @Test
    fun withoutAPlanForTodayOnlyTheChoiceIsLeft() {
        val choice = Today.Choose(listOf(basics, serve))

        assertEquals(choice, resolve(on(Weekday.MON, "basics")))
        assertEquals(choice, resolve(null))
    }

    @Test
    fun aMissingPlanIsNamed() {
        assertEquals(
            Today.Choose(listOf(basics, serve), TodayHint.PlanMissing("deleted")),
            resolve(on(Weekday.TUE, "deleted")),
        )
    }

    @Test
    fun aPlanThatCannotBeStartedIsNamed() {
        assertEquals(
            Today.Choose(listOf(basics, serve), TodayHint.PlanNotStartable("Broken")),
            resolve(on(Weekday.TUE, "broken")),
        )
    }

    @Test
    fun anInvalidScheduleIsAnnounced() {
        assertEquals(
            Today.Choose(listOf(basics, serve), TodayHint.ScheduleInvalid),
            resolve(null, invalid = true),
        )
    }

    @Test
    fun withoutAnyPlanThereIsNothingToChoose() {
        assertEquals(Today.NoPlans, resolve(on(Weekday.TUE, "basics"), plans = emptyList()))
    }

    @Test
    fun plansThatCannotBeStartedLeaveAnEmptyChoice() {
        assertEquals(Today.Choose(emptyList()), resolve(null, plans = listOf(broken)))
    }
}
