// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.diagram

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC 6.3: with "remove animations" of the system there is no ball. */
@OptIn(ExperimentalTestApi::class)
class DiagramMotionTest {
    private var scale = 1f

    @get:Rule
    val rule = createComposeRule(
        object : MotionDurationScale {
            override val scaleFactor: Float get() = scale
        },
    )

    private fun balls(): Int {
        rule.setContent {
            StoerspielTheme(false) {
                DiagramView(
                    Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100)))),
                    Modifier.size(200.dp),
                    animated = true,
                )
            }
        }
        return rule.onAllNodesWithTag(BALL_TAG, useUnmergedTree = true).fetchSemanticsNodes().size
    }

    @Test
    fun anAnimatedDrawingHasABall() = assertEquals(1, balls())

    @Test
    fun withAnimationsRemovedThereIsNone() {
        scale = 0f

        assertEquals(0, balls())
    }
}
