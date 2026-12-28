// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.screens.library.icon
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryIconsTest {
    /** SPEC 3: every category, play style and rubber has an icon of its own. */
    @Test
    fun everyValueHasItsOwnIcon() {
        val icons = Category.entries.map { it.icon } + PlayStyle.entries.map { it.icon } +
            Rubber.entries.map { it.icon }

        assertEquals(icons.size, icons.map { it.name }.toSet().size)
        assertEquals(13, icons.size)
    }
}
