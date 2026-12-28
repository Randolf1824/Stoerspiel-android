// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC 6.5: a sound for each event, heard when it is chosen. */
class SettingsSoundsTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<SettingsAction>()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    @Test
    fun aSoundIsChosenFromTheSheetOfItsEvent() {
        rule.setContent { StoerspielTheme { SettingsScreen { actions += it } } }

        rule.onNodeWithText("Sounds").performScrollTo().performClick()
        rule.onNodeWithText("Player switch").performClick()
        rule.onNode(hasText("Whistle") and isSelectable()).assertIsDisplayed().performClick()
        rule.onNode(hasText("Wood") and isSelectable()).performClick()

        assertEquals(
            listOf<SettingsAction>(
                SettingsAction.Sound(Tone.SWITCH, SoundStyle.WHISTLE),
                SettingsAction.Sound(Tone.SWITCH, SoundStyle.WOOD),
            ),
            actions,
        )
    }
}
