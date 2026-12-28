// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

/** Characters that change the direction of text and could disguise it (SPEC 4.9). */
internal fun Char.isBidiControl() = this in '‪'..'‮' || this in '⁦'..'⁩'

/**
 * Makes input text safe to show: control and direction characters become `\uXXXX` (SPEC 4.8). Also needed for names
 * of files that were not accepted.
 */
fun masked(text: String): String = buildString {
    for (char in text) {
        if (char.isISOControl() || char.isBidiControl()) {
            append("\\u").append(char.code.toString(16).uppercase().padStart(4, '0'))
        } else {
            append(char)
        }
    }
}
