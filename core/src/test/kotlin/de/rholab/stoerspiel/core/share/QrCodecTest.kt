// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC 6.6 and the QR rules of 4.9. `testdata/qr/` was written by an independent implementation (Python). */
class QrCodecTest {
    private val testdata = File(System.getProperty("testdata.dir"), "qr")

    private fun document(file: File): Document = file.inputStream().use {
        assertIs<ImportResult.Accepted>(SafeImporter.readShared(it)).document
    }

    private fun bundle(file: File): Bundle = assertIs<Bundle>(document(file))

    private fun part(text: String) = assertIs<Frame.Part>(readFrame(text)).part

    private fun collect(frames: List<String>): QrCollector =
        frames.fold(QrCollector()) { collector, frame -> collector.add(part(frame)).collector }

    private fun cases(folder: File) = folder.listFiles { it: File -> it.extension == "qr" }!!.sortedBy { it.name }

    @TestFactory
    fun `codes of another implementation are read`(): List<DynamicTest> = cases(testdata).map { file ->
        dynamicTest(file.name) {
            val collector = collect(file.readLines().shuffled(Random(1)))

            assertTrue(collector.complete)
            val result = assertIs<ImportResult.Accepted>(collector.read())
            assertEquals(document(File(testdata, "${file.nameWithoutExtension}.json")), result.document)
        }
    }

    @TestFactory
    fun `attacks are refused`(): List<DynamicTest> = cases(File(testdata, "malicious")).map { file ->
        dynamicTest(file.name) {
            val expected = File(file.path.removeSuffix(".qr") + ".expected.json").readText()
            val outcome = assertTimeoutPreemptively<String>(Duration.ofSeconds(2)) { outcome(file.readLines()) }

            assertEquals(expected.trim().replace(" ", ""), outcome)
        }
    }

    /** As the expectation files put it. */
    private fun outcome(lines: List<String>): String {
        var collector = QrCollector()
        for (line in lines) {
            when (val frame = readFrame(line)) {
                Frame.NotATrainingCode -> return """{"result":"not_a_training_code"}"""
                Frame.Invalid -> return """{"result":"invalid_frame"}"""
                is Frame.Part -> collector = collector.add(frame.part).collector
            }
        }
        val rejected = assertIs<ImportResult.Rejected>(collector.read())
        val codes = rejected.issues.joinToString(",") { "\"${it.code}\"" }
        return """{"result":"rejected","codes":[$codes]}"""
    }

    private fun sample() = bundle(File(testdata, "several-parts.json"))

    @Test
    fun whatIsWrittenCanBeReadAgain() {
        val frames = QrCodec.encode(sample(), "0A9F", chunkChars = 100)!!

        assertTrue(frames.size > 1)
        frames.forEachIndexed { index, frame ->
            assertTrue(frame.startsWith("TT1/${index + 1}/${frames.size}/0A9F/"), frame)
            // Only what the alphanumeric mode of a QR code takes.
            assertTrue(Regex("[0-9A-Z $%*+\\-./:]+").matches(frame), frame)
        }
        assertEquals(sample(), assertIs<ImportResult.Accepted>(collect(frames).read()).document)
    }

    /** SPEC 6.6: one exercise travels on its own. */
    @Test
    fun anExerciseCanBeWrittenAndReadAgain() {
        val exercise = assertIs<Exercise>(document(File(testdata, "exercise.json")))
        val frames = QrCodec.encode(exercise, "0A9F")!!

        assertEquals(exercise, assertIs<ImportResult.Accepted>(collect(frames).read()).document)
    }

    @Test
    fun aSmallPlanFitsIntoOneCode() {
        assertEquals(1, QrCodec.encode(bundle(File(testdata, "single-part.json")), "1A2F")!!.size)
    }

    @Test
    fun morePartsThanAllowedAreNotWritten() {
        assertNull(QrCodec.encode(sample(), "1A2F", chunkChars = 10))
    }

    @Test
    fun theSetIsFourHexDigits() {
        repeat(20) { assertTrue(Regex("[0-9A-F]{4}").matches(QrCodec.randomSet(Random(it)))) }
    }

    /** SPEC 6.6: any order, duplicates and foreign parts are ignored. */
    @Test
    fun theCollectorTellsWhatAPartAdded() {
        val one = part("TT1/1/2/AAAA/BB8")
        val first = QrCollector().add(one)
        assertIs<Addition.Added>(first)
        assertEquals(1 to 2, first.collector.count to first.collector.total)

        assertIs<Addition.Duplicate>(first.collector.add(one))
        assertIs<Addition.OtherSet>(first.collector.add(part("TT1/2/2/BBBB/BB8")))
        // The same set but another number of parts cannot belong to it.
        assertIs<Addition.OtherSet>(first.collector.add(part("TT1/2/3/AAAA/BB8")))
        assertEquals(false, first.collector.complete)
        assertTrue(first.collector.add(part("TT1/2/2/AAAA/BB8")).collector.complete)
    }

    @Test
    fun framesThatAreNoneOfOurs() {
        for (text in listOf("", "TT2/1/1/AAAA/BB8", "tt1/1/1/AAAA/BB8")) {
            assertEquals(Frame.NotATrainingCode, readFrame(text), text)
        }
        for (text in listOf("TT1/", "TT1/0/1/AAAA/BB8", "TT1/1/0/AAAA/BB8", "TT1/1/1/AAAA", "TT1/1/1/AAAA/",
            "TT1/x/1/AAAA/BB8", "TT1/01/1/AAAA/BB8", "TT1/1/1/AAA/BB8", "TT1/1/1/AAAA/" + "A".repeat(5000))) {
            assertEquals(Frame.Invalid, readFrame(text), text)
        }
        // The slash belongs to the alphabet of Base45.
        assertEquals("A/B", part("TT1/1/1/AAAA/A/B").data)
    }
}
