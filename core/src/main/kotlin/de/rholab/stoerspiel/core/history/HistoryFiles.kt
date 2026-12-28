// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import java.time.DateTimeException
import java.time.LocalDate

/** The names of the exported files in `history/` (SPEC 5.2). They are made from a date, never from a text. */
object HistoryFiles {
    // [0-9] instead of \d so that only ASCII digits can ever match.
    private val EXPORT = Regex("training-log-([0-9]{4})-([0-9]{2})-([0-9]{2})\\.(json|csv)")

    fun json(date: LocalDate): String = "training-log-$date.json"

    fun csv(date: LocalDate): String = "training-log-$date.csv"

    /** Those of [names] that the import offers, newest first. Only the notation counts, not whether the day exists. */
    fun importable(names: List<String>): List<String> =
        names.filter { EXPORT.matchEntire(it)?.groupValues?.last() == "json" }.sortedDescending()

    /** The day of a file that [json] or [csv] may have named, or `null` if it is not one of them. */
    fun dateOf(name: String): LocalDate? {
        val (year, month, day) = EXPORT.matchEntire(name)?.destructured ?: return null
        return try {
            LocalDate.of(year.toInt(), month.toInt(), day.toInt())
        } catch (_: DateTimeException) {
            null
        }
    }
}
