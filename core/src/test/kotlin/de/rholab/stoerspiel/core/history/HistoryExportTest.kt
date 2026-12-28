// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** The two files of an export (SPEC 5.2). */
class HistoryExportTest {
    private val now = time("2026-10-22T19:30:00+02:00")

    private fun ready(vararg entries: HistoryEntry) =
        assertIs<HistoryExport.Ready>(exportHistory(entries.toList(), now))

    private fun csv(vararg entries: HistoryEntry) = ready(*entries).csv.decodeToString()

    /** The line of the only training. */
    private fun row(entry: HistoryEntry) = csv(entry).removeSuffix("\r\n").substringAfter("\r\n")

    @Test
    fun `both files are sorted and the json file can be read again`() {
        val late = entry(1, "2026-10-21T18:05:00+02:00", partner = "Jonas", note = "a\n\tb")
        val early = entry(2, "2026-10-21T17:55:00-05:00", aborted = true, planName = "Früh")
        val same = entry(3, "2026-10-21T18:05:00+01:00", planName = "Gleich")
        val export = ready(same, late, early)

        val result = assertIs<ImportResult.Accepted>(SafeImporter.read(export.json.inputStream(), DocumentKind.HISTORY))
        assertEquals(History(now, listOf(early, late, same)), result.document)
        assertEquals(emptyList(), result.warnings)

        val plans = export.csv.decodeToString().removeSuffix("\r\n").split("\r\n").drop(1).map { it.split("\"")[5] }
        assertEquals(listOf("Früh", "Grundlagen", "Gleich"), plans)
    }

    @Test
    fun `the example of the spec is written byte for byte`() {
        val bytes = File(System.getProperty("testdata.dir"), "valid/history/spec-example.json").readBytes()
        val history = (SafeImporter.read(bytes.inputStream(), DocumentKind.HISTORY) as ImportResult.Accepted)
            .document as History

        val export = assertIs<HistoryExport.Ready>(exportHistory(history.entries, history.exportedAt))
        assertContentEquals(bytes, export.json)
    }

    @Test
    fun `up to ten thousand trainings fit`() {
        fun export(count: Int) = exportHistory((1..count).map { entry(it) }, now)

        assertIs<HistoryExport.Ready>(export(10_000))
        assertEquals(HistoryExport.TooLarge, export(10_001))
    }

    @Test
    fun `more than 5 MB are too large`() {
        fun export(count: Int) = exportHistory((1..count).map { entry(it, note = "😀".repeat(2000)) }, now)

        assertIs<HistoryExport.Ready>(export(600))
        assertEquals(HistoryExport.TooLarge, export(700))
    }

    /** Cannot come from the app. It must not be written, and "too large" would be the wrong message. */
    @Test
    fun `a broken entry is not written`() {
        val twice = assertIs<HistoryExport.Refused>(exportHistory(listOf(entry(1), entry(1)), now))
        assertEquals(listOf("history.duplicate_uuid"), twice.issues.map { it.code })

        for (note in listOf("a${Char(0)}", "$HIGH_SURROGATE", "${Char(0x202E)}")) {
            assertIs<HistoryExport.Refused>(exportHistory(listOf(entry(note = note)), now))
        }
        val exercises = List(101) { played("A") }
        assertIs<HistoryExport.Refused>(exportHistory(listOf(entry(exercises = exercises)), now))
    }

    @Test
    fun `the csv file as a whole`() {
        val training = entry(
            startedAt = "2026-10-21T08:05:59+02:00",
            seconds = 2480,
            aborted = true,
            exercises = listOf(played("Falkenberg"), played("Block; lang"), played("Aufschlag", 0, skipped = true)),
            planName = "Vorhand \"kurz\"",
            partner = "Jonas, Zoë",
            note = "gut\nweiter; so",
        )
        val header = """"date","time","plan","active_time","aborted","exercises_completed","exercises_total",""" +
            """"partner","note","exercises""""
        val line = listOf(
            "2026-10-21", "08:05", "Vorhand \"\"kurz\"\"", "0:41:20", "true", "2", "3",
            "Jonas, Zoë", "gut\nweiter; so", "Falkenberg; Block, lang; Aufschlag",
        ).joinToString(",") { "\"$it\"" }

        assertEquals("${Char(0xFEFF)}$header\r\n$line\r\n", csv(training))
    }

