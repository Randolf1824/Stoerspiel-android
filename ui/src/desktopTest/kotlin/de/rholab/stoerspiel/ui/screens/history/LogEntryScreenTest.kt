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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.samples.LogSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** One training of the log (SPEC 6.7). */
class LogEntryScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<LogEntryAction>()
    private var state by mutableStateOf(LogEntryUiState())

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(shown: LogEntryUiState) {
        state = shown
        rule.setContent {
            StoerspielTheme { Box(Modifier.size(412.dp, 740.dp)) { LogEntryScreen(state) { actions += it } } }
        }
    }

    private fun text(text: String) = rule.onNodeWithText(text)

    private fun sent(vararg expected: LogEntryAction) = assertEquals(expected.toList(), actions)

    @Test
    fun showsWhatWasSaved() {
        show(LogSamples.entry)

        text("Tuesday, 15 December 2026, 18:05").assertIsDisplayed()
        text("Forehand basics").assertIsDisplayed()
        text("ended early").assertDoesNotExist()
        text("41:20").assertIsDisplayed()
        text("of 4 exercises").assertIsDisplayed()
        text("skipped").assertIsDisplayed()
        text("Forehand topspin against backhand block").performScrollTo().assertIsDisplayed()
        text("not played").performScrollTo().assertIsDisplayed()
        text("Jonas").performScrollTo().assertIsDisplayed()
        text("Falkenberg went well.\nServes too high.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anAbortedTrainingSaysSoAndCountsNothingAsSkipped() {
        show(LogSamples.aborted)

        text("ended early").assertIsDisplayed()
        text("skipped").assertDoesNotExist()
        text("03:42 · not finished").performScrollTo().assertIsDisplayed()
        text("no partner").performScrollTo().assertIsDisplayed()
        text("No note").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leadsBackToEditingAndToDeleting() {
        show(LogSamples.entry)

        text("Back").performClick()
        text("Edit").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Delete training").performClick()

        sent(LogEntryAction.Back, LogEntryAction.Edit, LogEntryAction.Delete)
    }

    @Test
    fun partnerAndNoteAreChangedOnAPageOfTheirOwn() {
        show(LogSamples.editing)

        text("Partner and note").assertIsDisplayed()
        text("Delete this training?").assertDoesNotExist()
        text("Jonas B.").performClick()
        rule.onNodeWithTag(NOTE_FIELD).performScrollTo().performTextInput("x")
        text("Apply").performClick()
        text("Back").performClick()

        assertEquals(LogEntryAction.PartnerChanged("Jonas B."), actions[0])
        assertEquals(true, actions[1] is LogEntryAction.NoteChanged)
        assertEquals(listOf<LogEntryAction>(LogEntryAction.Apply, LogEntryAction.Back), actions.takeLast(2))

        state = state.copy(busy = true)
        text("Apply").assertIsNotEnabled()
    }

    @Test
    fun problemsWhileEditingAreSaid() {
        show(LogSamples.editErrors)
        text("Use 0 to 80 characters.").assertIsDisplayed()

        state = LogSamples.editing.copy(
            saveFailed = true,
            editing = LogSamples.editing.editing?.copy(refused = 1),
        )
        text("The changes could not be saved. Please try again.").assertIsDisplayed()
    }

    @Test
    fun leavingWithChangesAsks() {
        show(LogSamples.discard)

        text("Your changes to this training are not saved.").assertIsDisplayed()
        text("Keep editing").performClick()
        text("Discard").performClick()

        sent(LogEntryAction.DismissDialog, LogEntryAction.ConfirmDiscard)
    }

    @Test
    fun deletingAsksFirstAndAFailureIsSaid() {
        show(LogSamples.deleting)

        text("Delete this training?").assertIsDisplayed()
        text("Cancel").performClick()
        text("Delete").performClick()
        sent(LogEntryAction.DismissDialog, LogEntryAction.ConfirmDelete)

        state = LogSamples.entry.copy(deleteFailed = true)
        text("The training could not be deleted. Please try again.").assertIsDisplayed()
    }

    @Test
    fun aFailureCanBeTriedAgain() {
        show(LogSamples.entryFailed)

        text("Try again").performClick()
        text("Back").performClick()

        sent(LogEntryAction.Retry, LogEntryAction.Back)
    }
}
