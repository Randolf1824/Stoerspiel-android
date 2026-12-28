// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.History
import kotlin.test.Test
import kotlin.test.assertEquals

/** The preview of an import (SPEC 5.2). */
class HistoryMergeTest {
    private val exportedAt = time("2026-10-22T19:30:00+02:00")
    private val nothing = History(exportedAt, emptyList())
    private val file = History(exportedAt, listOf(entry(3), entry(1, note = "anders"), entry(2)))

    @Test
    fun `only unknown trainings are new, also if a known one differs`() {
        assertEquals(HistoryMerge(listOf(entry(3), entry(2)), known = 1), mergeHistory(file, setOf(uuid(1), uuid(9))))
    }

    @Test
    fun `nothing or everything is new`() {
        assertEquals(HistoryMerge(file.entries, known = 0), mergeHistory(file, emptySet()))
        assertEquals(HistoryMerge(emptyList(), known = 3), mergeHistory(file, setOf(uuid(1), uuid(2), uuid(3))))
        assertEquals(HistoryMerge(emptyList(), known = 0), mergeHistory(nothing, setOf(uuid(1))))
    }
}
