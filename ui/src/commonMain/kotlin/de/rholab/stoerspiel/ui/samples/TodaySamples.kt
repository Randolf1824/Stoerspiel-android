// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.ui.screens.today.DuePlan
import de.rholab.stoerspiel.ui.screens.today.TodayNotice
import de.rholab.stoerspiel.ui.screens.today.TodayPlanRow
import de.rholab.stoerspiel.ui.screens.today.TodayStatus
import de.rholab.stoerspiel.ui.screens.today.TodayUiState

object TodaySamples {
    private val others = listOf(
        TodayPlanRow("serve", "Serve and return", 5, "35:00"),
        TodayPlanRow("footwork", "Footwork intense", 7, "52:00"),
    )

    val due = TodayUiState(
        TodayStatus.READY,
        date = "Thursday, December 17",
        due = DuePlan(
            "basics",
            "Forehand basics",
            listOf("Warm-up", "Falkenberg", "Push and topspin", "Short serve", "Block", "Free play"),
            "47:00",
        ),
        plans = others,
    )

    val choose = TodayUiState(TodayStatus.READY, date = "Friday, December 18", plans = others)

    val missing = choose.copy(notice = TodayNotice.PlanMissing("serve-old"))

    val noPlans = TodayUiState(TodayStatus.NO_PLANS, date = "Friday, December 18")
}
