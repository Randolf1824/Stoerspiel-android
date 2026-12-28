// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.validation.isWhiteSpace

private val BYTE_ORDER_MARK = Char(0xFEFF)
private const val LINE_END = "\r\n"
private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60

private val COLUMNS = listOf(
    "date",
    "time",
    "plan",
    "active_time",
    "aborted",
    "exercises_completed",
    "exercises_total",
    "partner",
    "note",
    "exercises",
)

/** The table for spreadsheets (SPEC 5.2), in the order of [entries]. It cannot be imported. */
internal fun historyCsv(entries: List<HistoryEntry>): String = buildString {
    append(BYTE_ORDER_MARK)
    line(COLUMNS)
    for (entry in entries) line(entry.fields())
}

private fun HistoryEntry.fields(): List<String> {
    // Always "YYYY-MM-DDThh:mm:ss±hh:mm" with digits 0 to 9.
    val start = startedAt.format()
    val count = exerciseCount
    return listOf(
        start.substring(0, 10),
        start.substring(11, 16),
        withoutFormula(planName),
        clock(totalDuration),
        "$aborted",
        "${count.completed}",
        "${count.total}",
        withoutFormula(partner.orEmpty()),
        withoutFormula(note.orEmpty()),
        withoutFormula(exercises.joinToString("; ") { it.name.replace(';', ',') }),
    )
}

private fun StringBuilder.line(fields: List<String>) {
    fields.joinTo(this, ",", postfix = LINE_END) { "\"" + it.replace("\"", "\"\"") + "\"" }
}

/** `h:mm:ss` */
private fun clock(duration: Duration): String {
    fun twoDigits(value: Int) = value.toString().padStart(2, '0')
    val seconds = duration.seconds
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    return "${seconds / SECONDS_PER_HOUR}:${twoDigits(minutes)}:${twoDigits(seconds % SECONDS_PER_MINUTE)}"
}

/** A spreadsheet would run a text that begins like a formula. */
private fun withoutFormula(text: String): String {
    val first = text.firstOrNull { !isWhiteSpace(it) }
    val dangerous = first != null && first in "=+-@" || text.startsWith('\t')
    return if (dangerous) "'$text" else text
}
