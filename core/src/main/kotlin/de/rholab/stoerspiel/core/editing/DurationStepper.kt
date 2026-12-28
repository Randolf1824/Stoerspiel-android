// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.model.Duration

/**
 * The + and − buttons of the duration counter in the editors (SPEC 6.2): steps of 30 s from 0:30 to 60:00.
 * Files may hold shorter durations (5 s and up, SPEC 4.2). Such a value is shown as it is and jumps to 0:30 when
 * stepped up; stepping down leaves it alone.
 */
object DurationStepper {
    const val MIN_SECONDS = 30
    const val MAX_SECONDS = 60 * 60
    const val DEFAULT_SECONDS = 5 * 60

    /** @param current the value so far; `null` starts at five minutes */
    fun step(current: Duration?, seconds: Int): Duration {
        val base = current?.seconds ?: DEFAULT_SECONDS
        if (base < MIN_SECONDS) return Duration(if (seconds > 0) MIN_SECONDS else base)
        return Duration((base + seconds).coerceIn(MIN_SECONDS, MAX_SECONDS))
    }
}
