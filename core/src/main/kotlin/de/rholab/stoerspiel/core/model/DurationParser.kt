// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** Allowed values depend on where a duration is used (SPEC 4.2, 5.3). */
enum class DurationRange(val min: Duration, val max: Duration) {
    TRAINING(Duration(5), Duration(60 * 60)),
    HISTORY(Duration(0), Duration(24 * 60 * 60)),
}

sealed interface DurationResult {
    data class Ok(val duration: Duration) : DurationResult

    /** `duration.syntax` */
    data object SyntaxError : DurationResult

    /** `duration.out_of_range` */
    data object OutOfRange : DurationResult
}

object DurationParser {
    // No leading zeros. [0-9] instead of \d so that only ASCII digits can ever match.
    private const val NUMBER = "(0|[1-9][0-9]*)"
    private val minutesOnly = Regex("${NUMBER}m")
    private val secondsOnly = Regex("${NUMBER}s")

    // Combined form: at least one minute and 1 to 59 seconds.
    private val combined = Regex("([1-9][0-9]*)m([1-9]|[1-5][0-9])s")

    fun parse(text: String, range: DurationRange): DurationResult {
        minutesOnly.matchEntire(text)?.let { return inRange(it.groupValues[1], "0", range) }
        secondsOnly.matchEntire(text)?.let { return inRange("0", it.groupValues[1], range) }
        combined.matchEntire(text)?.let { return inRange(it.groupValues[1], it.groupValues[2], range) }
        return DurationResult.SyntaxError
    }

    private fun inRange(minutes: String, seconds: String, range: DurationRange): DurationResult {
        val max = range.max.seconds.toLong()
        // Anything that does not fit a Long or already exceeds the maximum is rejected before multiplying.
        val m = minutes.toLongOrNull()?.takeIf { it <= max } ?: return DurationResult.OutOfRange
        val s = seconds.toLongOrNull()?.takeIf { it <= max } ?: return DurationResult.OutOfRange
        val total = m * SECONDS_PER_MINUTE + s
        if (total !in range.min.seconds..max) return DurationResult.OutOfRange
        return DurationResult.Ok(Duration(total.toInt()))
    }
}
