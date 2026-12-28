// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import de.rholab.stoerspiel.ui.samples.ShareSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class QrShareScreenTest {
    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @Test
    fun thePartsCanBeTurnedByHandAndTurnByThemselves() = runComposeUiTest {
        val actions = mutableListOf<QrShareAction>()
        mainClock.autoAdvance = false
        setContent { StoerspielTheme { QrShareScreen(ShareSamples.parts) { actions += it } } }
        mainClock.advanceTimeByFrame()

        onNodeWithText("2 / 3").assertExists()
        onNodeWithContentDescription("Next part").performClick()
        mainClock.advanceTimeBy(200)
        assertEquals(listOf<QrShareAction>(QrShareAction.Next), actions)
        mainClock.advanceTimeBy(QR_TURN_MILLIS)
        assertEquals(listOf<QrShareAction>(QrShareAction.Next, QrShareAction.Next), actions)
    }

    @Test
    fun aPlanThatIsTooLargeIsSaidSo() = runComposeUiTest {
        setContent { StoerspielTheme { QrShareScreen(ShareSamples.tooLarge) {} } }

        onNodeWithText("too large for QR codes", substring = true).assertExists()
    }
}