    @Test
    fun `missing texts are empty and times may be long`() {
        assertEquals(
            """"2026-10-21","18:05","Grundlagen","24:00:00","false","1","1","","","Falkenberg"""",
            row(entry(seconds = 86_400)),
        )
        assertEquals("\"0:00:07\"", row(entry(seconds = 7)).split(",")[3])
    }

    @Test
    fun `formulas are made harmless`() {
        // After the empty partner and before the exercises.
        fun note(text: String) = row(entry(note = text)).substringAfter("\"\",").substringBeforeLast(",")

        for (text in listOf("=1+1", "+1", "-1", "@A1", "  =1", "\n=1", "${NO_BREAK_SPACE}-1", "\tx", "\t")) {
            assertEquals("\"'$text\"", note(text))
        }
        for (text in listOf("1=1", " x", "\nx", "'=1", "a\n=1", "  ")) assertEquals("\"$text\"", note(text))
        assertEquals("\"'=\"\"x\"\"\"", note("=\"x\""))
    }

    @Test
    fun `every text of a user is protected`() {
        val line = row(entry(planName = "=P", partner = "+4930", exercises = listOf(played("@A"), played("=B"))))

        assertEquals(
            """"'=P","0:01:00","false","2","2","'+4930","","'@A; =B"""",
            line.substringAfter("\"18:05\","),
        )
        // Only the beginning of the finished field counts.
        assertEquals("\"A; =B\"", row(entry(exercises = listOf(played("A"), played("=B")))).substringAfterLast(","))
    }

    @Test
    fun `the files do not depend on the language`() {
        val training = entry(seconds = 2480, partner = "IRIS")
        val expected = ready(training)
        val actual = withArabicDigits { ready(training) }

        assertContentEquals(expected.json, actual.json)
        assertContentEquals(expected.csv, actual.csv)
    }

    @Test
    fun `file names have the date in digits 0 to 9`() = withArabicDigits {
        val date = LocalDate.of(2026, 3, 4)

        assertEquals("training-log-2026-03-04.json", HistoryFiles.json(date))
        assertEquals("training-log-2026-03-04.csv", HistoryFiles.csv(date))
    }

    @Test
    fun `only exports are offered for import, newest first`() {
        val names = listOf(
            "training-log-2025-12-31.json",
            "training-log-2026-10-21.json",
            "training-log-2026-02-31.json",
            "training-log-2026-10-21.csv",
            "training-log-2026-10-21.sync-conflict-20261022-101010-ABC.json",
            "training-log-2026-10-21.json.tmp",
            "Training-log-2026-10-21.json",
            "training-log-2026-10-21.json\n",
            "training-log-٢٠٢٦-10-21.json",
            "training-log-10000-01-01.json",
            "../training-log-2026-10-21.json",
            "",
        )

        assertEquals(
            listOf("training-log-2026-10-21.json", "training-log-2026-02-31.json", "training-log-2025-12-31.json"),
            HistoryFiles.importable(names),
        )
    }

    @Test
    fun `the date of a file the app writes`() {
        assertEquals(LocalDate.of(2028, 2, 29), HistoryFiles.dateOf("training-log-2028-02-29.json"))
        assertEquals(LocalDate.of(2026, 10, 21), HistoryFiles.dateOf("training-log-2026-10-21.csv"))
        for (name in listOf("training-log-2026-02-31.json", "training-log-2026-10-21.txt", "falkenberg.json")) {
            assertNull(HistoryFiles.dateOf(name), name)
        }
    }
}
