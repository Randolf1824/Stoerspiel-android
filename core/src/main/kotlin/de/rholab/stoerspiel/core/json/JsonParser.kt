// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.validation.Issue
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

internal sealed interface JsonResult {
    data class Ok(val root: JsonNode) : JsonResult

    /** Parsing stops at the first error, so there is always exactly one issue. */
    data class Failed(val issue: Issue) : JsonResult
}

/**
 * Strict RFC 8259 parser with the additional rules of SPEC 4.9. It accepts any value as root; whether the root
 * has to be an object is checked by the caller. Size limits are the caller's job as well.
 */
internal object JsonParser {
    const val MAX_DEPTH = 10

    fun parse(bytes: ByteArray): JsonResult {
        val text = decodeUtf8(bytes)
        return try {
            when (text) {
                is Decoded.Text -> JsonResult.Ok(Reader(text.value).document())
                is Decoded.Invalid -> JsonResult.Failed(invalidEncoding(text.validPrefix))
            }
        } catch (failure: ParseFailure) {
            JsonResult.Failed(failure.issue)
        }
    }

    private sealed interface Decoded {
        data class Text(val value: String) : Decoded

        data class Invalid(val validPrefix: String) : Decoded
    }

    /** The whole input is checked before parsing. A single leading byte order mark is dropped. */
    private fun decodeUtf8(bytes: ByteArray): Decoded {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        // UTF-8 never decodes to more UTF-16 units than it has bytes.
        val output = CharBuffer.allocate(bytes.size)
        val result = decoder.decode(ByteBuffer.wrap(bytes), output, true)
        val text = output.flip().toString().removePrefix("﻿")
        return if (result.isError) Decoded.Invalid(text) else Decoded.Text(text)
    }

    private fun invalidEncoding(validPrefix: String): Issue {
        val lineStart = validPrefix.lastIndexOf('\n') + 1
        return Issue(
            code = "json.encoding",
            line = validPrefix.count { it == '\n' } + 1,
            column = validPrefix.codePointCount(lineStart, validPrefix.length) + 1,
        )
    }
}

/** Only used to leave the recursive descent; never escapes [JsonParser.parse]. */
private class ParseFailure(val issue: Issue) : RuntimeException(null, null, false, false)

private data class Mark(val line: Int, val column: Int)

private const val END = -1

private class Reader(private val text: String) {
    private var index = 0
    private var line = 1
    private var column = 1
    private var depth = 0

    fun document(): JsonNode {
        skipWhitespace()
        val root = value()
        skipWhitespace()
        if (peek() != END) fail("json.syntax")
        return root
    }

    private fun peek(): Int = if (index < text.length) text[index].code else END

    private fun mark() = Mark(line, column)

    private fun fail(code: String, at: Mark = mark()): Nothing =
        throw ParseFailure(Issue(code = code, line = at.line, column = at.column))

    private fun advance() {
        val char = text[index]
        index++
        if (char == '\n') {
            line++
            column = 1
        } else if (!char.isLowSurrogate()) {
            // A surrogate pair is one code point and counts as one column.
            column++
        }
    }

    private fun consume(expected: Char): Boolean {
        if (peek() != expected.code) return false
        advance()
        return true
    }

    private fun expect(expected: Char) {
        if (!consume(expected)) fail("json.syntax")
    }

    private fun skipWhitespace() {
        while (peek() == ' '.code || peek() == '\t'.code || peek() == '\n'.code || peek() == '\r'.code) advance()
    }

    private fun value(): JsonNode {
        val start = mark()
        return when (peek()) {
            '{'.code -> nested(start) { objectBody(start) }
            '['.code -> nested(start) { arrayBody(start) }
            '"'.code -> JsonString(string(), start.line, start.column)
            't'.code -> literal("true", JsonBool(true, start.line, start.column))
            'f'.code -> literal("false", JsonBool(false, start.line, start.column))
            'n'.code -> {
                literal("null", Unit)
                fail("json.null_forbidden", start)
            }
            '-'.code, in '0'.code..'9'.code -> number(start)
            else -> fail("json.syntax")
        }
    }

