// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Duration strings, SPEC 4.2 (and the history range of SPEC 5.3). */
class DurationParserTest {
    private fun parse(text: String, range: DurationRange = DurationRange.TRAINING) = DurationParser.parse(text, range)

    private fun ok(seconds: Int) = DurationResult.Ok(Duration(seconds))

    @ParameterizedTest
    @CsvSource(
        "30s, 30",
        "3m, 180",
        "1m30s, 90",
        "1m1s, 61",
        "1m59s, 119",
        "59m59s, 3599",
        "10m, 600",
    )
    fun `parses the three notations`(text: String, seconds: Int) {
        assertEquals(ok(seconds), parse(text))
    }

    @ParameterizedTest
    @CsvSource(
        "90s, 90",
        "60s, 60",
        "3600s, 3600",
    )
    fun `accepts a single seconds value of any size`(text: String, seconds: Int) {
        assertEquals(ok(seconds), parse(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "s", "m", "30", "1m30", "30s1m", "1m1m", "1h", "30S", "3M",
            // whitespace and signs
            " 30s", "30s ", "30s\n", "1m 30s", "+30s", "-30s",
            // only ASCII integers
            "1.5m", "1,5m", "1e2s", "٣٠s", "３０s",
            // leading zeros
            "05s", "00s", "03m", "1m05s", "01m5s",
            // combined form: minutes at least 1, seconds 1 to 59
            "0m30s", "1m0s", "0m0s", "1m60s", "1m90s",
            // syntax wins over range
            "99999999999999999999m99s",
        ],
    )
    fun `rejects wrong notation`(text: String) {
        assertEquals(DurationResult.SyntaxError, parse(text))
        assertEquals(DurationResult.SyntaxError, parse(text, DurationRange.HISTORY))
    }

    @ParameterizedTest
    @CsvSource(
        "5s, 5",
        "60m, 3600",
    )
    fun `accepts the training limits`(text: String, seconds: Int) {
        assertEquals(ok(seconds), parse(text))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0s", "0m", "4s", "61m", "60m1s", "3601s"])
    fun `rejects values outside the training range`(text: String) {
        assertEquals(DurationResult.OutOfRange, parse(text))
    }

    @ParameterizedTest
    @CsvSource(
        "0s, 0",
        "0m, 0",
        "4s, 4",
        "61m, 3660",
        "1440m, 86400",
        "86400s, 86400",
    )
    fun `accepts the wider history range`(text: String, seconds: Int) {
        assertEquals(ok(seconds), parse(text, DurationRange.HISTORY))
    }

    @ParameterizedTest
    @ValueSource(strings = ["1440m1s", "1441m", "86401s"])
    fun `rejects values above 24 hours in the history`(text: String) {
        assertEquals(DurationResult.OutOfRange, parse(text, DurationRange.HISTORY))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "2147483648s",
            "4294967301s", // 5 after an Int overflow
            "18446744073709551621s", // 5 after a Long overflow
            "99999999999999999999999999m",
            "99999999999999999999999999m1s",
            "153722867280912931m", // times 60 overflows a Long
        ],
    )
    fun `reports huge numbers as out of range without overflow`(text: String) {
        assertEquals(DurationResult.OutOfRange, parse(text))
        assertEquals(DurationResult.OutOfRange, parse(text, DurationRange.HISTORY))
    }

    @Test
    fun `handles input as long as a whole file`() {
        assertEquals(DurationResult.OutOfRange, parse("9".repeat(65_536) + "s"))
    }

    @ParameterizedTest
    @CsvSource(
        "0, 0s",
        "5, 5s",
        "59, 59s",
        "60, 1m",
        "61, 1m1s",
        "90, 1m30s",
        "3600, 60m",
        "86400, 1440m",
    )
    fun `formats as short as possible`(seconds: Int, text: String) {
        assertEquals(text, Duration(seconds).format())
    }

    @Test
    fun `rejects negative durations`() {
        assertFailsWith<IllegalArgumentException> { Duration(-1) }
    }

    @Test
    fun `parsing the formatted value returns the same duration`() {
        for (seconds in 5..3600) {
            assertEquals(ok(seconds), parse(Duration(seconds).format()))
        }
    }
}
