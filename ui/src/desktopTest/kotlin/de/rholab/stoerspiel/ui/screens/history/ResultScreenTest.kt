// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.history.HistoryForm
import de.rholab.stoerspiel.ui.samples.ResultSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ResultScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<ResultAction>()
    private var state by mutableStateOf(ResultSamples.done)
    private var height by mutableStateOf<Dp>(740.dp)

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(shown: ResultUiState) {
        state = shown
        rule.setContent {
            StoerspielTheme { Box(Modifier.size(390.dp, height)) { ResultScreen(state, ::act) } }
        }
    }

    private fun act(action: ResultAction) {
        actions += action
        // The field only keeps what comes back to it.
        if (action is ResultAction.PartnerChanged) {
            state = state.copy(fields = state.fields.copy(form = HistoryForm(action.partner)))
        }
    }

    private fun text(text: String) = rule.onNodeWithText(text)

    private fun sent(vararg expected: ResultAction) = assertEquals(expected.toList(), actions)

    /** SPEC 6.7 */
    @Test
    fun aFinishedTrainingShowsWhatWasDone() {
        show(ResultSamples.done)

        text("Forehand basics").assertIsDisplayed()
        text("Well done").assertIsDisplayed()
        text("Wednesday, 23 December, 18:05").assertIsDisplayed()
        text("41:20").assertIsDisplayed()
        text("5").assertIsDisplayed()
        text("of 6 exercises").assertIsDisplayed()
        text("1").assertIsDisplayed()
        text("skipped").assertIsDisplayed()
        // Only an aborted training lists its exercises.
        text("not played").assertDoesNotExist()
    }

    /** SPEC 6.7: skipped and not reached cannot be told apart, so there is no number of skipped ones. */
    @Test
    fun anAbortedTrainingSaysSoAndListsItsExercises() {
        show(ResultSamples.aborted)

        text("Ended early").assertIsDisplayed()
        text("skipped").assertDoesNotExist()
        text("It will be saved in the log as ended early. Completed exercises still count.").assertIsDisplayed()
        text("10:00").performScrollTo().assertIsDisplayed()
        text("03:42 · not finished").performScrollTo().assertIsDisplayed()
        assertEquals(2, rule.onAllNodesWithText("not played").fetchSemanticsNodes().size)
        rule.onNodeWithTag(PARTNER_FIELD).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag(NOTE_FIELD).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun partnerAndNoteCanBeTypedOrChosen() {
        show(ResultSamples.done)

        rule.onNodeWithTag(PARTNER_FIELD).performScrollTo().performTextInput("M")
        text("Mira").performScrollTo().performClick()
        rule.onNodeWithTag(NOTE_FIELD).performScrollTo().performTextInput("good")

        sent(
            ResultAction.PartnerChanged("M"),
            ResultAction.PartnerChanged("Mira"),
            ResultAction.NoteChanged("good"),
        )
    }

    @Test
    fun savingIsAlwaysInReachAndHappensOnce() {
        show(ResultSamples.done)

        text("Save").performClick()
        sent(ResultAction.Save)

        state = state.copy(saving = true)
        text("Save").assertIsNotEnabled()
    }

    /** The message is scrolled to: the save bar was tapped from anywhere on the page. */
    @Test
    fun aRefusedSaveShowsTheErrorAtItsField() {
        show(ResultSamples.aborted)
        height = 420.dp

        state = state.copy(fields = ResultSamples.errors.fields.copy(refused = 1))

        text("Use 0 to 80 characters.").assertIsDisplayed()
    }

    @Test
    fun aFailedSaveIsSaidAndTheTextsStay() {
        show(ResultSamples.done)

        state = ResultSamples.saveFailed.copy(fields = LogFieldsState(HistoryForm("Jonas"), refused = 1))

        text("The training could not be saved. Please try again.").assertIsDisplayed()
        text("Jonas").assertExists()
    }

    @Test
    fun discardingAsksFirst() {
        show(ResultSamples.done)

        text("Discard").performScrollTo().performClick()
        sent(ResultAction.Discard)

        state = ResultSamples.discard
        text("Discard the training?").assertIsDisplayed()
        text("Keep").performClick()
        rule.onAllNodesWithText("Discard")[1].performClick()
        sent(ResultAction.Discard, ResultAction.DismissDialog, ResultAction.ConfirmDiscard)
    }

    /** The keyboard comes up: what is being typed and "Save" stay visible. */
    @Test
    fun theFieldStaysVisibleAboveTheKeyboard() {
        show(ResultSamples.aborted)
        rule.onNodeWithTag(NOTE_FIELD).performScrollTo().performClick()

        height = 330.dp

        rule.onNodeWithTag(NOTE_FIELD).assertIsDisplayed()
        text("Save").assertIsDisplayed()
    }
}
