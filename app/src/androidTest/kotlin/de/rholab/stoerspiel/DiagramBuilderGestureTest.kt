// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.ui.screens.builder.DiagramBuilderScreen
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/** The gesture of the builder with real touch input (SPEC 6.3). */
@RunWith(AndroidJUnit4::class)
class DiagramBuilderGestureTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun swipingOverTheTableDrawsAnArrow() {
        val edits = mutableListOf<DiagramEdit>()
        rule.setContent {
            StoerspielTheme(false) { DiagramBuilderScreen(DiagramEdit(Diagram()), edits::add) {} }
        }

        // The canvas by its tag (CANVAS_TAG in :ui): what it says depends on the language of the device.
        rule.onNodeWithTag("diagram-canvas").performTouchInput {
            swipe(bottomCenter.copy(y = height * 0.8f), topCenter.copy(y = height * 0.2f))
        }
        rule.waitForIdle()

        assertEquals(listOf<Int?>(1), edits.single().diagram.arrows.map { it.n })
    }
}
