// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.validation.assertIssues
import de.rholab.stoerspiel.core.validation.assertPaired
import de.rholab.stoerspiel.core.validation.caseFiles
import de.rholab.stoerspiel.core.validation.expectation
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Every file in `testdata/malicious/` is rejected, without crash and within two seconds (SPEC 4.9). */
class MaliciousTestdataTest {
    @TestFactory
    fun `attacks are rejected with exactly the expected issues`(): List<DynamicTest> =
        caseFiles("malicious").map { case ->
            dynamicTest(case.name) {
                val expected = expectation(case)

                val result = assertTimeoutPreemptively<ImportResult>(Duration.ofSeconds(2)) {
                    case.inputStream().use { SafeImporter.read(it, expected.source, expected.filename) }
                }

                assertIssues(expected, assertIs<ImportResult.Rejected>(result).issues)
            }
        }

    @Test
    fun `every case has an expectation and the other way round`() = assertPaired("malicious")

    @Test
    fun `every protection rule of the parser and the importer has a case`() {
        // The QR rules have their cases in testdata/qr/malicious (QrCodecTest), a log over 5 MB is in SafeImporterTest.
        val codes = setOf(
            "security.too_large", "security.too_many", "security.duplicate_key", "security.depth_exceeded",
            "security.control_char", "security.bidi_char", "json.syntax", "json.encoding", "json.root_not_object",
            "json.null_forbidden", "json.not_integer", "json.int_out_of_range", "schema.wrong_kind",
            "schema.unsupported_format", "schema.wrong_type", "value.unknown_enum", "value.out_of_range",
            "duration.out_of_range", "string.length", "string.blank", "id.invalid", "id.filename_mismatch",
            "ref.unresolved", "uuid.invalid", "timestamp.invalid", "history.duplicate_uuid",
        )
        val covered = caseFiles("malicious").flatMap { expectation(it).issues }.map { it.code }.toSet()

        assertEquals(emptySet(), codes - covered)
    }

    @Test
    fun `every protection rule that applies to a log has a case with a log`() {
        val codes = setOf(
            "security.too_many", "security.control_char", "security.bidi_char", "schema.wrong_kind", "id.invalid",
            "duration.out_of_range", "uuid.invalid", "timestamp.invalid", "history.duplicate_uuid",
        )
        val covered = caseFiles("malicious").map { expectation(it) }.filter { it.source == DocumentKind.HISTORY }
            .flatMap { it.issues }.map { it.code }.toSet()

        assertEquals(emptySet(), codes - covered)
    }
}