    /** Checks the limit before descending, so the recursion never gets deeper than [JsonParser.MAX_DEPTH]. */
    private fun nested(start: Mark, body: () -> JsonNode): JsonNode {
        if (depth == JsonParser.MAX_DEPTH) fail("security.depth_exceeded", start)
        depth++
        val node = body()
        depth--
        return node
    }

    private fun objectBody(start: Mark): JsonObject {
        advance()
        val members = mutableListOf<JsonMember>()
        val names = mutableSetOf<String>()
        skipWhitespace()
        if (!consume('}')) {
            do {
                skipWhitespace()
                val key = mark()
                if (peek() != '"'.code) fail("json.syntax")
                val name = string()
                if (!names.add(name)) fail("security.duplicate_key", key)
                skipWhitespace()
                expect(':')
                skipWhitespace()
                members += JsonMember(name, key.line, key.column, value())
                skipWhitespace()
            } while (consume(','))
            expect('}')
        }
        return JsonObject(members, start.line, start.column)
    }

    private fun arrayBody(start: Mark): JsonArray {
        advance()
        val items = mutableListOf<JsonNode>()
        skipWhitespace()
        if (!consume(']')) {
            do {
                skipWhitespace()
                items += value()
                skipWhitespace()
            } while (consume(','))
            expect(']')
        }
        return JsonArray(items, start.line, start.column)
    }

    private fun <T> literal(word: String, result: T): T {
        for (char in word) expect(char)
        return result
    }

    private fun isDigit() = peek() in '0'.code..'9'.code

    private fun digits() {
        if (!isDigit()) fail("json.syntax")
        while (isDigit()) advance()
    }

    /** Reads a complete RFC 8259 number before judging it, so malformed numbers stay syntax errors. */
    private fun number(start: Mark): JsonInt {
        val first = index
        consume('-')
        // No leading zeros: after a single 0 the integer part is over.
        if (!consume('0')) digits()
        var integral = true
        if (consume('.')) {
            integral = false
            digits()
        }
        if (consume('e') || consume('E')) {
            integral = false
            if (!consume('+')) consume('-')
            digits()
        }
        if (isDigit()) fail("json.syntax")
        if (!integral) fail("json.not_integer", start)
        val value = text.substring(first, index).toIntOrNull() ?: fail("json.int_out_of_range", start)
        return JsonInt(value, start.line, start.column)
    }

    private fun string(): String {
        advance()
        val result = StringBuilder()
        while (true) {
            val char = peek()
            when {
                char == END || char < ' '.code -> fail("json.syntax")
                char == '"'.code -> break
                char == '\\'.code -> escape(result)
                else -> {
                    result.append(char.toChar())
                    advance()
                }
            }
        }
        advance()
        return result.toString()
    }

    private fun escape(result: StringBuilder) {
        val start = mark()
        advance()
        val kind = peek()
        if (kind == END) fail("json.syntax")
        if (kind == 'u'.code) {
            unicodeEscape(result, start)
            return
        }
        result.append(
            when (kind.toChar()) {
                '"' -> '"'
                '\\' -> '\\'
                '/' -> '/'
                'b' -> '\b'
                'f' -> '\u000C'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                else -> fail("json.syntax")
            },
        )
        advance()
    }

    /** Reads `uXXXX`, and for a high surrogate also the following `\uXXXX`. */
    private fun unicodeEscape(result: StringBuilder, start: Mark) {
        val first = hexUnit()
        if (first.isLowSurrogate()) fail("json.encoding", start)
        result.append(first)
        if (first.isHighSurrogate()) {
            if (!consume('\\') || peek() != 'u'.code) fail("json.encoding", start)
            val second = hexUnit()
            if (!second.isLowSurrogate()) fail("json.encoding", start)
            result.append(second)
        }
    }

    private fun hexUnit(): Char {
        advance() // the 'u'
        var unit = 0
        repeat(4) {
            val digit = when (val char = peek()) {
                in '0'.code..'9'.code -> char - '0'.code
                in 'a'.code..'f'.code -> char - 'a'.code + 10
                in 'A'.code..'F'.code -> char - 'A'.code + 10
                else -> fail("json.syntax")
            }
            unit = unit * 16 + digit
            advance()
        }
        return unit.toChar()
    }
}
