// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.core.history.HistoryFormError
import de.rholab.stoerspiel.ui.screens.history.LogFieldsState
import de.rholab.stoerspiel.ui.screens.history.PlayedExercise
import de.rholab.stoerspiel.ui.screens.history.ResultUiState
import de.rholab.stoerspiel.ui.screens.history.TrainingFacts

object ResultSamples {
    val done = ResultUiState(
        TrainingFacts(
            "Forehand basics",
            "Wednesday, 23 December, 18:05",
            "41:20",
            completed = 5,
            total = 6,
            skipped = 1,
        ),
        fields = LogFieldsState(suggestions = listOf("Jonas", "Mira", "Tarek")),
    )

    val aborted = ResultUiState(
        TrainingFacts(
            "Forehand basics",
            "Wednesday, 23 December, 18:05",
            "13:42",
            completed = 1,
            total = 4,
            skipped = null,
            aborted = true,
            exercises = listOf(
                PlayedExercise("Falkenberg", "10:00"),
                PlayedExercise("Forehand topspin against backhand block", "03:42", finished = false),
                PlayedExercise("Push – topspin", null),
                PlayedExercise("Falkenberg", null),
            ),
        ),
    )

    val errors = done.copy(
        fields = LogFieldsState(
            HistoryForm("J".repeat(81), "Falkenberg went well.\nServes too high."),
            errors = listOf(
                HistoryFormError(HistoryField.PARTNER, "string.length", mapOf("min" to "0", "max" to "80")),
            ),
        ),
    )

    val saveFailed = done.copy(fields = LogFieldsState(HistoryForm("Jonas")), saveFailed = true)

    val discard = done.copy(discardAsked = true)
}
