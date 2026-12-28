// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.Segments
import de.rholab.stoerspiel.ui.icons.PencilIcon
import de.rholab.stoerspiel.ui.screens.settings.SettingsScreen
import de.rholab.stoerspiel.ui.screens.settings.SettingsUiState
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** What a touch or the keyboard gets back (design system, Rückmeldung and Haptik). */
class FeedbackTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val felt = mutableListOf<HapticFeedbackType>()
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalHapticFeedback provides haptics) { StoerspielTheme { content() } }
    }

    @Test
    fun theFocusOfTheKeyboardShows() {
        show { OutlineIconButton(PencilIcon, "Edit", {}) }
        val button = rule.onNodeWithContentDescription("Edit")
        val before = button.captureToImage().toPixelMap().buffer.toList()

        button.performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()

        assertNotEquals(before, button.captureToImage().toPixelMap().buffer.toList())
    }

    @Test
    fun choosingASegmentTicks() {
        show { Segments(listOf("A", "B"), 0, {}) }

        rule.onNodeWithText("B").performClick()

        assertEquals(listOf(HapticFeedbackType.SegmentTick), felt)
    }

    @Test
    fun aSwitchSaysWhichWayItWent() {
        show { SettingsScreen {} }

        rule.onNodeWithText("Warning", substring = true).performScrollTo().performClick()

        assertEquals(listOf(HapticFeedbackType.ToggleOff), felt)
    }

    @Test
    fun aStepperStopsAtItsLimit() {
        show { SettingsScreen(SettingsUiState(countdownSeconds = 3)) {} }

        rule.onNodeWithContentDescription("Shorter countdown").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Longer countdown").assertIsEnabled().performClick()

        assertEquals(listOf(HapticFeedbackType.SegmentTick), felt)
    }
}
