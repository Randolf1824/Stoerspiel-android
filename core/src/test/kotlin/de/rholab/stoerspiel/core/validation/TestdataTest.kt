// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The files in `testdata/`, SPEC 4.12. */
class TestdataTest {
    @TestFactory
    fun `valid files have no issue at all`(): List<DynamicTest> = validFiles().map { valid ->
        dynamicTest(valid.label) {
            val result = Validator.validate(parsedFile(valid.file), valid.kind, valid.fileName)

            assertEquals(emptyList(), result.issues)
            assertNotNull(result.document)
        }
    }

    @TestFactory
    fun `invalid files report exactly the expected issues`(): List<DynamicTest> = caseFiles("invalid").map { case ->
        dynamicTest(case.name) {
            val expected = expectation(case)
            val result = Validator.validate(parsedFile(case), expected.source, expected.filename)

            assertIssues(expected, result.issues)
            assertEquals(expected.issues.any { it.severity == "error" }, result.document == null)
        }
    }

    @Test
    fun `every case has an expectation and the other way round`() = assertPaired("invalid")

    @Test
    fun `every validation code of SPEC 4_11 has a case`() {
        // security.too_large belongs to the size limit of the importer and is covered by testdata/malicious.
        val codes = setOf(
            "security.too_many", "security.control_char", "security.bidi_char", "schema.missing_field",
            "schema.wrong_type", "schema.unknown_field", "schema.unsupported_format", "schema.wrong_kind",
            "value.unknown_enum", "value.duplicate_enum", "value.out_of_range", "string.length", "string.blank",
            "array.empty", "id.invalid", "id.filename_mismatch", "point.invalid", "duration.syntax",
            "duration.out_of_range", "spin.conflict", "ref.unresolved", "bundle.duplicate_id",
            "bundle.unused_exercise", "plan.pause_after_last", "schedule.unknown_day", "json.root_not_object",
            "uuid.invalid", "timestamp.invalid", "history.duplicate_uuid",
        )
        val covered = caseFiles("invalid").flatMap { expectation(it).issues }.map { it.code }.toSet()

        assertEquals(emptySet(), codes - covered)
    }
}
