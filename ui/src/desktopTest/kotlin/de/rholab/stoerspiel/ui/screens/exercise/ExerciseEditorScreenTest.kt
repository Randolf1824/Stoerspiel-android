// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.exercise

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.editing.ExerciseField
import de.rholab.stoerspiel.core.editing.FormError
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.samples.ExerciseEditorSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The exercise editor (SPEC 6.2). For older players too (the design system): few elements, every touch target at least 48 dp,
 * one choice at a time in a window, "Save" always in reach, errors with icon and text and not in red.
 */
class ExerciseEditorScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<ExerciseEditorAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    // The size of a Pixel 7a, so that "in reach" means something.
    private fun show(state: ExerciseEditorUiState, dark: Boolean = false) = rule.setContent {
        StoerspielTheme(dark) {
            androidx.compose.foundation.layout.Box(Modifier.size(412.dp, 800.dp)) {
                ExerciseEditorScreen(state, actions::add)
            }
        }
    }

    private fun text(value: String, substring: Boolean = false, ignoreCase: Boolean = false) =
        rule.onNodeWithText(value, substring = substring, ignoreCase = ignoreCase)

    private fun inputs() = rule.onAllNodes(hasSetTextAction())

    // A choice in a sheet takes effect once the sheet has slid out.
    private fun reported(vararg expected: ExerciseEditorAction) {
        rule.waitForIdle()
        assertEquals<List<ExerciseEditorAction>>(expected.toList(), actions)
    }

    // What is on the page

    @Test
    fun aNewExerciseShowsTheChoicesAsRowsWithTheirValues() {
        show(ExerciseEditorSamples.new)

        text("New exercise").assertIsDisplayed()
        // Only the name is typed on the page itself.
        inputs().assertCountEquals(1)
        text("Please choose").assertIsDisplayed()
        // Nothing chosen means: suitable for all (SPEC 4.3).
        text("Rubber").performScrollTo()
        rule.onAllNodesWithText("All").assertCountEquals(2)
        text("Not given").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anExistingExerciseShowsItsValues() {
        show(ExerciseEditorSamples.existing)

        text("Edit exercise").assertIsDisplayed()
        text("Footwork").assertIsDisplayed()
        text("05:00").assertIsDisplayed()
        text("Attacker").performScrollTo().assertIsDisplayed()
        text("Inverted").performScrollTo().assertIsDisplayed()
        text("German").performScrollTo().assertIsDisplayed()
        text("Klassische Beinarbeitsübung.").performScrollTo().assertIsDisplayed()
        // The id is shown, but cannot be changed (SPEC 6.2).
        text("falkenberg").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Change").assertDoesNotExist()
    }

    // SPEC 6.6: the code holds the saved exercise.
    @Test
    fun aSavedExerciseCanBeShared() {
        show(ExerciseEditorSamples.existing)

        text("As QR code or file").performScrollTo().performClick()
        reported(ExerciseEditorAction.Share)
    }

    @Test
    fun whatIsNotSavedCannotBeShared() {
        show(ExerciseEditorSamples.existing.copy(dirty = true))

        text("As QR code or file").assertDoesNotExist()
    }

    @Test
    fun saveStaysInReachWithoutScrolling() {
        show(ExerciseEditorSamples.existing)

        text("Save").assertIsDisplayed()
    }

    @Test
    fun everyRowIsAtLeastAsTallAsATouchTarget() {
        show(ExerciseEditorSamples.existing)

        // The whole row can be tapped, so the row is what counts.
        for (label in listOf("Category", "Play style", "Rubber", "Language", "Description")) {
            text(label).performScrollTo().assertHeightIsAtLeast(56.dp)
        }
        rule.onNodeWithContentDescription("Less time").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("More time").assertHeightIsAtLeast(48.dp)
    }

    // design-projekt.md: the tick alone marks the choice.
    @Test
    fun theChosenRowInASheetIsNotBold() {
        show(ExerciseEditorSamples.new)

        text("Play style").performClick()
        text("Defender").performClick()

        fun weightOf(value: String): FontWeight? {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(value, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.fontWeight
        }
        assertEquals(weightOf("All-rounder"), weightOf("Defender"))
    }

    @Test
    fun theDurationIsNotBold() {
        show(ExerciseEditorSamples.existing)

        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("05:00", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(FontWeight(400), layouts.single().layoutInput.style.fontWeight)
    }

    // Choices

    @Test
    fun theCategoryIsChosenInAWindowAndItCloses() {
        show(ExerciseEditorSamples.new)

        text("Category").performClick()
        for (name in listOf("Warm-up", "Footwork", "Technique", "Serve/Return")) text(name).assertIsDisplayed()
        text("Footwork").performClick()

        reported(ExerciseEditorAction.CategoryChosen(Category.FOOTWORK))
        rule.onNodeWithText("Technique").assertDoesNotExist()
    }

    @Test
    fun playStylesAndRubbersAreMultipleChoiceAndStayOpenUntilDone() {
        show(ExerciseEditorSamples.new)

        text("Play style").performScrollTo().performClick()
        text("Defender").performClick()
        text("All-rounder").performClick()
        text("Done").performClick()
        rule.onNodeWithText("Defender").assertDoesNotExist()

        text("Rubber").performScrollTo().performClick()
        text("Anti-spin").performClick()
        text("Done").performClick()

        reported(
            ExerciseEditorAction.TogglePlayStyle(PlayStyle.DEFENDER),
            ExerciseEditorAction.TogglePlayStyle(PlayStyle.ALLROUNDER),
            ExerciseEditorAction.ToggleRubber(Rubber.ANTI),
        )
    }

    @Test
    fun theLanguageCanBeChosenOrRemoved() {
        show(ExerciseEditorSamples.existing)

        text("Language").performScrollTo().performClick()
        text("English").performClick()
        text("Language").performScrollTo().performClick()
        text("Not given").performClick()

        reported(ExerciseEditorAction.LanguageChosen(Language.EN), ExerciseEditorAction.LanguageChosen(null))
    }

    // Typing

    @Test
    fun theNameIsTypedOnThePage() {
        show(ExerciseEditorSamples.new)

        rule.onNode(hasSetTextAction()).performTextInput("Falkenberg")

        reported(ExerciseEditorAction.NameChanged("Falkenberg"))
    }

    @Test
    fun theDescriptionIsWrittenInAWindow() {
        show(ExerciseEditorSamples.new)

        text("Description").performScrollTo().performClick()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextInput("Schnell spielen")
        text("Done").performClick()

        reported(ExerciseEditorAction.DescriptionChanged("Schnell spielen"))
    }

    @Test
    fun cancellingTheDescriptionChangesNothing() {
        show(ExerciseEditorSamples.existing)

        text("Description").performScrollTo().performClick()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextInput("x")
        text("Cancel").performClick()

        reported()
    }

    @Test
    fun aNewIdCanBeChanged() {
        show(ExerciseEditorSamples.new.copy(form = ExerciseEditorSamples.new.form.copy(id = "falkenberg-2")))

        text("Change").performScrollTo().performClick()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextClearance()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextInput("mein-id")
        text("Done").performClick()

        reported(ExerciseEditorAction.IdChanged("mein-id"))
    }

    // Duration

    @Test
    fun theDurationIsShownAsMinutesAndSecondsAndSteppedWithButtons() {
        show(ExerciseEditorSamples.existing)

        rule.onNodeWithContentDescription("More time").performClick()
        rule.onNodeWithContentDescription("Less time").performClick()

        reported(ExerciseEditorAction.StepDuration(30), ExerciseEditorAction.StepDuration(-30))
    }

    @Test
    fun theDurationCanAlsoBeTyped() {
        show(ExerciseEditorSamples.existing)

        text("05:00").performClick()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextClearance()
        rule.onNodeWithTag(DIALOG_FIELD_TAG).performTextInput("1:30")
        text("Done").performClick()

        reported(ExerciseEditorAction.DurationChanged("1:30"))
    }

    @Test
    fun aDurationThatIsNotATimeIsShownAsTyped() {
        show(ExerciseEditorSamples.errors)

        text("abc").assertIsDisplayed()
    }

    // Errors, notices, dialogs

    @Test
    fun savingAndGoingBackAreReported() {
        show(ExerciseEditorSamples.existing)

        text("Save").performClick()
        text("Back").performClick()

        reported(ExerciseEditorAction.Save, ExerciseEditorAction.Back)
    }

    @Test
    fun showsEveryErrorAtItsRowWithText() {
        show(
            ExerciseEditorSamples.new.copy(
                errors = listOf(
                    FormError(ExerciseField.NAME, "string.length", mapOf("min" to "1", "max" to "80")),
                    FormError(ExerciseField.ID, "id.taken"),
                    FormError(ExerciseField.CATEGORY, "schema.missing_field"),
                    FormError(ExerciseField.DURATION, "duration.out_of_range", mapOf("min" to "5s", "max" to "60m")),
                    FormError(ExerciseField.DESCRIPTION, "security.control_char"),
                    FormError(ExerciseField.FILE, "security.too_large", mapOf("limit" to "65536")),
                ),
            ),
        )

        text("Use 1 to 80 characters.").performScrollTo().assertIsDisplayed()
        text("This ID is already used by another file.").performScrollTo().assertIsDisplayed()
        text("Choose a category.").performScrollTo().assertIsDisplayed()
        text("The time must be between 5s and 60m.").performScrollTo().assertIsDisplayed()
        text("Contains characters that are not allowed.").performScrollTo().assertIsDisplayed()
        text("The file would be larger than 64 KB.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anErrorWithoutATextStillSaysSomething() {
        show(ExerciseEditorSamples.new.copy(errors = listOf(FormError(ExerciseField.FILE, "arrow.strange"))))

        text("This is not valid (arrow.strange).").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun warnsThatSavingDropsUnknownFields() {
        show(ExerciseEditorSamples.existing.copy(droppedFields = listOf("color", "weird_\\u0007")))

        text("The file contains fields this app does not know. Saving removes them: color, weird_\\u0007")
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun reportsAFileThatCouldNotBeWritten() {
        show(ExerciseEditorSamples.existing.copy(saveFailed = true))

        text("The file could not be saved.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun savingIsNotPossibleWhileSaving() {
        show(ExerciseEditorSamples.existing.copy(saving = true))

        text("Save").assertIsNotEnabled()
    }

    @Test
    fun asksBeforeDiscardingChanges() {
        show(ExerciseEditorSamples.existing.copy(dirty = true, discardAsked = true))

        text("Discard changes?").assertIsDisplayed()
        text("Keep editing").performClick()
        text("Discard").performClick()

        reported(ExerciseEditorAction.DismissDialog, ExerciseEditorAction.ConfirmDiscard)
    }

    @Test
    fun saysThatAnExerciseCannotBeOpened() {
        show(ExerciseEditorUiState(EditorStatus.MISSING, isNew = false))

        text("This exercise cannot be opened. It may have been deleted or changed.").assertIsDisplayed()
        text("Back").performClick()
        reported(ExerciseEditorAction.Back)
    }

    @Test
    fun hasGermanTextsAndWorksInDarkMode() {
        Locale.setDefault(Locale.GERMANY)
        show(ExerciseEditorSamples.existing, dark = true)

        text("Übung bearbeiten").assertIsDisplayed()
        text("Speichern").assertIsDisplayed()
        text("Weitere Angaben").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theHeadingKeepsItsDistanceFromTheTop() {
        show(ExerciseEditorSamples.new)

        val top = text("New exercise").fetchSemanticsNode().positionInRoot.y
        assertTrue(top >= 24f, "heading at $top")
    }

    @Test
    fun theBackButtonIsAtTheTopRightAndBigEnough() {
        show(ExerciseEditorSamples.new)

        text("Back").assertHeightIsAtLeast(48.dp)
        val back = text("Back").fetchSemanticsNode().boundsInRoot
        val heading = text("New exercise").fetchSemanticsNode().boundsInRoot
        assertTrue(back.left > 412f / 2, "back at ${back.left}")
        assertTrue(back.right <= 412f, "back ends at ${back.right}")
        // On the line of the heading, not above it.
        assertTrue(back.top < heading.bottom && back.bottom > heading.top, "back $back, heading $heading")
    }

    /** The player switch is set in the plan, copying and deleting are done in the list (SPEC 6.1, 6.2). */
    @Test
    fun hasNoPlayerSwitchAndNoCopyOrDelete() {
        show(ExerciseEditorSamples.existing)

        text("Player switch").assertDoesNotExist()
        text("Duplicate").assertDoesNotExist()
        text("Delete exercise").assertDoesNotExist()
    }


    /** The id stands at the end of the form, far below what is in view. */
    @Test
    fun aRefusedSaveShowsItsMessage() {
        var state by mutableStateOf(ExerciseEditorSamples.existing)
        rule.setContent {
            StoerspielTheme(false) {
                androidx.compose.foundation.layout.Box(Modifier.size(412.dp, 600.dp)) {
                    ExerciseEditorScreen(state, actions::add)
                }
            }
        }
        rule.waitForIdle()

        state = state.copy(errors = listOf(FormError(ExerciseField.ID, "id.taken")), refused = 1)
        rule.waitForIdle()
        text("already used", substring = true).assertIsDisplayed()

        // Scrolled away again: the next refused save brings it back.
        text("Name", ignoreCase = true).performScrollTo()
        state = state.copy(refused = 2)
        rule.waitForIdle()
        text("already used", substring = true).assertIsDisplayed()
    }

    @Test
    fun theDiagramRowOpensTheBuilder() {
        show(ExerciseEditorSamples.existing)

        text("Diagram").performScrollTo().performClick()

        reported(ExerciseEditorAction.OpenDiagram)
    }
}
