// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.slug

import de.rholab.stoerspiel.core.validation.NAME_LENGTH
import java.util.Locale

/** Names that may be used only once among the exercises, and once among the plans (SPEC 6.2). */
object Names {
    /** What is compared: without outer space and without case. */
    fun key(name: String): String = name.trim().lowercase(Locale.ROOT)

    /** [name] if its key is not in [taken], else with " (2)", " (3)" … within the allowed length (SPEC 6.6). */
    fun numbered(name: String, taken: Set<String>): String {
        if (key(name) !in taken) return name
        var number = 2
        while (true) {
            val candidate = withTail(name, " ($number)")
            if (key(candidate) !in taken) return candidate
            number++
        }
    }

    /** [name] followed by [tail]; a name that would become too long is shortened, never the tail. */
    fun withTail(name: String, tail: String): String {
        val room = (NAME_LENGTH.last - tail.codePointCount(0, tail.length)).coerceAtLeast(0)
        val trimmed = name.trim()
        val kept = if (trimmed.codePointCount(0, trimmed.length) > room) {
            trimmed.substring(0, trimmed.offsetByCodePoints(0, room)).trimEnd()
        } else {
            trimmed
        }
        return kept + tail
    }
}
