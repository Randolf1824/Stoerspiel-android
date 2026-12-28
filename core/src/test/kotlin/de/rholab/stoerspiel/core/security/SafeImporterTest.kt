// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.core.validation.testdata
import de.rholab.stoerspiel.core.validation.validFiles
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/** The single way in for data from outside (SPEC 4.9). */
class SafeImporterTest {
    private fun read(bytes: ByteArray, kind: DocumentKind, fileName: String? = null) =
        SafeImporter.read(ByteArrayInputStream(bytes), kind, fileName)

    private fun accepted(bytes: ByteArray, kind: DocumentKind, fileName: String? = null) =
        assertIs<ImportResult.Accepted>(read(bytes, kind, fileName))

    @Test
    fun `accepts every valid file`() {
        for (valid in validFiles()) {
            val bytes = valid.file.readBytes()

            val result = accepted(bytes, valid.kind, valid.fileName)

            assertEquals(emptyList(), result.warnings, valid.label)
            assertEquals(String(bytes), JsonEmitter.write(result.document, JsonStyle.FILE), valid.label)
        }
    }

    @ParameterizedTest
    @EnumSource(DocumentKind::class)
    fun `allows a file exactly at the limit and rejects one byte more`(kind: DocumentKind) {
        val expectedLimit = when (kind) {
            DocumentKind.EXERCISE, DocumentKind.PLAN -> 64 * 1024
            DocumentKind.SCHEDULE -> 4 * 1024
            DocumentKind.BUNDLE -> 512 * 1024
            DocumentKind.HISTORY -> 5 * 1024 * 1024
        }
        val file = validFiles().first { it.kind == kind }.file
        // A byte order mark counts as part of the file.
        val content = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + file.readBytes()
        val atLimit = content + ByteArray(expectedLimit - content.size) { ' '.code.toByte() }

        accepted(atLimit, kind)
        val issue = assertIs<ImportResult.Rejected>(read(atLimit + ' '.code.toByte(), kind)).issues.single()

        assertEquals("security.too_large", issue.code)
        assertEquals(mapOf("limit" to "$expectedLimit"), issue.args)
        assertEquals(Severity.ERROR, issue.severity)
        assertEquals("" to null, issue.path to issue.line)
    }

    @ParameterizedTest
    @EnumSource(DocumentKind::class)
    fun `does not load an endless source`(kind: DocumentKind) {
        val stream = EndlessStream()

        assertIs<ImportResult.Rejected>(SafeImporter.read(stream, kind))

        assertEquals(SafeImporter.maxBytes(kind) + 1, stream.taken)
    }

    @Test
    fun `accepts with warnings and drops unknown fields when writing`() {
        val json = """{"format": 1, "kind": "exercise", "id": "x", "name": "X", "category": "warmup",
            "duration": "1m", "script": "rm -rf /"}"""

        val result = accepted(json.toByteArray(), DocumentKind.EXERCISE)

        assertEquals(listOf("schema.unknown_field"), result.warnings.map { it.code })
        assertFalse("script" in JsonEmitter.write(result.document, JsonStyle.FILE))
    }

    @Test
    fun `checks the file name of data folder files`() {
        val bytes = File(testdata, "valid/exercises/falkenberg.json").readBytes()

        accepted(bytes, DocumentKind.EXERCISE, "falkenberg.json")
        assertIs<ImportResult.Rejected>(read(bytes, DocumentKind.EXERCISE, "other.json"))
    }

    /** The largest documents the rules allow must still be readable after the app has written them. */
    @Test
    fun `can read back the largest exercise and plan it writes`() {
        val text = "😀".repeat(2000)
        val point = Point(-250, -400)
        val arrow = Arrow(point, point, 99, Hand.BH, Stroke.DEFENSE, listOf(Spin.BACK, Spin.SIDE), -100)
        val exercise = Exercise(
            id = "a".repeat(64),
            name = "😀".repeat(80),
            category = Category.SERVE_RETURN,
            duration = Duration(3599),
            playStyles = PlayStyle.entries,
            rubbers = Rubber.entries,
            playerSwitch = true,
            language = Language.DE,
            description = text,
            diagram = Diagram(point, point, List(50) { arrow }, List(50) { Marker(point, "😀😀😀") }),
        )
        val entry = PlanEntry("a".repeat(64), Duration(3599), false, Duration(3599))
        val plan = Plan("b".repeat(64), "😀".repeat(80), List(100) { entry }, Language.DE, text)

        for ((document, kind) in listOf<Pair<Document, DocumentKind>>(
            exercise to DocumentKind.EXERCISE,
            plan to DocumentKind.PLAN,
        )) {
            val written = JsonEmitter.write(document, JsonStyle.FILE).toByteArray()

            assertEquals(document, accepted(written, kind).document)
        }
    }

    /** Damaged files never cause an exception, and whatever is accepted can be written and read again. */
    @Test
    fun `survives randomly damaged files`() {
        val random = Random(4711)
        val sources = validFiles().map { it.file.readBytes() to it.kind }
        val noise = "{}[]\",:\\u0001 9-.\n\tx".toByteArray() + byteArrayOf(0, -1, -30, -128)

        repeat(20_000) {
            val (original, kind) = sources[random.nextInt(sources.size)]
            val damaged = original.toMutableList()
            repeat(1 + random.nextInt(4)) {
                val at = random.nextInt(damaged.size)
                when (random.nextInt(3)) {
                    0 -> damaged[at] = noise[random.nextInt(noise.size)]
                    1 -> damaged.add(at, noise[random.nextInt(noise.size)])
                    else -> damaged.removeAt(at)
                }
            }

            val result = read(damaged.toByteArray(), kind)

            if (result is ImportResult.Accepted) {
                val written = JsonEmitter.write(result.document, JsonStyle.FILE).toByteArray()
                assertEquals(result.document, accepted(written, kind).document)
            }
        }
    }
}
