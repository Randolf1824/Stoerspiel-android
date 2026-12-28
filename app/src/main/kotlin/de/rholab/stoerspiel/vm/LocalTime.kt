// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.text.format.DateFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// The languages the texts of the app exist in; every other one gets the English texts (SPEC 3).
private val LANGUAGES = setOf("de", "en")

/** The locale of the device, or English if the app does not speak its language: dates and texts belong together. */
internal fun uiLocale(): Locale = Locale.getDefault().takeIf { it.language in LANGUAGES } ?: Locale.ENGLISH

/** Finding the pattern takes a while: with many times to write, keep the formatter. */
internal fun localFormatter(skeleton: String, locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

/** [time] as it was at its place, not converted to the zone of the device (SPEC 6.7), in the language of the user. */
internal fun localTime(time: OffsetDateTime, skeleton: String): String =
    localFormatter(skeleton, uiLocale()).format(time)
