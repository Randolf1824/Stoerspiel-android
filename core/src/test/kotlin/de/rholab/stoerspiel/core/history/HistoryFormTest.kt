// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import kotlin.test.Test
import kotlin.test.assertEquals

/** Partner and note (SPEC 6.7). */
class HistoryFormTest {
    private val nextLine = Char(0x85)

    private fun validate(partner: String = "", note: String = "") = HistoryForm(partner, note).validate()

    private fun errors(partner: String, note: String) =
        (validate(partner, note) as HistoryFormResult.Invalid).errors.map { it.field to it.code }

    @Test
    fun `empty means left out`() {
        assertEquals(HistoryFormResult.Valid(null, null), validate())
        assertEquals(HistoryFormResult.Valid(null, null), validate(" $NO_BREAK_SPACE\t", "\r\n $nextLine\n"))
    }

    @Test
    fun `outer space goes and inner space stays`() {
        assertEquals(HistoryFormResult.Valid("Jo  nas", "a\n\n\tb"), validate("  Jo  nas\n", "\n a\n\n\tb \n"))
        assertEquals(HistoryFormResult.Valid("Jonas", null), validate("$nextLine${NO_BREAK_SPACE}Jonas$nextLine"))
    }

    @Test
    fun `line ends become newlines`() {
        assertEquals(HistoryFormResult.Valid(null, "a\nb\nc\n\nd"), validate(note = "a\r\nb\rc\n\rd\r\n"))
    }

    @Test
    fun `unpaired surrogates go and pairs stay`() {
        assertEquals(
            HistoryFormResult.Valid("Jo😀nas", "x"),
            validate("${HIGH_SURROGATE}Jo😀${LOW_SURROGATE}nas$HIGH_SURROGATE", "$LOW_SURROGATE x"),
        )
        assertEquals(HistoryFormResult.Valid(null, null), validate("$HIGH_SURROGATE", " $LOW_SURROGATE "))
    }

    @Test
    fun `lengths count code points after cleaning`() {
        assertEquals(
            HistoryFormResult.Valid("😀".repeat(80), "😀".repeat(2000)),
            validate(" " + "😀".repeat(80), "😀".repeat(2000) + "\r\n"),
        )
        assertEquals(
            HistoryFormResult.Invalid(
                listOf(
                    HistoryFormError(HistoryField.PARTNER, "string.length", mapOf("min" to "0", "max" to "80")),
                    HistoryFormError(HistoryField.NOTE, "string.length", mapOf("min" to "0", "max" to "2000")),
                ),
            ),
            validate("a".repeat(81), "a".repeat(2001)),
        )
    }

    @Test
    fun `control and direction characters are reported at their field`() {
        for (code in listOf(0x00, 0x1B, 0x7F, 0x9F)) {
            assertEquals(
                listOf(
                    HistoryField.PARTNER to "security.control_char",
                    HistoryField.NOTE to "security.control_char",
                ),
                errors("a${Char(code)}b", "a${Char(code)}b"),
            )
        }
        assertEquals(
            listOf(HistoryField.PARTNER to "security.bidi_char", HistoryField.NOTE to "security.bidi_char"),
            errors("a${Char(0x202E)}b", "a${Char(0x2066)}b"),
        )
    }

    @Test
    fun `only the note has lines and tabs`() {
        for (text in listOf("a\nb", "a\tb", "a\r\nb")) {
            assertEquals(listOf(HistoryField.PARTNER to "security.control_char"), errors(text, text))
        }
    }

    @Test
    fun `starts with what is saved`() {
        assertEquals(HistoryForm("Jonas", ""), HistoryForm.of(entry(partner = "Jonas")))
        assertEquals(HistoryForm("", "gut"), HistoryForm.of(entry(note = "gut")))
    }
}
