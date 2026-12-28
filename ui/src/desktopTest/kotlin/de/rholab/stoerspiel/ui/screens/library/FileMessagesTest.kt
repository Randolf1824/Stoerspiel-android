// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SPEC 4.8: every message is translated. The codes are those of SPEC 4.9 and 4.11. */
class FileMessagesTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private val codes = listOf(
        "json.syntax", "json.encoding", "json.root_not_object", "json.null_forbidden", "json.not_integer",
        "json.int_out_of_range", "security.duplicate_key", "security.depth_exceeded", "security.too_large",
        "security.too_many", "security.control_char", "security.bidi_char", "schema.missing_field",
        "schema.wrong_type", "schema.unknown_field", "schema.unsupported_format", "schema.wrong_kind",
        "value.unknown_enum", "value.duplicate_enum", "value.out_of_range", "string.length", "string.blank",
        "array.empty", "id.invalid", "id.filename_mismatch", "point.invalid", "duration.syntax",
        "duration.out_of_range", "spin.conflict", "ref.unresolved", "bundle.duplicate_id", "bundle.unused_exercise",
        "plan.pause_after_last", "schedule.unknown_day", "uuid.invalid", "timestamp.invalid", "history.duplicate_uuid",
    )

    private val args = mapOf(
        "field" to "name", "expected" to "string", "found" to "plan", "value" to "x", "min" to "1", "max" to "80",
        "limit" to "65536", "id" to "abc", "day" to "xyz", "uuid" to "3f1c2a9e",
    )

    private fun messages(codes: List<String>, args: Map<String, String>): List<String> {
        var result = emptyList<String>()
        rule.setContent {
            val texts = codes.map { fileMessage(it, args) }
            result = texts
            Column { for (text in texts) Text(text) }
        }
        rule.waitForIdle()
        return result
    }

    @Test
    fun everyCodeHasItsOwnText() {
        val texts = messages(codes, args)

        codes.zip(texts).forEach { (code, text) ->
            assertFalse(code in text, "$code has no text of its own: $text")
            assertFalse("%" in text, "$code has an argument left over: $text")
            assertTrue(text.isNotBlank(), code)
        }
    }

    @Test
    fun theArgumentsAreNamed() {
        val texts = messages(
            listOf("schema.missing_field", "ref.unresolved", "security.too_large", "history.duplicate_uuid"),
            args,
        )

        assertTrue("name" in texts[0], texts[0])
        assertTrue("abc" in texts[1], texts[1])
        // The limit is given in bytes (SPEC 4.11).
        assertTrue("64" in texts[2], texts[2])
        assertTrue("3f1c2a9e" in texts[3], texts[3])
    }

    /** A file has its own syntax (SPEC 4.2): the hint of the editor, which also takes 1:30, would be wrong. */
    @Test
    fun theAdviceFitsAFile() {
        val texts = messages(listOf("duration.syntax", "security.too_large"), args)

        assertFalse("1:30" in texts[0], texts[0])
        assertFalse("would" in texts[1], texts[1])
    }

    /** `array.empty` can be about a plan or a training in the log (SPEC 4.11). */
    @Test
    fun anEmptyListIsNotOnlyAboutPlans() {
        assertFalse("plan" in messages(listOf("array.empty"), args).single().lowercase())
    }

    @Test
    fun typesAndKindsAreTranslated() {
        Locale.setDefault(Locale.GERMANY)
        val texts = messages(listOf("schema.wrong_type", "schema.wrong_kind"), args + ("expected" to "string"))
        val kinds = texts[1]

        assertTrue("Text" in texts[0] && "string" !in texts[0], texts[0])
        assertTrue("Plan" in kinds, kinds)
    }

    @Test
    fun anUnknownCodeIsStillShown() {
        assertTrue("new.code" in messages(listOf("new.code"), emptyMap()).single())
    }
}
