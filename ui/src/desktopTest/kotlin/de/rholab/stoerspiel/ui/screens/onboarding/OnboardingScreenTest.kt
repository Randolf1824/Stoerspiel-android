// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.samples.OnboardingSamples
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FAILED = "The app cannot use this folder. Choose another one."

/** The screens before there is a usable data folder, SPEC 5.1. */
class OnboardingScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<OnboardingAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: OnboardingUiState) = rule.setContent { OnboardingScreen(state, actions::add) }

    @Test
    fun theFirstStartAsksForAFolder() {
        show(OnboardingSamples.firstStart)

        rule.onNodeWithText("Choose your data folder").assertIsDisplayed()
        rule.onNodeWithText(FAILED).assertDoesNotExist()
        rule.onNodeWithText("Choose folder").assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(listOf<OnboardingAction>(OnboardingAction.ChooseFolder), actions)
    }

    @Test
    fun aLostFolderCanBeChosenAgain() {
        show(OnboardingSamples.folderUnavailable)

        rule.onNodeWithText("Folder not available").assertIsDisplayed()
        rule.onNodeWithText("Choose folder again").performClick()

        assertEquals(listOf<OnboardingAction>(OnboardingAction.ChooseFolder), actions)
    }

    @Test
    fun saysWhenTheChosenFolderCannotBeUsed() {
        show(OnboardingSamples.choiceFailed)

        rule.onNodeWithText(FAILED).assertIsDisplayed()
    }

    @Test
    fun usesTheGermanTexts() {
        Locale.setDefault(Locale.GERMANY)

        show(OnboardingSamples.folderUnavailable)

        rule.onNodeWithText("Ordner nicht erreichbar").assertIsDisplayed()
        rule.onNodeWithText("Ordner neu wählen").assertIsDisplayed()
    }

    @Test
    fun theButtonStaysReachableWithLargeText() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                Box(Modifier.size(320.dp, 360.dp)) {
                    OnboardingScreen(OnboardingSamples.choiceFailed, actions::add)
                }
            }
        }

        rule.onNodeWithText("Choose folder").performScrollTo().assertIsDisplayed()
    }
}
