// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.model.Document

enum class JsonStyle {
    /** Files: indented, one field per line, final newline. */
    FILE,

    /** QR codes: no whitespace at all. */
    COMPACT,
}

/** The deterministic writer of SPEC 4.1. */
object JsonEmitter {
    /**
     * The document must satisfy the rules of SPEC 4, as models built by the validator do. Ordering and omission are
     * applied here, but values are not validated.
     *
     * @throws IllegalArgumentException if a string holds a control character other than newline and tab, or an
     * unpaired surrogate. SPEC 4.1 has no way to write them.
     */
    fun write(document: Document, style: JsonStyle): String = buildString {
        value(document.toTree(), style, indent = 0)
        if (style == JsonStyle.FILE) append('\n')
    }

    private fun StringBuilder.value(value: Any?, style: JsonStyle, indent: Int) {
        when (value) {
            is Map<*, *> -> block('{', '}', value.entries, style, indent, multiline = true) { entry ->
                string(entry.key as String)
                append(if (style == JsonStyle.FILE) ": " else ":")
                value(entry.value, style, indent + 1)
            }

            is List<*> -> block('[', ']', value, style, indent, multiline = value.any { it is Map<*, *> }) { item ->
                value(item, style, indent + 1)
            }

            is String -> string(value)
            else -> append(value)
        }
    }

    /** Arrays of scalars stay on one line, everything else gets one line per element. */
    private fun <T> StringBuilder.block(
        open: Char,
        close: Char,
        elements: Collection<T>,
        style: JsonStyle,
        indent: Int,
        multiline: Boolean,
        element: StringBuilder.(T) -> Unit,
    ) {
        val lines = style == JsonStyle.FILE && multiline && elements.isNotEmpty()
        append(open)
        elements.forEachIndexed { index, item ->
            if (index > 0) append(if (style == JsonStyle.FILE && !lines) ", " else ",")
            if (lines) newLine(indent + 1)
            element(item)
        }
        if (lines) newLine(indent)
        append(close)
    }

    private fun StringBuilder.newLine(indent: Int) {
        append('\n')
        repeat(indent) { append("  ") }
    }

    private fun StringBuilder.string(text: String) {
        append('"')
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            when (codePoint) {
                '"'.code -> append("\\\"")
                '\\'.code -> append("\\\\")
                '\n'.code -> append("\\n")
                '\t'.code -> append("\\t")
                else -> {
                    val writable = codePoint >= ' '.code && codePoint !in SURROGATES
                    require(writable) { "cannot write U+%04X".format(codePoint) }
                    appendCodePoint(codePoint)
                }
            }
            index += Character.charCount(codePoint)
        }
        append('"')
    }

    private val SURROGATES = Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code
}
