// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.schedule.DayProblem
import de.rholab.stoerspiel.ui.screens.schedule.DayRow
import de.rholab.stoerspiel.ui.screens.schedule.PlanChoice
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleUiState

object ScheduleSamples {
    val week = ScheduleUiState(
        EditorStatus.READY,
        days = listOf(
            DayRow(Weekday.MON),
            DayRow(Weekday.TUE, "basics", "Forehand basics"),
            DayRow(Weekday.WED),
            DayRow(Weekday.THU, "old", "serve-old", DayProblem.MISSING),
            DayRow(Weekday.FRI, "footwork", "Footwork intense", today = true),
            DayRow(Weekday.SAT, "serve", "Serve and return", DayProblem.NOT_STARTABLE),
            DayRow(Weekday.SUN),
        ),
        choices = listOf(
            PlanChoice("basics", "Forehand basics"),
            PlanChoice("footwork", "Footwork intense"),
            PlanChoice("serve", "Serve and return", startable = false),
        ),
    )

    val picking = week.copy(picking = Weekday.MON)

    val invalid = ScheduleUiState(
        EditorStatus.READY,
        days = Weekday.entries.map { DayRow(it) },
        invalidFile = true,
    )

    val replace = invalid.copy(replaceAsked = true)
}
