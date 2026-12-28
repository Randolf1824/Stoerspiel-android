// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import de.rholab.stoerspiel.ui.samples.ScanSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScanScreenTest {
    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @Test
    fun showsTheProgressAndOffersToStartAgain() = runComposeUiTest {
        val actions = mutableListOf<ScanAction>()
        setContent { StoerspielTheme { ScanScreen(ScanSamples.parts, { actions += it }) { Box(it) } } }

        onNodeWithText("2 of 3 parts found").assertExists()
        onNodeWithText("belongs to another code", substring = true).assertExists()
        onNodeWithText("Start over with this code").performScrollTo().performClick()
        assertEquals(listOf<ScanAction>(ScanAction.Restart), actions)
    }

    @Test
    fun withoutPermissionTheSettingsAndAFileAreOffered() = runComposeUiTest {
        val actions = mutableListOf<ScanAction>()
        setContent { StoerspielTheme { ScanScreen(ScanSamples.denied, { actions += it }) { Box(it) } } }

        onNodeWithText("Open app settings").performScrollTo().performClick()
        onNodeWithText("Open file").performScrollTo().performClick()
        assertEquals(listOf(ScanAction.OpenSettings, ScanAction.OpenFile), actions)
    }
}
