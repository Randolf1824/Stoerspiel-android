// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.samples.PlanPreviewSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The preview of a plan (design system, PlanVorschau). */
class PlanPreviewScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private var back = 0
    private var started = 0
    private var edited = 0

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: PlanPreviewUiState) = rule.setContent {
        StoerspielTheme(false) {
            Box(Modifier.size(412.dp, 900.dp)) { PlanPreviewScreen(state, { back++ }, { started++ }, { edited++ }) }
        }
    }

    private fun text(value: String, substring: Boolean = false) = rule.onNodeWithText(value, substring = substring)

    @Test
    fun showsFiguresAndExercises() {
        show(PlanPreviewSamples.basics)

        text("Forehand basics").assertIsDisplayed()
        text("31:15").assertIsDisplayed()
        text("Falkenberg").assertIsDisplayed()
        text("Countdown 5 s", substring = true).assertIsDisplayed()
        text("Back").performClick()
        assertEquals(1, back)
    }

    @Test
    fun aMissingExerciseIsMarked() {
        show(PlanPreviewSamples.missing)

        text("the total is only a part", substring = true).assertIsDisplayed()
        // At the entry and in the note above the list.
        assertEquals(2, rule.onAllNodesWithText("missing", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun thePlanCanBeStartedAndEditedAtTheLowerEdge() {
        show(PlanPreviewSamples.basics)

        text("Start plan").performClick()
        rule.onNodeWithContentDescription("Edit plan").performClick()

        assertEquals(1, started)
        assertEquals(1, edited)
    }

    @Test
    fun thePencilStandsBesideTheHeading() {
        show(PlanPreviewSamples.basics)
        val heading = text("Forehand basics").fetchSemanticsNode().boundsInRoot
        val pencil = rule.onNodeWithContentDescription("Edit plan").fetchSemanticsNode().boundsInRoot

        assertTrue(pencil.center.y in heading.top..heading.bottom, "$pencil not beside $heading")
    }

    @Test
    fun aPlanWithAMissingExerciseCanBeEditedButNotStarted() {
        show(PlanPreviewSamples.missing)

        text("Start plan").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Edit plan").assertIsEnabled()
    }
}
