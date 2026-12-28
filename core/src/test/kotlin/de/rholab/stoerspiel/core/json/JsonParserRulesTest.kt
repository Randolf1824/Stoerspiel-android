// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.validation.Severity
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** Parser rules of SPEC 4.9. */
@Timeout(2)
class JsonParserRulesTest {
    private fun assertError(code: String, text: String) = assertEquals(code, parseError(text).code, text)

    private fun assertEncodingError(input: ByteArray) =
        assertEquals("json.encoding", assertIs<JsonResult.Failed>(JsonParser.parse(input)).issue.code)

    private fun nested(levels: Int, open: String, close: String, inner: String = "") =
        open.repeat(levels) + inner + close.repeat(levels)

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", " ", "\n",
            // comments, trailing commas, quoting
            "{}//x", "/*x*/{}", "[1,]", "{\"a\":1,}", "{'a':1}", "['a']", "{a:1}",
            // structure
            "{", "}", "[", "]", "{\"a\"}", "{\"a\":}", "{\"a\" 1}", "[1 2]", "[,1]", "{,}", "{} {}", "{}x", "1 2",
            // literals and numbers
            "tru", "True", "nul", "NaN", "Infinity", "-Infinity", "01", "-01", "+1", "-", "1.", ".5", "1e", "1e+",
            "0x1",
            // strings
            "\"", "\"abc", "\"a\\q\"", "\"a\\\"", "\"\\u12\"", "\"\\u12g4\"", "\"a\nb\"", "\"a\tb\"", "\"\u0000\"",
            "\"\u001F\"",
            // other whitespace
            "\u000C{}", "\u00A0{}", "\u2028{}",
        ],
    )
    fun `rejects anything that is not strict JSON`(text: String) {
        assertError("json.syntax", text)
    }

    @Test
    fun `reports errors with empty path, severity error and a position`() {
        val issue = parseError("{\n  \"a\": x\n}")

        assertEquals("", issue.path)
        assertEquals(Severity.ERROR, issue.severity)
        assertEquals(2, issue.line)
        assertNotNull(issue.column)
    }

    @Test
    fun `rejects a second byte order mark`() {
        val result = JsonParser.parse(bytes(0xEF, 0xBB, 0xBF, 0xEF, 0xBB, 0xBF, "{}"))

        assertEquals("json.syntax", assertIs<JsonResult.Failed>(result).issue.code)
    }

    @Test
    fun `rejects invalid UTF-8`() {
        assertEncodingError(bytes("\"", 0x80, "\"")) // continuation byte without lead byte
        assertEncodingError(bytes("\"", 0xC3, "\"")) // truncated sequence
        assertEncodingError(bytes("\"", 0xC0, 0xAF, "\"")) // overlong slash
        assertEncodingError(bytes("\"", 0xED, 0xA0, 0x80, "\"")) // encoded surrogate
        assertEncodingError(bytes("\"", 0xF4, 0x90, 0x80, 0x80, "\"")) // above U+10FFFF
        assertEncodingError(bytes(0xFF, 0xFE, "{", 0, "}", 0)) // UTF-16
    }

    @Test
    fun `checks the encoding of the whole input before parsing`() {
        assertEncodingError(bytes("{x", 0xFF))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "\"\\uD800\"", "\"\\uDC00\"", "\"\\uD800x\"", "\"\\uD800\\n\"", "\"\\uD800\\uD800\"",
            "\"\\uDE00\\uD83D\"", "{\"\\uD800\": 1}",
        ],
    )
    fun `rejects unpaired surrogate escapes`(text: String) {
        assertError("json.encoding", text)
    }

    @Test
    fun `forbids null and points at it`() {
        val issue = parseError("{\n  \"a\": null\n}")

        assertEquals("json.null_forbidden", issue.code)
        assertEquals(2 to 8, issue.line to issue.column)
        assertError("json.null_forbidden", "null")
        assertError("json.null_forbidden", "[1, null]")
    }

    @ParameterizedTest
    @ValueSource(strings = ["1.0", "-0.5", "1e2", "1E+2", "1e-2", "1.5e3", "1e400", "99999999999999999999.5"])
    fun `rejects fractions and exponents and points at the number`(number: String) {
        val issue = parseError("[ $number]")

        assertEquals("json.not_integer", issue.code)
        assertEquals(1 to 3, issue.line to issue.column)
    }

    @ParameterizedTest
    @ValueSource(strings = ["2147483648", "-2147483649", "9223372036854775808", "-99999999999999999999999999"])
    fun `rejects integers outside Int32 and points at the number`(number: String) {
        val issue = parseError("[ $number]")

        assertEquals("json.int_out_of_range", issue.code)
        assertEquals(1 to 3, issue.line to issue.column)
    }

    @Test
    fun `rejects duplicate keys and points at the second one`() {
        val issue = parseError("{\"a\": 1,\n \"a\": 2}")

        assertEquals("security.duplicate_key", issue.code)
        assertEquals(2 to 2, issue.line to issue.column)
        assertEquals("", issue.path)
    }

    @Test
    fun `compares keys after resolving escapes`() {
        assertError("security.duplicate_key", "{\"a\": 1, \"\\u0061\": 2}")
        assertError("security.duplicate_key", "{\"x\": {\"a\": 1, \"a\": 1}}")
    }

    @Test
    fun `keeps keys apart that differ in code points`() {
        parseOk("{\"a\": 1, \"A\": 2}")
        parseOk("{\"\u00E4\": 1, \"a\u0308\": 2}") // precomposed and decomposed
        parseOk("{\"a\": {\"a\": 1}, \"b\": {\"a\": 2}}")
    }

    @Test
    fun `allows a depth of ten for arrays and objects alike`() {
        parseOk(nested(10, "[", "]"))
        parseOk(nested(10, "{\"a\":", "}", "1"))
        parseOk(nested(5, "{\"a\":[", "]}", "1"))
    }

    @Test
    fun `rejects the eleventh level and points at its opening bracket`() {
        val issue = parseError(nested(11, "[", "]"))

        assertEquals("security.depth_exceeded", issue.code)
        assertEquals(1 to 11, issue.line to issue.column)
        assertError("security.depth_exceeded", nested(11, "{\"a\":", "}", "1"))
        assertError("security.depth_exceeded", nested(5, "{\"a\":[", "]}", "{}"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["[", "{\"a\":"])
    fun `survives extremely deep input`(open: String) {
        assertError("security.depth_exceeded", open.repeat(100_000))
    }

    @Test
    fun `reports only the first error in file order`() {
        assertError("json.null_forbidden", "{\"a\": null, \"a\": 1.5}")
        assertError("security.duplicate_key", "{\"a\": 1, \"a\": null}")
        assertError("json.not_integer", "[1.5, x]")
    }

    @Test
    fun `never throws for truncated documents`() {
        val document = "{\"a\": [1, -2, true, false, \"x\\u00e4\\uD83D\\uDE00ö\"], \"b\": {}}".toByteArray()
        assertIs<JsonResult.Ok>(JsonParser.parse(document))

        for (length in 0 until document.size) {
            assertIs<JsonResult.Failed>(JsonParser.parse(document.copyOf(length)), "length $length")
        }
    }

    @Test
    fun `never throws for random input`() {
        val alphabet = "{}[]\",:\\u0123456789.eE+-truefalsn \n\t/ä".toByteArray() + byteArrayOf(0, -1, -64, -128)
        val random = Random(42)
        repeat(20_000) {
            JsonParser.parse(ByteArray(random.nextInt(40)) { alphabet[random.nextInt(alphabet.size)] })
        }
    }

    @Test
    fun `handles very long input`() {
        parseOk("\"" + "a".repeat(512 * 1024) + "\"")
        parseOk("[" + "1,".repeat(100_000) + "1]")
        assertError("json.int_out_of_range", "1".repeat(100_000))
    }
}
