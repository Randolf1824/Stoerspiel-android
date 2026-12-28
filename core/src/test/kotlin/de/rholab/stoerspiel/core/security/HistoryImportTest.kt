// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.DocumentKind.HISTORY
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.validation.Severity
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val LIMIT = 5 * 1024 * 1024

/** Files as large as SPEC 4.9 allows. They are built here, because they are too large for `testdata/`. */
class HistoryImportTest {
    private val time = assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00"))

    private fun history(count: Int, note: String?) = History(
        exportedAt = time,
        entries = List(count) {
            HistoryEntry(
                uuid = "3f1c2a9e-7b4d-4e21-9c0a-" + it.toString().padStart(12, '0'),
                startedAt = time,
                planId = "p",
                planName = "P",
                totalDuration = Duration(60),
                aborted = false,
                exercises = listOf(HistoryExercise("a", "A", Duration(60), skipped = false)),
                note = note,
            )
        },
    )

    private fun bytes(history: History) = JsonEmitter.write(history, JsonStyle.FILE).toByteArray()

    /** The generous limit only catches a hang. */
    private fun read(name: String, bytes: ByteArray): ImportResult {
        assertTrue(bytes.size <= LIMIT, "$name: ${bytes.size}")
        return assertTimeoutPreemptively<ImportResult>(java.time.Duration.ofSeconds(30), {
            SafeImporter.read(bytes.inputStream(), HISTORY)
        }, name)
    }

    private fun flood(entries: String) =
        """{"format":1,"kind":"history","exported_at":"2026-10-21T18:05:00+02:00","entries":$entries}""".toByteArray()

    /** `[item,item,…]` as often as it fits into the limit. */
    private fun filled(item: String) = "[" + "$item,".repeat((LIMIT - 200) / (item.length + 1)) + "$item]"

    @Test
    fun `reads the largest log and writes it back unchanged`() {
        val room = LIMIT - bytes(history(10_000, "n")).size
        val largest = history(10_000, "n".repeat(1 + room / 10_000))
        val bytes = bytes(largest)
        assertTrue(LIMIT - bytes.size < 10_000)

        val result = assertIs<ImportResult.Accepted>(read("largest log", bytes))

        assertEquals(emptyList(), result.warnings)
        assertEquals(largest, result.document)
        assertTrue(bytes.contentEquals(bytes(assertIs<History>(result.document))))
    }

    @Test
    fun `rejects one entry too many`() {
        val issues = assertIs<ImportResult.Rejected>(read("10001 entries", bytes(history(10_001, null)))).issues

        assertEquals(listOf("security.too_many" to "entries"), issues.map { it.code to it.path })
        assertEquals(mapOf("limit" to "10000"), issues.single().args)
    }

    @Test
    fun `survives more than a million entries`() {
        for (item in listOf("{}", "0", "[]", "{\"\":0}")) {
            val issues = assertIs<ImportResult.Rejected>(read("flood of $item", flood(filled(item)))).issues

            assertEquals(listOf("security.too_many"), issues.map { it.code }, item)
        }
    }

    /** Within both count limits, but with millions of missing fields (SPEC 4.8: at most 1000 of a severity). */
    @Test
    fun `survives millions of errors`() {
        val exercises = List(100) { "{}" }.joinToString(",", "[", "]")
        val entries = List(10_000) { """{"exercises":$exercises}""" }.joinToString(",", "[", "]")

        val issues = assertIs<ImportResult.Rejected>(read("missing fields", flood(entries))).issues

        assertEquals(1000, issues.size)
    }

    /** The error comes last and must not get lost behind the warnings. */
    @Test
    fun `rejects an error after a flood of unknown fields`() {
        val unknown = (0 until 300_000).joinToString("") { "\"x$it\":0," }

        fun file(exportedAt: String) =
            """{"format":1,"kind":"history",$unknown"exported_at":"$exportedAt","entries":[]}""".toByteArray()

        val accepted = assertIs<ImportResult.Accepted>(read("unknown fields", file("2026-10-21T18:05:00+02:00")))
        assertEquals(1000, accepted.warnings.size)

        val nested = """{"format":1,"kind":"history","exported_at":"2026-10-21T18:05:00+02:00","entries":[{""" +
            unknown + """"uuid":"x"},{"uuid":"y"}]}"""
        val rejected = assertIs<ImportResult.Rejected>(read("unknown fields, then errors", nested.toByteArray()))
        val errors = rejected.issues.filter { it.severity == Severity.ERROR }
        assertEquals(2, errors.count { it.code == "uuid.invalid" })
        assertEquals(1000, rejected.issues.size - errors.size)
    }
}
