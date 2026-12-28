// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.HistoryEntry
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Figures, order and months of the log, and the suggestions for the partner (SPEC 5.2, 6.7). */
class HistoryOverviewTest {
    private val today = LocalDate.of(2026, 12, 24)

    private fun numbers(entries: List<HistoryEntry>) = entries.map { it.uuid.takeLast(2).toInt() }

    @Test
    fun `x of y exercises`() {
        val exercises =
            listOf(played("A"), played("B", 10, skipped = true), played("A"), played("C", 0, skipped = true))

        assertEquals(ExerciseCount(2, 4, skipped = 2), entry(exercises = exercises).exerciseCount)
        assertEquals(ExerciseCount(1, 1, skipped = 0), entry().exerciseCount)
    }

    @Test
    fun `an aborted training does not tell what was skipped`() {
        val exercises = listOf(played("A"), played("B", 0, skipped = true))

        assertEquals(ExerciseCount(1, 2, skipped = null), entry(aborted = true, exercises = exercises).exerciseCount)
    }

    @Test
    fun `sorted by local time and then by uuid`() {
        val entries = listOf(
            // As instants the order would be 2, 1.
            entry(2, "2026-10-25T02:30:00+02:00"),
            entry(1, "2026-10-25T02:10:00+01:00"),
            entry(4, "2026-10-25T02:30:00-05:00"),
            entry(3, "2026-10-25T02:30:00+01:00"),
        )

        assertEquals(listOf(1, 2, 3, 4), numbers(entries.sortedWith(HISTORY_ORDER)))
        assertEquals(listOf(4, 3, 2, 1), months(entries).flatMap { numbers(it.entries) })
    }

    @Test
    fun `grouped by month, newest first`() {
        val entries = listOf(
            entry(1, "2025-12-31T23:59:59+01:00"),
            entry(2, "2026-12-01T00:00:00+14:00"), // still November in UTC
            entry(3, "2026-12-24T10:00:00+01:00"),
            entry(4, "2026-01-01T00:00:00+01:00"),
        )

        assertEquals(
            listOf(
                YearMonth.of(2026, 12) to listOf(3, 2),
                YearMonth.of(2026, 1) to listOf(4),
                YearMonth.of(2025, 12) to listOf(1),
            ),
            months(entries).map { it.month to numbers(it.entries) },
        )
        assertEquals(emptyList(), months(emptyList()))
    }

    @Test
    fun `the line of the newest month with trainings`() {
        val entries = listOf(
            entry(1, "2026-11-30T10:00:00+01:00", seconds = 5000),
            entry(2, "2026-10-02T10:00:00+02:00", seconds = 9000),
            entry(3, "2026-11-02T10:00:00+01:00", seconds = 7255, aborted = true),
        )

        assertEquals(
            MonthSummary(YearMonth.of(2026, 11), trainings = 2, hours = 3, minutes = 24, otherYear = false),
            monthSummary(entries, today),
        )
        assertNull(monthSummary(emptyList(), today))
    }

    @Test
    fun `minutes are rounded down after adding up`() {
        fun line(vararg seconds: Int) =
            monthSummary(seconds.mapIndexed { i, value -> entry(i, seconds = value) }, today)
                ?.let { it.hours to it.minutes }

        assertEquals(0L to 0, line(59))
        assertEquals(0L to 1, line(30, 30))
        assertEquals(0L to 59, line(3599))
        assertEquals(1L to 0, line(3600))
        assertEquals(48L to 0, line(86_400, 86_400))
    }

    @Test
    fun `another year is named`() {
        for (start in listOf("2025-12-24T10:00:00+01:00", "2027-01-01T10:00:00+01:00")) {
            assertEquals(true, monthSummary(listOf(entry(startedAt = start)), today)?.otherYear)
        }
    }

    private val partners = listOf("Jonas", "Anna", " jonas ", null, "  ", "Änne", "Bo", "Cem", "Dora", "Emil")
        .mapIndexed { i, name -> entry(i, "2026-10-${i + 10}T10:00:00+02:00", partner = name) }

    @Test
    fun `at most five partners, last used first, in their last spelling`() {
        assertEquals(listOf("Emil", "Dora", "Cem", "Bo", "Änne"), partnerSuggestions(partners.shuffled(), ""))
        assertEquals(listOf("jonas", "Anna"), partnerSuggestions(partners.take(5), "  "))
    }

    @Test
    fun `typing keeps those that begin with the text`() {
        assertEquals(listOf("jonas"), partnerSuggestions(partners, " JO"))
        assertEquals(listOf("Änne"), partnerSuggestions(partners, "ä"))
        assertEquals(emptyList(), partnerSuggestions(partners, "onas"))
    }
}
