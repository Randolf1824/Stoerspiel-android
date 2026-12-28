// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import java.util.Locale

/** The two halves of an emoji. */
internal val HIGH_SURROGATE = Char(0xD83D)
internal val LOW_SURROGATE = Char(0xDE00)
internal val NO_BREAK_SPACE = Char(0xA0)

internal fun time(text: String): Timestamp = requireNotNull(Timestamp.parse(text)) { text }

internal fun uuid(number: Int): String = "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0')

internal fun played(name: String, seconds: Int = 60, skipped: Boolean = false) =
    HistoryExercise("falkenberg", name, Duration(seconds), skipped)

internal fun entry(
    number: Int = 1,
    startedAt: String = "2026-10-21T18:05:00+02:00",
    seconds: Int = 60,
    aborted: Boolean = false,
    exercises: List<HistoryExercise> = listOf(played("Falkenberg", seconds)),
    planName: String = "Grundlagen",
    partner: String? = null,
    note: String? = null,
) = HistoryEntry(
    uuid(number),
    time(startedAt),
    "grundlagen",
    planName,
    Duration(seconds),
    aborted,
    exercises,
    partner,
    note,
)

/** Arabic with its own digits: whatever goes into a file must not depend on the language. */
internal fun <T> withArabicDigits(block: () -> T): T {
    val before = Locale.getDefault()
    Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
    try {
        return block()
    } finally {
        Locale.setDefault(before)
    }
}
