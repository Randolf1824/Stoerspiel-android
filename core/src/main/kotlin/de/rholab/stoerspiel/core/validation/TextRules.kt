// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

/** A rule of SPEC 4.9 that a text breaks; [code] and [args] as in [Issue]. */
internal data class TextProblem(val code: String, val args: Map<String, String> = emptyMap())

/**
 * The checks for free text with a length in code points and the content rules of SPEC 4.9, shared by the reading of
 * files and the editors. The checks are independent. [multiline] additionally allows newline and tab.
 */
internal fun textProblems(text: String, length: IntRange, multiline: Boolean = false): List<TextProblem> {
    val problems = mutableListOf<TextProblem>()
    val codePoints = text.codePointCount(0, text.length)
    if (codePoints !in length) {
        problems += TextProblem("string.length", mapOf("min" to "${length.first}", "max" to "${length.last}"))
    }
    // A field without minimum length may be empty, then it may also be blank.
    if (length.first > 0 && text.isNotEmpty() && text.all(::isWhiteSpace)) problems += TextProblem("string.blank")
    if (text.any { it.isISOControl() && !(multiline && (it == '\n' || it == '\t')) }) {
        problems += TextProblem("security.control_char")
    }
    if (text.any { it.isBidiControl() }) problems += TextProblem("security.bidi_char")
    return problems
}

/** The Unicode property `White_Space`; Java's own definitions differ from it. */
internal fun isWhiteSpace(char: Char): Boolean = when (char.code) {
    in 0x09..0x0D, 0x20, 0x85, 0xA0, 0x1680, in 0x2000..0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000 -> true
    else -> false
}
