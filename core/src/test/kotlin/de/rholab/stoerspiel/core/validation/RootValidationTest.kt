// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.DocumentKind.EXERCISE
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Root object, `format` and `kind` decide whether validation can continue (SPEC 4.8, 4.9). */
class RootValidationTest {
    @ParameterizedTest
    @ValueSource(strings = ["[]", "1", "\"x\"", "true"])
    fun `requires an object as root`(json: String) {
        val result = validate(json, EXERCISE)

        assertEquals(listOf("json.root_not_object"), result.codes())
        assertNull(result.document)
    }

    @Test
    fun `checks format before kind and stops at the first problem`() {
        assertEquals(listOf("schema.missing_field format"), validate("{}", EXERCISE).codes())
        assertEquals(listOf("schema.missing_field kind"), validate("""{"format": 1}""", EXERCISE).codes())
        assertEquals(listOf("schema.wrong_type format"), validate("""{"format": true}""", EXERCISE).codes())
        assertEquals(listOf("schema.unsupported_format format"), validate("""{"format": 0}""", EXERCISE).codes())
        assertEquals(listOf("schema.wrong_kind kind"), validate("""{"format": 1, "kind": "x"}""", EXERCISE).codes())
    }

    @Test
    fun `names what was found and expected`() {
        assertEquals(mapOf("found" to "2"), validate("""{"format": 2}""", EXERCISE).issues.single().args)
        assertEquals(
            mapOf("expected" to "exercise", "found" to "plan"),
            validate("""{"format": 1, "kind": "plan"}""", EXERCISE).issues.single().args,
        )
    }

    @ParameterizedTest
    @EnumSource(DocumentKind::class, names = ["HISTORY"], mode = EnumSource.Mode.EXCLUDE)
    fun `takes a log only from its own source`(kind: DocumentKind) {
        assertEquals(listOf("schema.wrong_kind kind"), validate("""{"format": 1, "kind": "history"}""", kind).codes())
    }
}
