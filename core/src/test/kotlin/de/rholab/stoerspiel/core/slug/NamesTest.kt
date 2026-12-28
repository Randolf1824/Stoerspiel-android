// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.slug

import kotlin.test.Test
import kotlin.test.assertEquals

/** Names that may be used only once (SPEC 6.2, 6.6). */
class NamesTest {
    private fun keys(vararg names: String) = names.map(Names::key).toSet()

    @Test
    fun `case and outer space make no difference`() {
        assertEquals(Names.key("Falkenberg"), Names.key("  falkenBERG "))
    }

    @Test
    fun `a free name stays and a taken one is numbered`() {
        assertEquals("Falkenberg", Names.numbered("Falkenberg", keys("Abend")))
        assertEquals("Falkenberg (2)", Names.numbered("Falkenberg", keys("falkenberg")))
        assertEquals("Falkenberg (3)", Names.numbered("Falkenberg", keys("Falkenberg", "Falkenberg (2)")))
    }

    @Test
    fun `a long name is shortened, not the number`() {
        val long = "😀".repeat(80)

        assertEquals("😀".repeat(76) + " (2)", Names.numbered(long, keys(long)))
    }
}
