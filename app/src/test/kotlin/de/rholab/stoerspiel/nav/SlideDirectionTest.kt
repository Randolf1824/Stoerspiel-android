// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.nav

import de.rholab.stoerspiel.ui.components.MainTab
import org.junit.Test
import kotlin.test.assertEquals

/** The pages of the bottom navigation slide like the pages of the Android home screen (design-projekt.md, Bewegung). */
class SlideDirectionTest {
    @Test
    fun aTabFurtherRightComesInFromTheRight() {
        assertEquals(SlideDirection.FROM_RIGHT, slideDirection(MainTab.TODAY, MainTab.LIBRARY))
        assertEquals(SlideDirection.FROM_RIGHT, slideDirection(MainTab.TODAY, MainTab.SETTINGS))
        assertEquals(SlideDirection.FROM_RIGHT, slideDirection(MainTab.LIBRARY, MainTab.LOG))
        assertEquals(SlideDirection.FROM_RIGHT, slideDirection(MainTab.LOG, MainTab.SETTINGS))
        assertEquals(SlideDirection.FROM_RIGHT, slideDirection(MainTab.LIBRARY, MainTab.SETTINGS))
    }

    @Test
    fun aTabFurtherLeftComesInFromTheLeft() {
        assertEquals(SlideDirection.FROM_LEFT, slideDirection(MainTab.SETTINGS, MainTab.LOG))
        assertEquals(SlideDirection.FROM_LEFT, slideDirection(MainTab.LOG, MainTab.LIBRARY))
        assertEquals(SlideDirection.FROM_LEFT, slideDirection(MainTab.SETTINGS, MainTab.LIBRARY))
        assertEquals(SlideDirection.FROM_LEFT, slideDirection(MainTab.SETTINGS, MainTab.TODAY))
        assertEquals(SlideDirection.FROM_LEFT, slideDirection(MainTab.LIBRARY, MainTab.TODAY))
    }
}
