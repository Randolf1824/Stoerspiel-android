// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Values and positions of the node tree, SPEC 4.8. */
class JsonParserTest {
    @Test
    fun `keeps members in file order`() {
        val root = assertIs<JsonObject>(parseOk("""{"b": 1, "a": 2, "c": 3}"""))

        assertEquals(listOf("b", "a", "c"), root.members.map { it.name })
        assertEquals(2, assertIs<JsonInt>(root["a"]).value)
        assertNull(root["missing"])
    }

    @Test
    fun `reads all value types`() {
        val root = assertIs<JsonObject>(parseOk("""{"s": "x", "i": -5, "t": true, "f": false, "a": [1], "o": {}}"""))

        assertEquals("x", assertIs<JsonString>(root["s"]).value)
        assertEquals(-5, assertIs<JsonInt>(root["i"]).value)
        assertEquals(true, assertIs<JsonBool>(root["t"]).value)
        assertEquals(false, assertIs<JsonBool>(root["f"]).value)
        assertEquals(1, assertIs<JsonArray>(root["a"]).items.size)
        assertEquals(0, assertIs<JsonObject>(root["o"]).members.size)
    }

    @Test
    fun `accepts any value as root`() {
        assertIs<JsonInt>(parseOk("5"))
        assertIs<JsonString>(parseOk("\"x\""))
        assertIs<JsonBool>(parseOk("true"))
        assertIs<JsonArray>(parseOk("[]"))
    }

    @ParameterizedTest
    @CsvSource("0, 0", "-0, 0", "7, 7", "2147483647, 2147483647", "-2147483648, -2147483648")
    fun `reads integers within Int32`(text: String, expected: Int) {
        assertEquals(expected, assertIs<JsonInt>(parseOk(text)).value)
    }

    @Test
    fun `resolves all escapes`() {
        val root = parseOk(""" "a\"b\\c\/d\be\ff\ng\rh\ti\u00e4j\u00C4k" """)

        assertEquals("a\"b\\c/d\be\u000Cf\ng\rh\tiäjÄk", assertIs<JsonString>(root).value)
    }

    @Test
    fun `combines surrogate pairs and keeps raw non-ASCII characters`() {
        assertEquals("😀", assertIs<JsonString>(parseOk("\"\\uD83D\\uDE00\"")).value)
        assertEquals("Störspiel 😀", assertIs<JsonString>(parseOk("\"Störspiel 😀\"")).value)
    }

    @Test
    fun `lets escaped control characters through, they are checked later`() {
        assertEquals("\u0000\u001F", assertIs<JsonString>(parseOk("\"\\u0000\\u001F\"")).value)
    }

    @Test
    fun `accepts raw DEL, which is not a control character in JSON`() {
        assertEquals("\u007F", assertIs<JsonString>(parseOk("\"\u007F\"")).value)
    }

    @Test
    fun `allows the four JSON whitespace characters around every token`() {
        val root = assertIs<JsonObject>(parseOk(" \t\r\n{ \t\r\n\"a\" \t\r\n: \t\r\n[ 1 , 2 ] \t\r\n} \t\r\n"))

        assertEquals(2, assertIs<JsonArray>(root["a"]).items.size)
    }

    @Test
    fun `ignores one byte order mark and does not count it`() {
        val result = JsonParser.parse(bytes(0xEF, 0xBB, 0xBF, """{"a":1}"""))

        val root = assertIs<JsonObject>(assertIs<JsonResult.Ok>(result).root)
        assertEquals(1 to 1, root.line to root.column)
        assertEquals(1 to 2, root.members.single().line to root.members.single().column)
    }

    @Test
    fun `records line and column of keys and values`() {
        val root = assertIs<JsonObject>(parseOk("{\n  \"a\": 1,\n  \"b\": [true, \"x\"]\n}"))

        assertEquals(1 to 1, root.line to root.column)
        val (a, b) = root.members
        assertEquals(2 to 3, a.line to a.column)
        assertEquals(2 to 8, a.value.line to a.value.column)
        assertEquals(3 to 3, b.line to b.column)
        val items = assertIs<JsonArray>(b.value).items
        assertEquals(3 to 9, items[0].line to items[0].column)
        assertEquals(3 to 15, items[1].line to items[1].column)
    }

    @ParameterizedTest
    @ValueSource(strings = ["\n", "\r\n"])
    fun `counts LF and CRLF as one line break`(lineBreak: String) {
        val root = assertIs<JsonObject>(parseOk("{$lineBreak\"a\": 1}"))

        assertEquals(2 to 1, root.members.single().line to root.members.single().column)
    }

    @Test
    fun `treats a lone CR as whitespace only`() {
        val root = assertIs<JsonObject>(parseOk("{\r\"a\": 1}"))

        assertEquals(1, root.members.single().line)
    }

    @Test
    fun `counts columns in code points and a tab as one`() {
        val root = assertIs<JsonObject>(parseOk("{\t\"😀\": \"ä😀\", \"b\": 1}"))

        val (first, second) = root.members
        assertEquals(3, first.column)
        assertEquals(8, first.value.column)
        assertEquals(14, second.column)
    }
}
