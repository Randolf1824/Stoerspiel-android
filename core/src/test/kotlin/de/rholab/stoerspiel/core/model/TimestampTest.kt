// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The one notation of SPEC 5.3: `YYYY-MM-DDThh:mm:ss±hh:mm`. */
class TimestampTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "2026-10-21T18:05:00+02:00", "2026-10-21T18:05:07+00:00", "2026-01-01T00:00:00-03:30",
            "2028-02-29T23:59:59-18:00", "2000-02-29T00:00:00+18:00", "1900-01-01T00:00:00+18:00",
            "9999-12-31T23:59:59-18:00", "2026-10-21T18:05:00-00:30", "2026-10-21T18:05:00+17:59",
        ],
    )
    fun `writes exactly what it read`(text: String) {
        assertEquals(text, assertNotNull(Timestamp.parse(text)).format())
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "2026-10-21", "2026-10-21T18:05+02:00", "2026-10-21T18:05:00Z", "2026-10-21T18:05:00-00:00",
            "2026-10-21T18:05:00.0+02:00", "2026-10-21T18:05:00+02", "2026-10-21T18:05:00+02:00:00",
            "2026-10-21T18:05:00+18:01", "2026-10-21T18:05:00-19:00", "2026-10-21T18:05:00+02:60",
            "2026-10-21T18:05:60+02:00", "2026-10-21T18:60:00+02:00", "2026-10-21T24:00:00+02:00",
            "2026-02-29T18:05:00+02:00", "1900-02-29T18:05:00+02:00", "2026-04-31T18:05:00+02:00",
            "1899-12-31T23:59:59+00:00", "0000-01-01T00:00:00+00:00", "10000-01-01T00:00:00+00:00",
            " 2026-10-21T18:05:00+02:00", "2026-10-21T18:05:00+02:00\n",
        ],
    )
    fun `rejects every other notation`(text: String) {
        assertNull(Timestamp.parse(text))
    }

    @Test
    fun `keeps local time and offset`() {
        val value = assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00")).value

        assertEquals(OffsetDateTime.parse("2026-10-21T18:05:00+02:00"), value)
        // The same instant elsewhere is a different timestamp.
        assertNotEquals(Timestamp.parse("2026-10-21T16:05:00+00:00"), Timestamp.of(value))
    }

    @Test
    fun `cuts off what a file cannot hold`() {
        val clock = OffsetDateTime.parse("2026-10-21T18:05:07.987654321+02:00")

        assertEquals("2026-10-21T18:05:07+02:00", Timestamp.of(clock).format())
        assertEquals(Timestamp.parse("2026-10-21T18:05:07+02:00"), Timestamp.of(clock))
    }

    /** Only historic time zones have such offsets. The instant stays right. */
    @Test
    fun `rounds an offset with seconds to minutes`() {
        val clock = OffsetDateTime.parse("2026-10-21T18:05:07+00:53:28")

        assertEquals("2026-10-21T18:04:39+00:53", Timestamp.of(clock).format())
    }

    @Test
    fun `refuses years a file cannot hold`() {
        assertFailsWith<IllegalArgumentException> { Timestamp.of(OffsetDateTime.parse("1899-12-31T23:59:59Z")) }
        assertFailsWith<IllegalArgumentException> { Timestamp.of(OffsetDateTime.parse("+10000-01-01T00:00:00Z")) }
    }

    /** SPEC 5.2 asks for the digits 0 to 9 in every language. */
    @Test
    fun `does not depend on the language of the device`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            assertEquals("2026-10-21T18:05:00+00:00", Timestamp.of(OffsetDateTime.parse("2026-10-21T18:05Z")).format())
        } finally {
            Locale.setDefault(previous)
        }
    }
}
