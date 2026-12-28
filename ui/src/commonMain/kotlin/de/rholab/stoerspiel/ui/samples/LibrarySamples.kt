// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.ui.screens.library.BrokenRow
import de.rholab.stoerspiel.ui.screens.library.LibraryQuestion
import de.rholab.stoerspiel.ui.screens.library.ExerciseRow
import de.rholab.stoerspiel.ui.screens.library.LibraryStatus
import de.rholab.stoerspiel.ui.screens.library.LibraryTab
import de.rholab.stoerspiel.ui.screens.library.LibraryUiState
import de.rholab.stoerspiel.ui.screens.library.PlanRow
import de.rholab.stoerspiel.ui.screens.library.Problem
import de.rholab.stoerspiel.ui.screens.library.QuestionKind

object LibrarySamples {
    val empty = LibraryUiState(LibraryStatus.READY)

    val exercises = empty.copy(
        exercises = listOf(
            ExerciseRow("einspielen", "Einspielen diagonal", Category.WARMUP, "03:00"),
            ExerciseRow("falkenberg", "Falkenberg", Category.FOOTWORK, "08:00", DiagramSamples.drawing),
            ExerciseRow("topspin", "Topspin auf Unterschnitt", Category.TECHNIQUE, "06:00"),
        ),
        brokenExercises = listOf(
            BrokenRow("kaputt.json", Problem(
                "duration.out_of_range", 6, 15, "duration", more = 2, args = mapOf("min" to "5s", "max" to "60m"),
            )),
            BrokenRow("gesperrt.json", null),
        ),
    )

    val copying = exercises.copy(question = LibraryQuestion(QuestionKind.COPY, "falkenberg", "Falkenberg"))

    val deleting = exercises.copy(question = LibraryQuestion(QuestionKind.DELETE, "falkenberg", "Falkenberg"))

    val deletingPlan by lazy {
        plans.copy(
            question = LibraryQuestion(
                QuestionKind.DELETE_PLAN,
                "grundlagen-45-min",
                "Grundlagen 45 min",
                days = listOf(Weekday.MON, Weekday.THU),
            ),
        )
    }
    val deletingUsed = exercises.copy(
        question = LibraryQuestion(
            QuestionKind.DELETE, "falkenberg", "Falkenberg", listOf("Grundlagen 45 min", "Vorhand"),
        ),
    )

    val plans = empty.copy(
        tab = LibraryTab.PLANS,
        plans = listOf(
            PlanRow("abwehr", "Abwehrtraining", entries = 4, missing = 2),
            PlanRow("grundlagen-45-min", "Grundlagen 45 min", entries = 6, missing = 0),
        ),
    )

    val many = empty.copy(
        exercises = List(500) { ExerciseRow("e$it", "Übung ${it + 1}", Category.entries[it % 4], "05:00") },
    )
}
