// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.history.HistoryFormError
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.screens.history.LogEntryUiState
import de.rholab.stoerspiel.ui.screens.history.LogFieldsState
import de.rholab.stoerspiel.ui.screens.history.LogMonth
import de.rholab.stoerspiel.ui.screens.history.LogRow
import de.rholab.stoerspiel.ui.screens.history.LogStatus
import de.rholab.stoerspiel.ui.screens.history.LogUiState
import de.rholab.stoerspiel.ui.screens.history.MonthLine
import de.rholab.stoerspiel.ui.screens.history.PlayedExercise
import de.rholab.stoerspiel.ui.screens.history.TrainingFacts

object LogSamples {
    private fun row(day: Int, weekday: Weekday, month: String, plan: String, partner: String?, time: String) =
        LogRow("$month-$day", day, weekday, "$day $month 2026, 18:05", plan, partner, time)

    val filled = LogUiState(
        LogStatus.READY,
        MonthLine("December", 4, 2, 19),
        listOf(
            LogMonth(
                "2026-12",
                "December 2026",
                listOf(
                    row(15, Weekday.TUE, "December", "Forehand basics", "Jonas", "41:20"),
                    row(12, Weekday.SAT, "December", "Serve and return", "Lea", "33:10"),
                    row(10, Weekday.THU, "December", "Forehand basics", "Jonas", "14:05").copy(aborted = true),
                    row(8, Weekday.TUE, "December", "Intensive footwork", null, "50:40"),
                ),
            ),
            LogMonth(
                "2026-11",
                "November 2026",
                listOf(row(28, Weekday.SAT, "November", "Backhand against backspin with a long name", "Lea", "129:45")),
            ),
        ),
    )

    val empty = LogUiState(LogStatus.READY)

    val failed = LogUiState(LogStatus.FAILED)

    val entry = LogEntryUiState(
        TrainingFacts(
            "Forehand basics",
            "Tuesday, 15 December 2026, 18:05",
            "41:20",
            completed = 3,
            total = 4,
            skipped = 1,
            exercises = listOf(
                PlayedExercise("Falkenberg", "10:00"),
                PlayedExercise("Forehand topspin against backhand block", "23:20"),
                PlayedExercise("Push – topspin", null, finished = false),
                PlayedExercise("Falkenberg", "08:00"),
            ),
        ),
        partner = "Jonas",
        note = "Falkenberg went well.\nServes too high.",
    )

    val aborted = LogEntryUiState(ResultSamples.aborted.training)

    val editing = entry.copy(
        editing = LogFieldsState(HistoryForm("Jonas", "Falkenberg went well.\nServes too high."), listOf("Jonas B.")),
    )

    val editErrors = entry.copy(
        editing = LogFieldsState(
            HistoryForm("J".repeat(81)),
            errors = listOf(
                HistoryFormError(HistoryField.PARTNER, "string.length", mapOf("min" to "0", "max" to "80")),
            ),
        ),
    )

    val discard = editing.copy(discardAsked = true)

    val deleting = entry.copy(deleteAsked = true)

    val entryFailed = LogEntryUiState(failed = true)
}
