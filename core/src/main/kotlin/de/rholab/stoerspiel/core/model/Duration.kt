// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

internal const val SECONDS_PER_MINUTE = 60

/** A whole number of seconds as used in files (SPEC 4.2). */
@JvmInline
value class Duration(val seconds: Int) {
    init {
        require(seconds >= 0) { "negative duration: $seconds" }
    }

    /** Shortest notation, e.g. `90` seconds become `1m30s`. */
    fun format(): String {
        val minutes = seconds / SECONDS_PER_MINUTE
        val rest = seconds % SECONDS_PER_MINUTE
        return when {
            minutes == 0 -> "${rest}s"
            rest == 0 -> "${minutes}m"
            else -> "${minutes}m${rest}s"
        }
    }
}
