// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.samples.TodaySamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The start page (SPEC 6.0): one tap to the training. */
class TodayScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<TodayAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: TodayUiState) = rule.setContent {
        StoerspielTheme(false) {
            Box(Modifier.size(412.dp, 900.dp)) { TodayScreen(state, actions::add) }
        }
    }

    private fun text(value: String, substring: Boolean = false) = rule.onNodeWithText(value, substring = substring)

    @Test
    fun thePlanOfTodayStartsWithOneTap() {
        show(TodaySamples.due)

        text("Forehand basics").assertIsDisplayed()
        text("6 exercises · 47:00").assertIsDisplayed()
        text("Start training").performClick()

        assertEquals(listOf<TodayAction>(TodayAction.Start("basics")), actions)
    }

    @Test
    fun theCardAndTheOtherPlansOpenThePreview() {
        show(TodaySamples.due)
        text("Forehand basics").performClick()
        text("Serve and return").performClick()

        assertEquals(listOf<TodayAction>(TodayAction.Preview("basics"), TodayAction.Preview("serve")), actions)
    }

    @Test
    fun aTapAnywhereOnTheTableOpensTheDetails() {
        show(TodaySamples.due)
        val start = text("Start training").fetchSemanticsNode().boundsInRoot

        // Below the net, beside the start button: the rim of the table.
        rule.onRoot().performTouchInput { click(Offset(start.center.x, start.bottom + 8f)) }

        assertEquals(listOf<TodayAction>(TodayAction.Preview("basics")), actions)
    }

    @Test
    fun aNoticeLeadsToTheWeekSchedule() {
        show(TodaySamples.missing)

        text("serve-old", substring = true).assertIsDisplayed()
        text("Open week schedule").performClick()

        assertEquals(listOf<TodayAction>(TodayAction.OpenSchedule), actions)
    }

    @Test
    fun withoutPlansOneCanBeCreated() {
        show(TodaySamples.noPlans)
        text("Create a plan").performClick()

        assertEquals(listOf<TodayAction>(TodayAction.NewPlan), actions)
    }

    /** SPEC 6.0, 6.5: an interrupted training stands on top of everything. */
    @Test
    fun anInterruptedTrainingCanGoOnOrBeEnded() {
        val actions = mutableListOf<TodayAction>()
        val resume = TodayResume("Basics", 3, 6, "Push", "02:10", "21 Dec 18:32")
        rule.setContent {
            StoerspielTheme { TodayScreen(TodayUiState(TodayStatus.LOADING, resume = resume)) { actions += it } }
        }

        rule.onNodeWithText("Exercise 3 of 6 · Push · 02:10 left · 21 Dec 18:32").assertIsDisplayed()
        rule.onNodeWithText("Continue").performClick()
        rule.onNodeWithText("End").performClick()

        assertEquals(listOf(TodayAction.Resume, TodayAction.EndResume), actions)
    }
}
