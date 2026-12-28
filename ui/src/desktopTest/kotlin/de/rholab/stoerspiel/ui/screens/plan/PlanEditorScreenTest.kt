// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.editing.PlanField
import de.rholab.stoerspiel.core.editing.PlanFormError
import de.rholab.stoerspiel.ui.samples.PlanEditorSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule

/** The plan editor (SPEC 6.4): the plan as it is, "Save" always in reach, errors with icon and text. */
class PlanEditorScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<PlanEditorAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: PlanEditorUiState, dark: Boolean = false) = rule.setContent {
        StoerspielTheme(dark) {
            Box(Modifier.size(412.dp, 800.dp)) { PlanEditorScreen(state, actions::add) }
        }
    }

    private fun text(value: String, substring: Boolean = false) = rule.onNodeWithText(value, substring = substring)

    @Test
    fun showsTheNameTheEntriesAndTheTotal() {
        show(PlanEditorSamples.existing)

        text("Edit plan").assertIsDisplayed()
        text("Grundlagen 45 min").assertIsDisplayed()
        text("Einspielen").assertIsDisplayed()
        text("Falkenberg").assertIsDisplayed()
        text("10:00").assertIsDisplayed()
        text("Total 31:15 with pauses").assertIsDisplayed()
    }

    @Test
    fun anEntryShowsItsSwitchAndItsPause() {
        show(PlanEditorSamples.existing)

        text("A ⇄ B · + 01:00 pause").assertIsDisplayed()
    }

    @Test
    fun aMissingExerciseIsNamedAndTheTotalIsMarkedPartial() {
        show(PlanEditorSamples.missingExercise)

        text("Exercise missing · plan cannot be started", substring = true).assertIsDisplayed()
        text("At least", substring = true).assertIsDisplayed()
    }

    @Test
    fun anIgnoredPauseIsExplained() {
        show(PlanEditorSamples.ignoredPause)

        text("The pause after the last exercise is not used.").assertIsDisplayed()
    }

    @Test
    fun aNewPlanWithoutEntriesSaysSo() {
        show(PlanEditorSamples.new)

        text("New plan").assertIsDisplayed()
        text("No exercises yet.").assertIsDisplayed()
    }

    @Test
    fun typingTheNameIsReported() {
        show(PlanEditorSamples.new)

        rule.onNode(hasSetTextAction()).performTextInput("Vorhand")

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.NameChanged("Vorhand")), actions)
    }

    @Test
    fun saveStaysInReachAndIsLargeEnough() {
        show(PlanEditorSamples.existing)

        text("Save").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.Save), actions)
    }

    @Test
    fun saveIsOffWhileSaving() {
        show(PlanEditorSamples.existing.copy(saving = true))

        text("Save").assertIsNotEnabled()
    }

    @Test
    fun backIsReported() {
        show(PlanEditorSamples.existing)

        text("Back").performClick()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.Back), actions)
    }

    @Test
    fun errorsStandAtTheirFieldsWithText() {
        show(PlanEditorSamples.errors)

        text("A plan needs at least one exercise.").assertIsDisplayed()
        text("Use 1 to 80 characters.").assertIsDisplayed()
    }

    @Test
    fun aFailedSaveIsExplained() {
        show(PlanEditorSamples.existing.copy(saveFailed = true))

        text("The file could not be saved.").assertIsDisplayed()
    }

    @Test
    fun droppedFieldsAreNamed() {
        show(PlanEditorSamples.existing.copy(droppedFields = listOf("color")))

        text("color", substring = true).assertIsDisplayed()
    }

    @Test
    fun discardingAsksFirst() {
        show(PlanEditorSamples.existing.copy(dirty = true, discardAsked = true))

        text("Discard changes?").assertIsDisplayed()
        text("Your changes to this plan are not saved.").assertIsDisplayed()
        text("Discard").performClick()
        text("Keep editing").performClick()

        assertEquals(listOf(PlanEditorAction.ConfirmDiscard, PlanEditorAction.DismissDialog), actions)
    }

    @Test
    fun aPlanThatIsNotThereSaysSo() {
        show(PlanEditorSamples.missing)

        text("This plan cannot be opened.", substring = true).assertIsDisplayed()
    }

    @Test
    fun alsoShowsInTheDarkTheme() {
        show(PlanEditorSamples.existing, dark = true)

        text("Einspielen").assertIsDisplayed()
    }

    // Adding exercises (7c)

    @Test
    fun theAddButtonOpensThePicker() {
        show(PlanEditorSamples.existing)

        text("Add exercise").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.OpenPicker), actions)
    }

    @Test
    fun thePickerShowsTheExercisesAndReportsAChoice() {
        show(PlanEditorSamples.picking)

        text("Add exercises").assertIsDisplayed()
        text("Block VH/RH").performClick()
        text("Add 1 exercise").performClick()

        assertEquals(
            listOf(PlanEditorAction.PickExercise("block"), PlanEditorAction.AddPicked),
            actions,
        )
    }

    @Test
    fun withoutAChoiceNothingCanBeAdded() {
        val picker = requireNotNull(PlanEditorSamples.picking.picker)
        show(PlanEditorSamples.picking.copy(picker = picker.copy(chosen = 0)))

        rule.onNode(hasText("Add exercises") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun searchingInThePickerIsReported() {
        show(PlanEditorSamples.picking)

        rule.onNodeWithContentDescription("Search exercises").performTextInput("Block")

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.PickerSearch("Block")), actions)
    }

    @Test
    fun thePageUnderThePickerIsOutOfReach() {
        show(PlanEditorSamples.picking)

        text("Save").assertDoesNotExist()
    }

    // Sorting and the sheet of an entry (7d)

    @Test
    fun aTapOnAnEntryOpensItsSheet() {
        show(PlanEditorSamples.existing)

        text("Falkenberg").performClick()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.OpenEntry(1)), actions)
    }

    @Test
    fun draggingTheHandleMovesTheEntry() {
        show(PlanEditorSamples.existing)

        rule.onNodeWithTag("plan-entry-handle-1", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -10f)) }
            up()
        }
        rule.waitForIdle()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.MoveEntry(1, 0)), actions)
    }

    @Test
    fun screenReadersMoveAnEntryWithActions() {
        show(PlanEditorSamples.existing)

        val node = rule.onNodeWithText("Falkenberg").fetchSemanticsNode()
        val custom = node.config[SemanticsActions.CustomActions]

        assertEquals(listOf("Move up", "Move down"), custom.map { it.label })
        rule.runOnIdle { custom.last().action() }
        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.MoveEntry(1, 2)), actions)
    }

    @Test
    fun theSheetShowsTheValuesAndReportsChanges() {
        show(PlanEditorSamples.entrySheet)

        text("ENTRY 2 OF 3").assertIsDisplayed()
        text("07:30").assertIsDisplayed()
        rule.onNodeWithContentDescription("More time").performClick()
        text("Player switch").performClick()
        rule.onNodeWithContentDescription("Longer pause").performScrollTo().performClick()
        text("Apply").performScrollTo().performClick()

        rule.waitForIdle()
        assertEquals(
            listOf(
                PlanEditorAction.EntryStep(30),
                PlanEditorAction.EntrySwitch(false),
                PlanEditorAction.PauseStep(30),
                PlanEditorAction.ApplyEntry,
            ),
            actions.filter { it != PlanEditorAction.CloseEntry },
        )
    }

    @Test
    fun theBinBesideTheHandleRemovesTheEntry() {
        show(PlanEditorSamples.existing)

        rule.onNodeWithContentDescription("Remove Falkenberg from plan").assertWidthIsAtLeast(48.dp).performClick()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.DeleteEntry(1)), actions)
    }

    @Test
    fun withLargeTypeTheBinMovesBelowTheName() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme { PlanEditorScreen(PlanEditorSamples.existing, onAction = {}) }
            }
        }

        val name = rule.onNodeWithText("Falkenberg").performScrollTo().fetchSemanticsNode()
        val bin = rule.onNodeWithContentDescription("Remove Falkenberg from plan").fetchSemanticsNode()

        assertTrue(bin.boundsInRoot.center.y > rule.onNodeWithText("Falkenberg", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.bottom, "bin beside ${name.id}")
    }

    /** On a phone the words of the heading would be broken apart beside "Back". */
    @Test
    fun withLargeTypeTheHeadingStandsBelowBack() {
        Locale.setDefault(Locale.GERMAN)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme {
                    Box(Modifier.requiredWidth(360.dp)) {
                        PlanEditorScreen(PlanEditorSamples.existing, onAction = {})
                    }
                }
            }
        }

        val back = rule.onNodeWithText("Zurück").fetchSemanticsNode().boundsInRoot
        val heading = rule.onNodeWithText("Plan bearbeiten").fetchSemanticsNode().boundsInRoot

        assertTrue(heading.top >= back.bottom, "heading $heading beside back $back")
    }

    @Test
    fun withLargeTypeNoWordOfTheGermanHeadingIsBroken() {
        Locale.setDefault(Locale.GERMAN)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme { Box(Modifier.size(412.dp, 800.dp)) { PlanEditorScreen(PlanEditorSamples.existing) {} } }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Plan bearbeiten")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val words = layout.layoutInput.text.text
        val broken = (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }
            .filter { !words[it - 1].isWhitespace() && !words[it].isWhitespace() }

        assertEquals(emptyList(), broken)
    }

    @Test
    fun withLargeTypeTheTotalStandsBelowTheNumberOfEntries() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme { Box(Modifier.size(412.dp, 800.dp)) { PlanEditorScreen(PlanEditorSamples.existing) {} } }
            }
        }

        val count = rule.onNodeWithText("Exercises: ", substring = true).fetchSemanticsNode().boundsInRoot
        val total = rule.onNodeWithText("Total ", substring = true).fetchSemanticsNode().boundsInRoot

        assertTrue(total.top >= count.bottom, "total $total beside count $count")
    }

    @Test
    fun theSheetCanRemoveTheEntry() {
        show(PlanEditorSamples.entrySheet)

        text("Remove from plan").performScrollTo().performClick()

        rule.waitForIdle()
        assertEquals(PlanEditorAction.RemoveEntry, actions.first())
    }

    @Test
    fun afterAnEntryIsGoneTheLastPlaceIsStillTheEndOfTheList() {
        var state by mutableStateOf(PlanEditorSamples.existing)
        rule.setContent {
            StoerspielTheme {
                Box(Modifier.size(412.dp, 800.dp)) { PlanEditorScreen(state, actions::add) }
            }
        }
        rule.waitForIdle()
        state = state.copy(entries = state.entries.take(2))
        rule.waitForIdle()

        rule.onNodeWithTag("plan-entry-handle-0", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(30) { moveBy(Offset(0f, 10f)) }
            up()
        }
        rule.waitForIdle()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.MoveEntry(0, 1)), actions)
    }

    // SPEC 6.4: deleting is in the list of plans.
    @Test
    fun theEditorOffersNoDelete() {
        show(PlanEditorSamples.existing)

        text("Delete plan").assertDoesNotExist()
    }

    @Test
    fun aLongPressAndDragMovesTheEntryWithoutOpeningIt() {
        show(PlanEditorSamples.existing)

        text("Falkenberg").performTouchInput {
            down(center)
            advanceEventTime(1000)
            repeat(10) { moveBy(Offset(0f, -10f)) }
            up()
        }
        rule.waitForIdle()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.MoveEntry(1, 0)), actions)
    }

    @Test
    fun theFirstEntryCannotBeMovedUpNorTheLastDown() {
        show(PlanEditorSamples.existing)

        fun actionsOf(name: String) =
            rule.onNodeWithText(name).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }

        assertEquals(listOf("Move down"), actionsOf("Einspielen"))
        assertEquals(listOf("Move up"), actionsOf("Schupf – Topspin"))
    }

    @Test
    fun draggingToTheEdgeScrollsAlong() {
        val rows = List(30) { PlanEditorSamples.existing.entries[1].copy(number = it + 1, title = "Entry ${it + 1}") }
        show(PlanEditorSamples.existing.copy(entries = rows))
        rule.mainClock.autoAdvance = false
        val handle = rule.onNodeWithTag("plan-entry-handle-0", useUnmergedTree = true)

        handle.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 70f)) }
        }
        rule.mainClock.advanceTimeBy(3000)
        handle.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)

        // Further than the finger alone could have carried it: 700 px are about ten rows.
        val move = actions.single() as PlanEditorAction.MoveEntry
        assertTrue(move.to > 15, "moved to ${move.to}")
    }

    private fun handleCentre(index: Int) =
        rule.onNodeWithTag("plan-entry-handle-$index", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center

    private fun topOf(value: String) = text(value).fetchSemanticsNode().positionInRoot.y

    // The wheel stands for every scroll by the user: it goes through the same switch as a swipe.
    private fun wheel() = rule.onRoot().performMouseInput {
        moveTo(Offset(100f, 500f))
        scroll(300f)
    }

    @Test
    fun thePageScrollsWhenNothingIsDragged() {
        val rows = List(30) { PlanEditorSamples.existing.entries[1].copy(number = it + 1, title = "Entry ${it + 1}") }
        show(PlanEditorSamples.existing.copy(entries = rows))
        val before = topOf("Entry 1")

        wheel()
        rule.waitForIdle()

        assertTrue(topOf("Entry 1") < before)
    }

    @Test
    fun thePageCannotBeScrolledWhileAnEntryIsDragged() {
        val rows = List(30) { PlanEditorSamples.existing.entries[1].copy(number = it + 1, title = "Entry ${it + 1}") }
        show(PlanEditorSamples.existing.copy(entries = rows))
        val before = topOf("Entry 1")
        // While an entry is held the app asks for every frame, so the test never becomes idle by itself.
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag("plan-entry-handle-1", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, 15f)) }
        }
        rule.mainClock.advanceTimeBy(100)
        wheel()
        rule.mainClock.advanceTimeBy(500)

        assertEquals(before, topOf("Entry 1"))
    }

    @Test
    fun grabbingAnEntryAtTheEdgeAndPullingAwayDoesNotScroll() {
        val rows = List(30) { PlanEditorSamples.existing.entries[1].copy(number = it + 1, title = "Entry ${it + 1}") }
        show(PlanEditorSamples.existing.copy(entries = rows))
        // The last handle that is fully in view lies within the zone that scrolls.
        val save = text("Save").fetchSemanticsNode().boundsInRoot.top
        val low = (0 until 30).last { handleCentre(it).y in 1f..save - 40f }
        val before = topOf("Entry 1")
        rule.mainClock.autoAdvance = false
        val handle = rule.onNodeWithTag("plan-entry-handle-$low", useUnmergedTree = true)

        handle.performTouchInput {
            down(center)
            // Just far enough to pick the entry up.
            moveBy(Offset(0f, -20f))
            moveBy(Offset(0f, -2f))
        }
        rule.mainClock.advanceTimeBy(1000)

        assertEquals(before, topOf("Entry 1"))
        handle.performTouchInput { up() }
    }

    /** The sheet is closed first: it would lie over the editor of the exercise. */
    @Test
    fun theSheetOfAnEntryLeadsToItsExercise() {
        show(PlanEditorSamples.entrySheet)

        // Only the pencil, on the line of the heading.
        val pencil = rule.onNodeWithContentDescription("Edit exercise")
        val heading = rule.onAllNodesWithText("Falkenberg", useUnmergedTree = true).fetchSemanticsNodes().last()
            .boundsInRoot
        assertTrue(pencil.fetchSemanticsNode().boundsInRoot.center.y in heading.top..heading.bottom)
        pencil.performClick()
        rule.waitForIdle()

        assertEquals(listOf(PlanEditorAction.OpenExercise("falkenberg"), PlanEditorAction.CloseEntry), actions)
    }

    @Test
    fun holdingTheHandleBeforeDraggingMovesTheEntryToo() {
        show(PlanEditorSamples.existing)

        rule.onNodeWithTag("plan-entry-handle-0", useUnmergedTree = true).performTouchInput {
            down(center)
            advanceEventTime(1000)
            move()
            repeat(10) { moveBy(Offset(0f, 10f)) }
            up()
        }
        rule.waitForIdle()

        assertEquals(listOf<PlanEditorAction>(PlanEditorAction.MoveEntry(0, 1)), actions)
    }

    @Test
    fun aDroppedEntryStaysWhereItWasDroppedBeforeTheNewStateArrives() {
        // The state does not change here, as in the moment before the view model answers.
        show(PlanEditorSamples.existing)

        rule.onNodeWithTag("plan-entry-handle-1", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -10f)) }
            up()
        }
        rule.waitForIdle()

        val moved = text("Falkenberg").fetchSemanticsNode().boundsInRoot.top
        val passed = text("Einspielen").fetchSemanticsNode().boundsInRoot.top
        assertTrue(moved < passed, "Falkenberg at $moved, Einspielen at $passed")
    }

    @Test
    fun aRefusedSaveShowsItsMessage() {
        var state by mutableStateOf(PlanEditorSamples.existing)
        rule.setContent {
            StoerspielTheme(false) {
                Box(Modifier.size(412.dp, 500.dp)) { PlanEditorScreen(state, actions::add) }
            }
        }
        rule.waitForIdle()

        state = state.copy(errors = listOf(PlanFormError(PlanField.ID, "id.taken")), refused = 1)
        rule.waitForIdle()

        text("already used", substring = true).assertIsDisplayed()
    }

    /** design-projekt.md: only headings are bold. */
    @Test
    fun theTimesInTheSheetOfAnEntryAreNotBold() {
        show(PlanEditorSamples.entrySheet)

        assertEquals(FontWeight(400), weightOf("07:30"))
        // The pause has none: its counter says "None", as the pause setting does elsewhere on the page.
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasTextExactly("None") and hasClickAction())
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(FontWeight(400), layouts.single().layoutInput.style.fontWeight)
    }

    /** The value of the exercise is taken again by setting it; there is no button of its own for that. */
    @Test
    fun theSheetOfAChangedEntryHasNoResetButton() {
        show(PlanEditorSamples.entrySheet)

        rule.onNodeWithText("Reset to default").assertDoesNotExist()
    }

    private fun weightOf(value: String): FontWeight? {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(value, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.fontWeight
    }

    /** SPEC 4.5, 6.4: one switch per player, if the exercise has a drawing. */
    @Test
    fun theEntryOfADrawnExerciseAsksForLeftHanders() {
        val sheet = PlanEditorSamples.entrySheet
        show(sheet.copy(entrySheet = sheet.entrySheet!!.copy(leftHanded = Handedness(leftB = true))))

        rule.onNodeWithText("Player A is left-handed").performScrollTo().performClick()

        assertEquals(PlanEditorAction.EntryLeftHanded(Handedness(leftA = true, leftB = true)), actions.last())
    }

    /** A stepper at its limit is faint and does nothing (design system, Stepper). */
    @Test
    fun theSteppersOfAnEntryStopAtAnHour() {
        val sheet = PlanEditorSamples.entrySheet
        show(sheet.copy(entrySheet = sheet.entrySheet!!.copy(duration = "60:00", pause = "60:00")))

        rule.onNodeWithContentDescription("More time").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Longer pause").assertIsNotEnabled()
    }
}
