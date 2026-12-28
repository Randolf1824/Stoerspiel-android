// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A local time with its offset, as precise as a file holds it (SPEC 5.3). Equal only if both parts are. */
@JvmInline
value class Timestamp private constructor(val value: OffsetDateTime) {
    /** The only notation of SPEC 5.3. `OffsetDateTime.toString()` drops seconds and writes `Z`. */
    fun format(): String = value.format(FORMATTER)

    companion object {
        private val YEARS = 1900..9999
        private val FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx", Locale.ROOT)

        // As in SPEC 5.3; the groups are date and time without the offset, then the offset.
        private val PATTERN = Regex(
            "((?:19|[2-9][0-9])[0-9]{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12][0-9]|3[01])" +
                "T(?:[01][0-9]|2[0-3]):[0-5][0-9]:[0-5][0-9])" +
                "(?!-00:00)([+-](?:(?:0[0-9]|1[0-7]):[0-5][0-9]|18:00))",
        )

        /** `null` if [text] is written differently or names a day that does not exist. */
        fun parse(text: String): Timestamp? {
            val (local, offset) = PATTERN.matchEntire(text)?.destructured ?: return null
            val month = YearMonth.of(local.substring(0, 4).toInt(), local.substring(5, 7).toInt())
            if (!month.isValidDay(local.substring(8, 10).toInt())) return null
            return Timestamp(OffsetDateTime.of(LocalDateTime.parse(local), ZoneOffset.of(offset)))
        }

        /**
         * Drops fractions of a second. The seconds of an offset, which only historic time zones have, are dropped
         * as well; the instant stays the same.
         *
         * @throws IllegalArgumentException if the year is not within 1900 to 9999
         */
        fun of(value: OffsetDateTime): Timestamp {
            val minutes = value.offset.totalSeconds / SECONDS_PER_MINUTE
            val offset = ZoneOffset.ofTotalSeconds(minutes * SECONDS_PER_MINUTE)
            val rounded = value.withOffsetSameInstant(offset).truncatedTo(ChronoUnit.SECONDS)
            require(rounded.year in YEARS) { "year out of range: ${rounded.year}" }
            return Timestamp(rounded)
        }
    }
}
