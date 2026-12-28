// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.DocumentKind.HISTORY
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The training log, SPEC 5.3. Most rules have their cases in `testdata/`. */
class HistoryValidationTest {
    private val exercise = """{"id": "a", "name": "A", "active": "1m", "skipped": false}"""

    private fun uuid(number: Int) = "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0')

    private fun entry(number: Int, vararg changes: Pair<String, String?>) = obj(
        "uuid" to str(uuid(number)),
        "started_at" to str("2026-10-21T18:05:00+02:00"),
        "plan_id" to str("p"),
        "plan_name" to str("P"),
        "total_duration" to str("1m"),
        "aborted" to "false",
        "exercises" to "[$exercise]",
        *changes,
    )

    private fun history(vararg entries: String) = obj(
        "format" to "1",
        "kind" to str("history"),
        "exported_at" to str("2026-10-22T19:30:00+02:00"),
        "entries" to "[${entries.joinToString()}]",
    )

    private val model = History(
        exportedAt = assertNotNull(Timestamp.parse("2026-10-22T19:30:00+02:00")),
        entries = listOf(
            HistoryEntry(
                uuid = uuid(1),
                startedAt = assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00")),
                planId = "p",
                planName = "P",
                totalDuration = Duration(60),
                aborted = false,
                exercises = listOf(HistoryExercise("a", "A", Duration(60), skipped = false)),
            ),
        ),
    )

    @Test
    fun `maps a log`() {
        assertEquals(model, model<History>(history(entry(1)), HISTORY))

        val full = model<History>(history(entry(1, "partner" to str("Jo"), "note" to str("n"))), HISTORY)
        assertEquals("Jo" to "n", full.entries.single().partner to full.entries.single().note)
    }

    @Test
    fun `treats an empty partner and note as left out`() {
        val entry = model<History>(history(entry(1, "partner" to str(""), "note" to str(""))), HISTORY).entries.single()

        assertNull(entry.partner)
        assertNull(entry.note)
    }

    @Test
    fun `allows exactly the longest texts and the most exercises`() {
        val name = "😀".repeat(80)
        val entry = entry(
            1,
            "plan_name" to str(name),
            "partner" to str(name),
            "note" to str("😀".repeat(2000)),
            "exercises" to List(100) { exercise }.joinToString(prefix = "[", postfix = "]"),
        )

        assertEquals(100, model<History>(history(entry), HISTORY).entries.single().exercises.size)
    }

    @Test
    fun `names the bounds of a duration in a log`() {
        val issue = validate(history(entry(1, "total_duration" to str("1441m"))), HISTORY).issues.single()

        assertEquals("duration.out_of_range", issue.code)
        assertEquals(mapOf("min" to "0s", "max" to "1440m"), issue.args)
    }

    @Test
    fun `names the repeated uuid at every further occurrence`() {
        val issues = validate(history(entry(1), entry(1), entry(2), entry(1)), HISTORY).issues

        assertEquals(listOf("entries[1].uuid", "entries[3].uuid"), issues.map { it.path })
        assertEquals(setOf(mapOf("uuid" to uuid(1))), issues.map { it.args }.toSet())
    }

    /** A valid uuid counts even if the rest of its entry is broken; an invalid one is never a repetition. */
    @Test
    fun `compares only valid uuids`() {
        val broken = validate(history(entry(1, "plan_id" to null), entry(1)), HISTORY)
        assertEquals(
            listOf("history.duplicate_uuid entries[1].uuid", "schema.missing_field entries[0].plan_id"),
            broken.codes(),
        )

        val invalid = validate(history(entry(1, "uuid" to str("x")), entry(2, "uuid" to str("x"))), HISTORY)
        assertEquals(listOf("uuid.invalid entries[0].uuid", "uuid.invalid entries[1].uuid"), invalid.codes())
    }

    @Test
    fun `does not look into a list that is too long`() {
        val entry = entry(1, "exercises" to List(101) { "0" }.joinToString(prefix = "[", postfix = "]"))
        val issue = validate(history(entry), HISTORY).issues.single()

        assertEquals("security.too_many" to mapOf("limit" to "100"), issue.code to issue.args)
    }

    @Test
    fun `writes every field in table order`() {
        val document = model.copy(entries = listOf(model.entries.single().copy(partner = "Jo", note = "1\n2")))

        assertEquals(
            """{"format":1,"kind":"history","exported_at":"2026-10-22T19:30:00+02:00","entries":[{""" +
                """"uuid":"${uuid(1)}","started_at":"2026-10-21T18:05:00+02:00","plan_id":"p","plan_name":"P",""" +
                """"total_duration":"1m","aborted":false,"partner":"Jo","note":"1\n2",""" +
                """"exercises":[{"id":"a","name":"A","active":"1m","skipped":false}]}]}""",
            JsonEmitter.write(document, JsonStyle.COMPACT),
        )
    }

    @Test
    fun `leaves out an empty partner and note`() {
        val empty = model.copy(entries = listOf(model.entries.single().copy(partner = "", note = "")))

        assertEquals(JsonEmitter.write(model, JsonStyle.FILE), JsonEmitter.write(empty, JsonStyle.FILE))
    }
}
