// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** The id rule of SPEC 4.1. Valid ids are also safe as file names (SPEC 4.9). */
object Ids {
    const val MAX_LENGTH = 64
    private val pattern = Regex("[a-z0-9]+(-[a-z0-9]+)*")

    fun isValid(id: String): Boolean = id.length <= MAX_LENGTH && pattern.matches(id)
}

/** UUID version 4 in lower case, the key of a training in the log (SPEC 5.3). */
object Uuids {
    private val pattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")

    fun isValid(uuid: String): Boolean = pattern.matches(uuid)
}
