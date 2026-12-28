// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Exercise
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** SPEC 4.9: what comes by code or as a shared file is a bundle or one exercise. */
class SharedImportTest {
    private fun read(text: String) = SafeImporter.readShared(text.encodeToByteArray().inputStream())

    private fun codes(text: String) = assertIs<ImportResult.Rejected>(read(text)).issues.map { it.code }

    private val exercise = """{"format": 1, "kind": "exercise", "id": "a", "name": "A", "category": "warmup",
        "duration": "1m"}"""

    @Test
    fun anExerciseAndABundleAreTaken() {
        assertIs<Exercise>(assertIs<ImportResult.Accepted>(read(exercise)).document)
        val bundle = File(System.getProperty("testdata.dir"), "qr/single-part.json").readText()
        assertIs<Bundle>(assertIs<ImportResult.Accepted>(read(bundle)).document)
    }

    @Test
    fun everyOtherKindIsRefused() {
        for (kind in listOf("plan", "schedule", "history")) {
            assertEquals(listOf("schema.wrong_kind"), codes("""{"format": 1, "kind": "$kind"}"""), kind)
        }
        assertEquals(listOf("schema.missing_field"), codes("""{"format": 1}"""))
        assertEquals(listOf("json.root_not_object"), codes("[]"))
    }

    /** A log only comes in through its own import (SPEC 5.2), even if it is a valid one. */
    @Test
    fun aCompleteLogIsRefused() {
        val log = File(System.getProperty("testdata.dir"), "valid/history/spec-example.json").readText()

        val issue = assertIs<ImportResult.Rejected>(read(log)).issues.single()

        assertEquals("schema.wrong_kind", issue.code)
        assertEquals(mapOf("expected" to "bundle", "found" to "history"), issue.args)
    }

    /** The limit of an exercise file holds on this way, too. */
    @Test
    fun aLargeExerciseIsRefused() {
        assertEquals(listOf("security.too_large"), codes(exercise + " ".repeat(64 * 1024)))
    }
}
