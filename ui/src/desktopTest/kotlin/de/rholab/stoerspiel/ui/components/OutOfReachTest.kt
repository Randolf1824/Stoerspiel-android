// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

class OutOfReachTest {
    @get:Rule
    val rule = createComposeRule()

    /**
     * What is not placed, the focus of a keyboard passes over. On a phone, refusing the focus at the edge of a hidden
     * page ended the search for the next element instead; the test runners do not show that, so this checks the means.
     */
    @Test
    fun aPageThatIsGoneIsNotPlaced() {
        var gone by mutableStateOf(true)
        var placed = 0
        rule.setContent {
            Box(Modifier.outOfReach(true) { gone }) { Box(Modifier.size(10.dp).onPlaced { placed++ }) }
        }
        rule.runOnIdle { assertEquals(0, placed) }

        gone = false

        rule.runOnIdle { assertEquals(1, placed) }
    }
}
