// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.slug.Names
import java.time.LocalDate
import java.time.YearMonth

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val MAX_SUGGESTIONS = 5

/** By local time without converting, then by `uuid` (SPEC 5.2). The log itself shows the reverse. */
val HISTORY_ORDER: Comparator<HistoryEntry> = compareBy({ it.startedAt.value.toLocalDateTime() }, { it.uuid })

private val NEWEST_FIRST = HISTORY_ORDER.reversed()

/**
 * "[completed] of [total] exercises" (SPEC 6.7).
 *
 * @property skipped `null` for an aborted training, which does not tell skipped exercises from those not reached
 */
data class ExerciseCount(val completed: Int, val total: Int, val skipped: Int?)

val HistoryEntry.exerciseCount: ExerciseCount
    get() {
        val completed = exercises.count { !it.skipped }
        return ExerciseCount(completed, exercises.size, (exercises.size - completed).takeUnless { aborted })
    }

/** The trainings of one month, newest first. */
data class HistoryMonth(val month: YearMonth, val entries: List<HistoryEntry>)

/** The whole log, newest first. */
fun months(entries: List<HistoryEntry>): List<HistoryMonth> =
    entries.sortedWith(NEWEST_FIRST).groupBy { it.month }.map { (month, trainings) -> HistoryMonth(month, trainings) }

/**
 * The line above the log (SPEC 6.7).
 *
 * @property hours whole hours of the active time, [minutes] the rest, rounded down
 * @property otherYear the month is not in the current year, which then has to be named
 */
data class MonthSummary(
    val month: YearMonth,
    val trainings: Int,
    val hours: Long,
    val minutes: Int,
    val otherYear: Boolean,
)

/** For the newest month with trainings; `null` if there are none. */
fun monthSummary(entries: List<HistoryEntry>, today: LocalDate): MonthSummary? {
    val newest = months(entries).firstOrNull() ?: return null
    val minutes = newest.entries.sumOf { it.totalDuration.seconds.toLong() } / SECONDS_PER_MINUTE
    return MonthSummary(
        month = newest.month,
        trainings = newest.entries.size,
        hours = minutes / MINUTES_PER_HOUR,
        minutes = (minutes % MINUTES_PER_HOUR).toInt(),
        otherYear = newest.month.year != today.year,
    )
}

private val HistoryEntry.month: YearMonth get() = YearMonth.from(startedAt.value)

/** Partners of earlier trainings that begin with [typed], last used first, each in its last spelling (SPEC 6.7). */
fun partnerSuggestions(entries: List<HistoryEntry>, typed: String): List<String> {
    val start = Names.key(typed)
    return entries.sortedWith(NEWEST_FIRST)
        .mapNotNull { it.partner?.trim()?.ifEmpty { null } }
        .distinctBy(Names::key)
        .filter { Names.key(it).startsWith(start) }
        .take(MAX_SUGGESTIONS)
}
