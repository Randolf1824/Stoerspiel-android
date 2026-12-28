// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.diagram.DIAGRAM_VIEW
import de.rholab.stoerspiel.ui.samples.LibrarySamples
import de.rholab.stoerspiel.ui.screens.library.LibraryFailure
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule

class LibraryScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<LibraryAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: LibraryUiState) = rule.setContent { LibraryScreen(state, actions::add) }

    private fun text(value: String) = rule.onNodeWithText(value)

    private val exercises = LibrarySamples.exercises
    private val plans = LibrarySamples.plans

    private var keyboard by mutableStateOf(false)

    private fun showAt(width: Int, height: Int, fontScale: Float = 1f) = rule.setContent {
        val window = object : WindowInfo {
            override val isWindowFocused = true
            override val containerSize = IntSize(width, height)
        }
        val many = exercises.copy(exercises = (1..30).map {
            exercises.exercises[0].copy(id = "e$it", name = "Exercise $it")
        })
        CompositionLocalProvider(LocalWindowInfo provides window, LocalDensity provides Density(1f, fontScale)) {
            Box(Modifier.requiredSize(width.dp, height.dp)) { LibraryScreen(many, keyboard, actions::add) }
        }
    }

    private fun top(value: String) = text(value).fetchSemanticsNode().boundsInRoot.top

    private fun bottom(value: String) = text(value).fetchSemanticsNode().boundsInRoot.bottom

    /** SPEC 6.1: a phone held across is too low for a header that stays; it would hide the list. */
    @Test
    fun inALowWindowTheSearchScrollsWithTheList() {
        showAt(900, 411)

        // Heading and tabs share one line.
        assertTrue(top("Exercises") < bottom("Library") && top("Library") < bottom("Exercises"))
        text("Exercise 1").assertIsDisplayed()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(1)

        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(15)

        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        text("Exercises").assertIsDisplayed()
    }

    private fun assertAllOfTheHeader() {
        for (label in listOf("Exercises", "Plans")) {
            val layouts = mutableListOf<TextLayoutResult>()
            text(label).assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                it(layouts)
            }
            assertEquals(1, layouts.single().lineCount, "$label is broken")
            assertEquals(label.length, layouts.single().getLineEnd(0, visibleEnd = true), "$label is cut")
            assertFalse(layouts.single().didOverflowHeight, "$label is cut off below")
        }
        rule.onNodeWithContentDescription("Receive").assertIsDisplayed()
        rule.onNodeWithContentDescription("New exercise").assertIsDisplayed()
    }

    @Test
    fun inALowWindowAcrossEverythingFitsWithLargeType() {
        showAt(900, 411, fontScale = 2f)

        assertAllOfTheHeader()
    }

    /** Half of a split screen is low and narrow: there is no room for one line. */
    @Test
    fun inALowNarrowWindowTheTabsKeepTheirLine() = assertTabsBelowTheHeading(1f)

    @Test
    fun inALowNarrowWindowTheTabsKeepTheirLineWithLargeType() = assertTabsBelowTheHeading(2f)

    private fun assertTabsBelowTheHeading(fontScale: Float) {
        showAt(412, 400, fontScale)

        assertTrue(top("Exercises") >= bottom("Library"))
        assertAllOfTheHeader()
    }

    private fun searchTop() = rule.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.top

    /** A phone held across leaves a strip above the keyboard; the search field has to be in it (SPEC 6.1). */
    @Test
    fun inALowWindowTheHeadingMakesRoomForTheKeyboard() {
        showAt(914, 411)
        rule.onNode(hasSetTextAction()).performClick().performTextInput("Ex")

        keyboard = true

        text("Library").assertDoesNotExist()
        text("Plans").assertDoesNotExist()
        // The keyboard of a Pixel 7a held across starts about 135 dp from the top, below a status bar of 30 dp.
        assertTrue(searchTop() + 48 <= 105, "search field ends at ${searchTop() + 48}")
        // It is still the same field: what is typed goes on into it.
        rule.onNode(isFocused()).assert(hasSetTextAction())

        keyboard = false

        text("Library").assertIsDisplayed()
    }

    @Test
    fun inAHighWindowTheHeadingStaysWithTheKeyboard() {
        keyboard = true
        showAt(412, 700)

        text("Library").assertIsDisplayed()
        text("Plans").assertIsDisplayed()
    }

    @Test
    fun inAHighWindowTheSearchStays() {
        showAt(412, 700)

        assertTrue(top("Exercises") >= bottom("Library"))
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(15)

        rule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    /** The list of the other tab is out of sight, for a keyboard as well. */
    @Test
    fun focusStaysOnTheShownList() {
        lateinit var focus: FocusManager
        rule.setContent {
            focus = LocalFocusManager.current
            LibraryScreen(exercises, actions::add)
        }

        repeat(40) {
            rule.runOnIdle { focus.moveFocus(FocusDirection.Next) }
            rule.onAllNodes(isFocused()).assertCountEquals(1)
        }
    }

    @Test
    fun listsExercisesWithCategoryAndDuration() {
        show(exercises)

        text("Falkenberg").assertIsDisplayed()
        text("Footwork · 08:00").assertIsDisplayed()
    }

    /** SPEC 6.1: the list shows a small drawing of each exercise, an empty table where there is none. */
    @Test
    fun everyExerciseShowsItsDrawing() {
        val drawn = Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100))))
        show(exercises.copy(exercises = listOf(exercises.exercises[0].copy(diagram = drawn), exercises.exercises[2])))

        rule.onNodeWithContentDescription("Diagram, arrows: 1", useUnmergedTree = true).assertIsDisplayed()
        // The empty table is drawn too, but a screen reader has nothing to hear about it.
        rule.onAllNodesWithTag(DIAGRAM_VIEW, useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithContentDescription("Diagram, arrows: 0", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theOtherTabIsRequested() {
        show(exercises)

        text("Plans").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.SelectTab(LibraryTab.PLANS)), actions)
    }

    @Test
    fun listsPlansAndSaysWhenExercisesAreMissing() {
        show(plans)

        text("Grundlagen 45 min").assertIsDisplayed()
        text("Exercises: 6").assertIsDisplayed()
        text("Missing exercises: 2").assertIsDisplayed()
    }

    @Test
    fun showsBrokenFilesWithThePlaceOfTheError() {
        show(exercises)

        text("kaputt.json").assertIsDisplayed()
        text("Line 6, column 15 · duration · duration.out_of_range").assertIsDisplayed()
        text("Further errors: 2").assertIsDisplayed()
        text("gesperrt.json").assertIsDisplayed()
        text("The file cannot be read.").assertIsDisplayed()
    }

    @Test
    fun usesTheGermanTexts() {
        Locale.setDefault(Locale.GERMANY)

        show(exercises)

        text("Übungen").assertIsDisplayed()
        text("Beinarbeit · 08:00").assertIsDisplayed()
        text("Zeile 6, Spalte 15 · duration · duration.out_of_range").assertIsDisplayed()
    }

    @Test
    fun passesOnTheSearchText() {
        show(exercises)

        rule.onNode(hasSetTextAction()).performTextInput("falk")

        assertEquals(listOf<LibraryAction>(LibraryAction.Search("falk")), actions)
    }

    @Test
    fun offersTheFiltersAndSortOrders() {
        show(exercises.copy(filtersOpen = true))

        text("Serve/Return").performScrollTo().performClick()
        text("Defender").performScrollTo().performClick()
        text("Long pips").performScrollTo().performClick()
        text("Changed").performScrollTo().performClick()

        assertEquals(
            listOf(
                LibraryAction.ToggleCategory(Category.SERVE_RETURN),
                LibraryAction.TogglePlayStyle(PlayStyle.DEFENDER),
                LibraryAction.ToggleRubber(Rubber.LONG_PIPS),
                LibraryAction.SortBy(LibrarySort.MODIFIED),
            ),
            actions,
        )
    }

    @Test
    fun opensTheFilters() {
        show(exercises)
        text("Defender").assertDoesNotExist()

        rule.onNodeWithContentDescription("Filter").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ToggleFilters), actions)
    }

    @Test
    fun tellsAnEmptyFolderFromASearchWithoutResult() {
        show(LibrarySamples.empty)

        text("No exercises yet.").assertIsDisplayed()
    }

    @Test
    fun saysWhenNothingMatches() {
        show(LibrarySamples.empty.copy(query = "xyz"))

        text("Nothing matches.").assertIsDisplayed()
    }

    @Test
    fun saysWhenTheFolderCannotBeRead() {
        show(LibraryUiState(LibraryStatus.FAILED))

        text("The data folder cannot be read.").assertIsDisplayed()
    }

    /** design-projekt.md `page-top`: the tabs keep their distance from the status bar. The test window has no insets. */
    @Test
    fun theTabsKeepADistanceFromTheTop() {
        show(exercises)

        val top = text("Exercises").fetchSemanticsNode().positionInRoot.y
        assertTrue(top >= 24f, "tabs at $top")
    }

    @Test
    fun tappingAnExerciseOpensIt() {
        show(exercises)

        text("Falkenberg").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.OpenExercise("falkenberg")), actions)
    }

    @Test
    fun offersANewExerciseOnTheExerciseTabOnly() {
        show(exercises)
        rule.onNodeWithContentDescription("New exercise").performClick()
        assertEquals(listOf<LibraryAction>(LibraryAction.NewExercise), actions)
    }

    @Test
    fun hasNoNewExerciseButtonOnThePlanTab() {
        show(plans)

        rule.onNodeWithContentDescription("New exercise").assertDoesNotExist()
        rule.onNodeWithContentDescription("New plan").assertIsDisplayed()
    }

    /** Design system, library: the heading with the "+" beside it, the tabs below. */
    @Test
    fun theHeadingStandsAboveTheTabsWithTheNewButtonBesideIt() {
        show(exercises)

        val heading = text("Library").fetchSemanticsNode().boundsInRoot
        val tabs = text("Exercises").fetchSemanticsNode().boundsInRoot
        val plus = rule.onNodeWithContentDescription("New exercise").fetchSemanticsNode().boundsInRoot
        assertTrue(heading.top >= 24f, "page-top: heading at ${heading.top}")
        assertTrue(heading.bottom <= tabs.top, "the heading is above the tabs")
        assertTrue(plus.left > heading.left && plus.height >= 48f, "the button is beside the heading, 48 dp")
    }

    @Test
    fun showsHowManyEntriesThereAreAndTheOrder() {
        show(exercises)

        text("${exercises.exercises.size} exercises").assertIsDisplayed()
        text("Name").assertIsDisplayed()
    }

    @Test
    fun theChosenFiltersStandAboveTheListAndCanBeRemoved() {
        show(exercises.copy(playStyles = setOf(PlayStyle.DEFENDER)))

        rule.onNodeWithContentDescription("Remove filter").performClick()
        text("Clear all").performClick()

        assertEquals(
            listOf(LibraryAction.TogglePlayStyle(PlayStyle.DEFENDER), LibraryAction.ClearFilters),
            actions,
        )
    }

    @Test
    fun theFilterSheetSaysHowManyExercisesItShows() {
        show(exercises.copy(filtersOpen = true))

        text("Show ${exercises.exercises.size} exercises").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(listOf<LibraryAction>(LibraryAction.ToggleFilters), actions)
    }

    /** Both lists slide with the tab indicator, instead of the content jumping (design-projekt.md, Bewegung). */
    @Test
    fun theListSlidesWhenTheTabChanges() {
        val both = exercises.copy(plans = plans.plans)
        var state by mutableStateOf(both)
        rule.mainClock.autoAdvance = false
        rule.setContent { LibraryScreen(state, actions::add) }
        rule.mainClock.advanceTimeBy(100)

        state = both.copy(tab = LibraryTab.PLANS)
        rule.mainClock.advanceTimeBy(100)

        // In the middle of the movement both lists are on the screen, one leaving and one coming.
        text("Falkenberg").assertExists()
        text("Grundlagen 45 min").assertExists()
        val leaving = text("Falkenberg").fetchSemanticsNode().boundsInRoot.left
        val coming = text("Grundlagen 45 min").fetchSemanticsNode().boundsInRoot.left
        assertTrue(leaving < 0f || coming > 0f, "leaving at $leaving, coming at $coming")

        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        text("Grundlagen 45 min").assertIsDisplayed()
        text("Falkenberg").assertDoesNotExist()
    }

    @Test
    fun theHiddenListIsNotReachableForScreenReaders() {
        show(exercises.copy(plans = plans.plans))

        text("Falkenberg").assertIsDisplayed()
        text("Grundlagen 45 min").assertDoesNotExist()
    }

    // Copying and deleting from the list (SPEC 6.1)

    private fun button(description: String) = rule.onNodeWithContentDescription(description)

    @Test
    fun everyExerciseCanBeCopiedAndDeletedWithoutOpeningIt() {
        show(exercises)

        button("Copy Falkenberg").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        button("Delete Falkenberg").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()

        assertEquals(listOf(LibraryAction.AskCopy("falkenberg"), LibraryAction.AskDelete("falkenberg")), actions)
    }

    @Test
    fun everyExerciseCanBeSharedWithoutAQuestion() {
        show(exercises)

        button("Share Falkenberg").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ShareExercise("falkenberg")), actions)
    }

    @Test
    fun theShareButtonIsGermanInGerman() {
        Locale.setDefault(Locale.GERMAN)
        show(exercises)

        button("Falkenberg teilen").assertIsDisplayed()
    }

    /** The samples hold two broken files too; those have nothing to share. */
    @Test
    fun onlyValidExercisesCanBeShared() {
        show(exercises)

        rule.onAllNodesWithContentDescription("Share ", substring = true).assertCountEquals(exercises.exercises.size)
    }

    @Test
    fun aPlanCanBeSharedFromTheList() {
        show(plans)

        button("Share Grundlagen 45 min").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.SharePlan("grundlagen-45-min")), actions)
    }

    /** SPEC 4.7: a bundle needs every exercise of the plan. */
    @Test
    fun aPlanWithAMissingExerciseCannotBeShared() {
        show(plans)

        button("Share Abwehrtraining").assertDoesNotExist()
        button("Delete Abwehrtraining").assertIsDisplayed()
    }

    @Test
    fun thePlanButtonsStayUsableWithVeryLargeText() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                Box(Modifier.requiredWidth(412.dp)) { LibraryScreen(plans, actions::add) }
            }
        }

        for (name in listOf("Share", "Delete")) {
            button("$name Grundlagen 45 min").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        }

        assertEquals(
            listOf(
                LibraryAction.SharePlan("grundlagen-45-min"), LibraryAction.AskDeletePlan("grundlagen-45-min"),
            ),
            actions,
        )
    }

    private val longName = "Vorhand-Topspin auf Unterschnitt aus der Rückhandseite"

    /** On a phone 412 dp wide; no line of the name may end within a word. */
    private fun assertLongNameIsReadable(fontScale: Float) {
        val state = exercises.copy(
            exercises = listOf(ExerciseRow("long", longName, Category.SERVE_RETURN, "08:00")),
            brokenExercises = emptyList(),
        )
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                Box(Modifier.requiredWidth(412.dp)) { LibraryScreen(state, actions::add) }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(longName, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(layout.hasVisualOverflow)
        for (line in 0 until layout.lineCount - 1) {
            val end = longName[layout.getLineEnd(line) - 1]
            assertTrue(end == ' ' || end == '-', "line $line ends within a word")
        }
        for (name in listOf("Share", "Copy", "Delete")) {
            button("$name $longName").assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        }
        assertEquals(
            listOf(
                LibraryAction.ShareExercise("long"), LibraryAction.AskCopy("long"), LibraryAction.AskDelete("long"),
            ),
            actions,
        )
    }

    @Test
    fun aLongNameStaysReadableBesideTheButtons() = assertLongNameIsReadable(fontScale = 1f)

    @Test
    fun aLongNameStaysReadableWithSlightlyLargerText() = assertLongNameIsReadable(fontScale = 1.3f)

    @Test
    fun aLongNameStaysReadableWithVeryLargeText() = assertLongNameIsReadable(fontScale = 2f)

    @Test
    fun plansCannotBeCopied() {
        show(plans)

        button("Copy Grundlagen 45 min").assertDoesNotExist()
    }

    @Test
    fun theCopyQuestionSaysWhatWillBeCreatedAndConfirms() {
        show(LibrarySamples.copying)

        text("Copy this exercise?").assertIsDisplayed()
        rule.onNodeWithText("Falkenberg (Copy)", substring = true).assertIsDisplayed()
        text("Copy").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ConfirmCopy("(Copy)")), actions)
    }

    @Test
    fun theSuffixOfACopyIsGermanInGerman() {
        Locale.setDefault(Locale.GERMAN)
        show(LibrarySamples.copying)

        text("Kopieren").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ConfirmCopy("(Kopie)")), actions)
    }

    @Test
    fun theDeleteQuestionNamesTheExerciseAndConfirms() {
        show(LibrarySamples.deleting)

        text("Delete this exercise?").assertIsDisplayed()
        rule.onNodeWithText("Falkenberg will be deleted from the folder.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Used in", substring = true).assertDoesNotExist()
        text("Delete").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ConfirmDelete), actions)
    }

    @Test
    fun aPlanHasADeleteButtonOfItsOwn() {
        show(LibrarySamples.plans)

        button("Delete Grundlagen 45 min").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.AskDeletePlan("grundlagen-45-min")), actions)
    }

    @Test
    fun theDeleteQuestionOfAPlanNamesItsDaysAndConfirms() {
        show(LibrarySamples.deletingPlan)

        text("Delete this plan?").assertIsDisplayed()
        rule.onNodeWithText("Monday, Thursday", substring = true).assertIsDisplayed()
        text("Delete").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.ConfirmDelete), actions)
    }

    @Test
    fun theDeleteQuestionNamesThePlansThatUseTheExercise() {
        show(LibrarySamples.deletingUsed)

        rule.onNodeWithText("Grundlagen 45 min, Vorhand", substring = true).assertIsDisplayed()
    }

    @Test
    fun aQuestionCanBeCancelled() {
        show(LibrarySamples.deleting)

        text("Cancel").performClick()

        assertEquals(listOf<LibraryAction>(LibraryAction.DismissQuestion), actions)
    }

    @Test
    fun aFailureIsSaidAlsoWhenTheListIsScrolledDown() {
        var state by mutableStateOf(LibrarySamples.many)
        rule.setContent { LibraryScreen(state, actions::add) }
        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(400)

        state = state.copy(failure = LibraryFailure.DELETE)

        text("The exercise could not be deleted.").assertIsDisplayed()
    }

    /** SPEC 6.1: only the list scrolls. */
    @Test
    fun searchFilterAndOrderStayWhenTheListIsScrolled() {
        show(LibrarySamples.many)

        rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(300)

        button("Filter").assertIsDisplayed()
        text("${LibrarySamples.many.exercises.size} exercises").assertIsDisplayed()
    }
}
