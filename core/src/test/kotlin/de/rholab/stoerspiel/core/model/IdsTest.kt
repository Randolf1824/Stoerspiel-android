// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The id rule of SPEC 4.1, which also guards every file name (SPEC 4.9). */
class IdsTest {
    @ParameterizedTest
    @ValueSource(strings = ["a", "0", "falkenberg", "grundlagen-45-min"])
    fun `accepts ids`(id: String) {
        assertTrue(Ids.isValid(id))
        assertTrue(Ids.isValid("a".repeat(64)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "A", "a-", "-a", "a--b", "a.json", "a/b", "..", "ä", "a ", "a\n"])
    fun `rejects everything else`(id: String) {
        assertFalse(Ids.isValid(id))
        assertFalse(Ids.isValid("a".repeat(65)))
    }
}
