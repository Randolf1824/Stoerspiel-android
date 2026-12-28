// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.core.history.exerciseCount
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.ui.screens.history.PlayedExercise
import de.rholab.stoerspiel.ui.screens.history.TrainingFacts
import java.util.Locale

/** @param withYear for the log, where a training can be years old */
internal fun factsOf(entry: HistoryEntry, locale: Locale, withYear: Boolean = false): TrainingFacts {
    val count = entry.exerciseCount
    return TrainingFacts(
        entry.planName,
        localFormatter(if (withYear) DATE_WITH_YEAR else "EEEEdMMMMHHmm", locale).format(entry.startedAt.value),
        clockTime(entry.totalDuration),
        count.completed,
        count.total,
        count.skipped,
        entry.aborted,
        entry.exercises.map { exercise ->
            val untouched = exercise.skipped && exercise.active.seconds == 0
            PlayedExercise(
                exercise.name,
                clockTime(exercise.active).takeUnless { untouched },
                finished = !exercise.skipped,
            )
        },
    )
}

/** Weekday, day, month, year and time of day, as a skeleton for [localFormatter]. */
internal const val DATE_WITH_YEAR = "yEEEEdMMMMHHmm"
