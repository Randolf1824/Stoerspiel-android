// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class StarterOfferDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<StarterOfferAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: StarterOfferUiState) = rule.setContent { StarterOfferDialog(state, actions::add) }

    private fun text(value: String) = rule.onNodeWithText(value)

    @Test
    fun asksAndPassesOnTheAnswer() {
        show(StarterOfferUiState())

        text("Insert example exercises?").assertIsDisplayed()
        text("Insert").performClick()
        text("No, thanks").performClick()

        assertEquals(listOf(StarterOfferAction.Insert, StarterOfferAction.Skip), actions)
    }

    @Test
    fun takesNoAnswerWhileInserting() {
        show(StarterOfferUiState(busy = true))

        text("Insert").assertIsNotEnabled()
        text("No, thanks").assertIsNotEnabled()
    }

    @Test
    fun offersToTryAgainAfterAFailure() {
        show(StarterOfferUiState(failed = true))

        text("The examples could not be inserted.").assertIsDisplayed()
        text("Try again").performClick()

        assertEquals(listOf<StarterOfferAction>(StarterOfferAction.Insert), actions)
    }

    @Test
    fun usesTheGermanTexts() {
        Locale.setDefault(Locale.GERMANY)

        show(StarterOfferUiState())

        text("Beispielübungen einfügen?").assertIsDisplayed()
        text("Einfügen").assertIsDisplayed()
    }
}
