// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.slug

import de.rholab.stoerspiel.core.model.Ids
import java.text.Normalizer
import java.util.Locale

/** Ids suggested from names (SPEC 6.2). The result always satisfies [Ids.isValid]. */
object Slug {
    /** Used when a name has no letter or digit that an id can keep. */
    const val FALLBACK = "untitled"

    // Letters that have no decomposition into a base letter and a mark.
    private val folded = mapOf(
        'ä' to "ae", 'ö' to "oe", 'ü' to "ue", 'ß' to "ss",
        'æ' to "ae", 'œ' to "oe", 'ø' to "o", 'ł' to "l", 'đ' to "d",
    )

    fun of(name: String): String {
        val spelled = buildString {
            // Locale.ROOT: the language of the device must not change the id.
            for (char in name.lowercase(Locale.ROOT)) append(folded[char] ?: char.toString())
        }
        val plain = Normalizer.normalize(spelled, Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        val slug = plain.map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }
            .joinToString("")
            .split('-')
            .filter { it.isNotEmpty() }
            .joinToString("-")
            .cut(Ids.MAX_LENGTH)
        return slug.ifEmpty { FALLBACK }
    }

    /** The id for [name] that is not in [taken]: the plain one, else with `-2`, `-3` … (SPEC 6.2). */
    fun unique(name: String, taken: Set<String>): String {
        val base = of(name)
        if (base !in taken) return base
        var number = 2
        while (true) {
            val suffix = "-$number"
            val candidate = base.cut(Ids.MAX_LENGTH - suffix.length) + suffix
            if (candidate !in taken) return candidate
            number++
        }
    }

    // A cut must not leave a hyphen at the end.
    private fun String.cut(length: Int) = take(length).trimEnd('-')
}
