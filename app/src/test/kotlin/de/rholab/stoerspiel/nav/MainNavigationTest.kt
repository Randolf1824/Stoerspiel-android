// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.nav

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val FOCUS_STEPS = 12

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class MainNavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    private fun show() = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = { Text("page-today") },
                library = { actions -> Text("page-library", Modifier.clickable { actions.openExercise("falkenberg") }) },
                settings = { Text("page-settings") },
                exerciseEditor = { id, close, _ -> Text("editor-$id", Modifier.clickable(onClick = close)) },
            )
        }
    }

    @Test
    fun startsOnToday() {
        show()

        rule.onNodeWithText("page-today").assertIsDisplayed()
        rule.onNodeWithText("Today").assertIsSelected()
    }

    @Test
    fun tabsSwitchThePage() {
        show()

        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("page-library").assertIsDisplayed()
        rule.onNodeWithText("Library").assertIsSelected()

        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("page-settings").assertIsDisplayed()
        rule.onNodeWithText("Settings").assertIsSelected()
    }

    /** The button of the empty log does the same as a tap on the tab, with the same movement. */
    @Test
    fun aPageCanLeadToToday() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = { Text("page-today", Modifier.fillMaxSize()) },
                    library = {},
                    log = { actions -> Text("page-log", Modifier.fillMaxSize().clickable { actions.showToday() }) },
                    settings = {},
                    exerciseEditor = { _, _, _ -> },
                )
            }
        }
        rule.onNodeWithText("Log").performClick()
        rule.onNodeWithText("page-log").assertIsDisplayed()

        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("page-log").performClick()
        rule.mainClock.advanceTimeBy(100)

        // Marked at once, while the page is still coming in from the left.
        rule.onNodeWithText("Today").assertIsSelected()
        val left = rule.onNodeWithText("page-today").fetchSemanticsNode().positionInRoot.x
        assertTrue(left < 0f, "at $left")
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0f, rule.onNodeWithText("page-today").fetchSemanticsNode().positionInRoot.x)
        assertFalse(rule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun backFromAnotherTabLeadsToTodayThenIsLeftToTheSystem() {
        show()

        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Library").performClick()
        assertTrue(pressBack())
        rule.onNodeWithText("page-today").assertIsDisplayed()
        rule.onNodeWithText("Today").assertIsSelected()

        // On the start page nothing is left to handle: the system closes the app.
        assertFalse(rule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    private fun pressBack(): Boolean {
        val dispatcher = rule.activity.onBackPressedDispatcher
        val handled = dispatcher.hasEnabledCallbacks()
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        return handled
    }

    @Test
    fun theOtherPagesAreNotThereForAccessibilityWhileOneIsShown() {
        show()

        rule.onNodeWithText("page-library").assertDoesNotExist()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("page-library").assertIsDisplayed()
        rule.onNodeWithText("page-today").assertDoesNotExist()
    }

    /** The pages are built once and only moved, so that nothing is built during the animation. */
    @Test
    fun aPageKeepsItsStateWhileAnotherOneIsShown() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = { Text("page-today") },
                    library = { _ ->
                        var taps by remember { mutableIntStateOf(0) }
                        Text("taps $taps", Modifier.clickable { taps++ })
                    },
                    settings = { Text("page-settings") },
                    exerciseEditor = { _, _, _ -> },
                )
            }
        }

        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("taps 0").performClick()
        rule.onNodeWithText("Today").performClick()
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("taps 1").assertIsDisplayed()
    }

    @Test
    fun theHiddenPagesAreBuiltAfterTheFirstFrame() {
        var libraryBuilt = false
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = { Text("page-today") },
                    library = { libraryBuilt = true },
                    settings = {},
                    exerciseEditor = { _, _, _ -> },
                )
            }
        }

        rule.waitForIdle()

        assertTrue(libraryBuilt)
    }

    @Test
    fun anEditorOpensOverTheTabsWithoutTheBottomNavigationAndClosesBackToThem() {
        show()
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("page-library").performClick()
        rule.onNodeWithText("editor-falkenberg").assertIsDisplayed()
        rule.onNodeWithText("Today").assertDoesNotExist()

        rule.onNodeWithText("editor-falkenberg").performClick()
        rule.onNodeWithText("page-library").assertIsDisplayed()
        // The tab that led there is still the one shown.
        rule.onNodeWithText("Library").assertIsSelected()
    }

    @Test
    fun aNewExerciseHasNoId() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions -> Text("page-library", Modifier.clickable { actions.newExercise() }) },
                    settings = {},
                    exerciseEditor = { id, _, _ -> Text(if (id == null) "editor-new" else "editor-$id") },
                )
            }
        }
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("page-library").performClick()

        rule.onNodeWithText("editor-new").assertIsDisplayed()
    }

    @Test
    fun theSystemBackButtonClosesAnEditorToo() {
        show()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("page-library").performClick()
        rule.onNodeWithText("editor-falkenberg").assertIsDisplayed()

        pressBack()

        rule.onNodeWithText("page-library").assertIsDisplayed()
    }

    /** The tabs stay built under an editor, so that closing it is instant and nothing of the page is lost. */
    @Test
    fun theTabsKeepTheirStateWhileAnEditorIsOpen() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions ->
                        var taps by remember { mutableIntStateOf(0) }
                        Column {
                            Text("taps $taps", Modifier.clickable { taps++ })
                            Text("open", Modifier.clickable { actions.newExercise() })
                        }
                    },
                    settings = {},
                    exerciseEditor = { _, close, _ -> Text("editor", Modifier.clickable(onClick = close)) },
                )
            }
        }
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("taps 0").performClick()

        rule.onNodeWithText("open").performClick()
        rule.onNodeWithText("editor").assertIsDisplayed()
        rule.onNodeWithText("editor").performClick()

        rule.onNodeWithText("taps 1").assertIsDisplayed()
    }

    /** SPEC 6.1: a plan is shared straight from the list. */
    @Test
    fun theCodesOfAPlanOpenFromTheLibraryAndLeadBackToIt() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions -> Text("share", Modifier.clickable { actions.sharePlan("basics") }) },
                    settings = {},
                    exerciseEditor = { id, _, _ -> Text("editor-$id") },
                    qrShare = { id, close -> Text("plan-codes-$id", Modifier.clickable(onClick = close)) },
                )
            }
        }
        tapAndWait("Library")

        tapAndWait("share")
        rule.onNodeWithText("plan-codes-basics").assertIsDisplayed()
        tapAndWait("plan-codes-basics")
        rule.onNodeWithText("plan-codes-basics").assertDoesNotExist()

        tapAndWait("share")
        assertTrue(pressBack())
        rule.onNodeWithText("plan-codes-basics").assertDoesNotExist()
        rule.onNodeWithText("Library").assertIsSelected()
    }

    /** SPEC 6.1: an exercise is shared straight from the list, which is as it was afterwards. */
    @Test
    fun theCodesOfAnExerciseOpenFromTheLibraryAndLeadBackToIt() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions ->
                        var taps by remember { mutableIntStateOf(0) }
                        Column {
                            Text("taps $taps", Modifier.clickable { taps++ })
                            Text("share", Modifier.clickable { actions.shareExercise("falkenberg") })
                        }
                    },
                    settings = {},
                    exerciseEditor = { id, _, _ -> Text("editor-$id") },
                    qrShare = { id, _ -> Text("plan-codes-$id") },
                    exerciseShare = { id, close -> Text("codes-$id", Modifier.clickable(onClick = close)) },
                )
            }
        }
        tapAndWait("Library")
        tapAndWait("taps 0")

        tapAndWait("share")
        rule.onNodeWithText("codes-falkenberg").assertIsDisplayed()
        rule.onNodeWithText("editor-falkenberg").assertDoesNotExist()
        tapAndWait("codes-falkenberg")
        rule.onNodeWithText("codes-falkenberg").assertDoesNotExist()
        rule.onNodeWithText("taps 1").assertIsDisplayed()

        tapAndWait("share")
        assertTrue(pressBack())
        rule.onNodeWithText("codes-falkenberg").assertDoesNotExist()
        rule.onNodeWithText("taps 1").assertIsDisplayed()
        rule.onNodeWithText("Library").assertIsSelected()
    }

    @Test
    fun theTabsAreHiddenFromScreenReadersWhileAnEditorIsOpen() {
        show()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("page-library").performClick()

        rule.onNodeWithText("page-library").assertDoesNotExist()
        rule.onNodeWithText("Library").assertDoesNotExist()
    }

    // The plan editor lies over the tabs like the exercise editor (SPEC 6.4)

    private fun showWithPlans() = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = {},
                library = { actions ->
                    Column {
                        Text("open-plan", Modifier.clickable { actions.openPlan("grundlagen") })
                        Text("new-plan", Modifier.clickable { actions.newPlan() })
                        Text("open-exercise", Modifier.clickable { actions.openExercise("falkenberg") })
                    }
                },
                settings = {},
                exerciseEditor = { id, _, _ -> Text("exercise-editor-$id") },
                planEditor = { id, close, _ ->
                    Text(if (id == null) "plan-editor-new" else "plan-editor-$id", Modifier.clickable(onClick = close))
                },
            )
        }
        Unit
    }

    @Test
    fun aPlanOpensItsOwnEditor() {
        showWithPlans()
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("open-plan").performClick()

        rule.onNodeWithText("plan-editor-grundlagen").assertIsDisplayed()
        rule.onNodeWithText("exercise-editor-grundlagen").assertDoesNotExist()
    }

    @Test
    fun aNewPlanHasNoId() {
        showWithPlans()
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("new-plan").performClick()

        rule.onNodeWithText("plan-editor-new").assertIsDisplayed()
    }

    @Test
    fun closingThePlanEditorShowsTheLibraryAgain() {
        showWithPlans()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("open-plan").performClick()

        rule.onNodeWithText("plan-editor-grundlagen").performClick()

        rule.onNodeWithText("open-plan").assertIsDisplayed()
        rule.onNodeWithText("plan-editor-grundlagen").assertDoesNotExist()
    }

    @Test
    fun anExerciseStillOpensTheExerciseEditor() {
        showWithPlans()
        rule.onNodeWithText("Library").performClick()

        rule.onNodeWithText("open-exercise").performClick()

        rule.onNodeWithText("exercise-editor-falkenberg").assertIsDisplayed()
    }

    // An exercise opened from the plan editor lies above it, so that the unsaved plan is still there afterwards

    private fun showPlanWithAnExercise() = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = { actions -> Text("open-plan", Modifier.clickable { actions.openPlan("basics") }) },
                library = {},
                settings = {},
                exerciseEditor = { id, close, _ ->
                    // Both editors handle back themselves, as in the app.
                    BackHandler { close() }
                    Text("exercise-$id", Modifier.clickable(onClick = close))
                },
                planEditor = { _, close, openExercise ->
                    BackHandler { close() }
                    var typed by remember { mutableStateOf("untouched") }
                    Column {
                        Text(typed, Modifier.clickable { typed = "changed" })
                        Text("pencil", Modifier.clickable { openExercise("falkenberg") })
                    }
                },
            )
        }
        Unit
    }

    @Test
    fun anExerciseOfThePlanOpensAboveItAndClosingLeadsBackToTheUnsavedPlan() {
        showPlanWithAnExercise()
        rule.onNodeWithText("open-plan").performClick()
        rule.onNodeWithText("untouched").performClick()

        rule.onNodeWithText("pencil").performClick()
        rule.onNodeWithText("exercise-falkenberg").assertIsDisplayed()
        rule.onNodeWithText("changed").assertDoesNotExist()

        rule.onNodeWithText("exercise-falkenberg").performClick()
        rule.onNodeWithText("changed").assertIsDisplayed()
        rule.onNodeWithText("exercise-falkenberg").assertDoesNotExist()
    }

    @Test
    fun backFromTheExerciseKeepsThePlan() {
        showPlanWithAnExercise()
        rule.onNodeWithText("open-plan").performClick()
        rule.onNodeWithText("untouched").performClick()
        rule.onNodeWithText("pencil").performClick()
        rule.waitForIdle()

        assertTrue(pressBack())
        rule.onNodeWithText("changed").assertIsDisplayed()
    }

    // The details of a plan, over them its editor, over that an exercise; and the start of the training

    private val started = mutableListOf<String>()

    private fun showThreeLayers() = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = { actions ->
                    Column {
                        Text("details", Modifier.clickable { actions.previewPlan("basics") })
                        Text("go", Modifier.clickable { actions.startTraining("basics") })
                    }
                },
                library = {},
                settings = {},
                exerciseEditor = { id, close, _ -> Text("exercise-$id", Modifier.clickable(onClick = close)) },
                planEditor = { _, _, openExercise ->
                    Text("pencil", Modifier.clickable { openExercise("falkenberg") })
                },
                planPreview = { id, _, edit, start, share ->
                    Column {
                        Text("preview-$id")
                        Text("share", Modifier.clickable { share(id) })
                        Text("edit", Modifier.clickable { edit(id) })
                        Text("start", Modifier.clickable { start(id) })
                    }
                },
                qrShare = { id, close -> Text("codes-$id", Modifier.clickable(onClick = close)) },
                startTraining = { started += it },
            )
        }
        Unit
    }

    private fun tapAndWait(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    @Test
    fun theCodesLieOverTheDetails() {
        showThreeLayers()
        tapAndWait("details")
        tapAndWait("share")
        rule.onNodeWithText("codes-basics").assertIsDisplayed()

        pressBack()
        rule.onNodeWithText("preview-basics").assertIsDisplayed()
    }

    @Test
    fun backLeadsFromTheExerciseToThePlanToTheDetailsToToday() {
        showThreeLayers()
        tapAndWait("details")
        tapAndWait("edit")
        tapAndWait("pencil")
        rule.onNodeWithText("exercise-falkenberg").assertIsDisplayed()

        pressBack()
        rule.onNodeWithText("pencil").assertIsDisplayed()
        pressBack()
        rule.onNodeWithText("preview-basics").assertIsDisplayed()
        pressBack()
        rule.onNodeWithText("details").assertIsDisplayed()
    }

    /** Details, plan, exercise and its codes: four pages, and each is still there on the way back. */
    @Test
    fun anExerciseOpenedFromThePlanCanBeSharedAndEveryPageBelowStays() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = { actions -> Text("details", Modifier.clickable { actions.previewPlan("basics") }) },
                    library = {},
                    settings = {},
                    exerciseEditor = { id, _, share ->
                        var typed by remember { mutableStateOf("exercise untouched") }
                        Column {
                            Text(typed, Modifier.clickable { typed = "exercise changed" })
                            Text("share", Modifier.clickable { share(checkNotNull(id)) })
                        }
                    },
                    planEditor = { _, _, openExercise ->
                        var typed by remember { mutableStateOf("plan untouched") }
                        Column {
                            Text(typed, Modifier.clickable { typed = "plan changed" })
                            Text("pencil", Modifier.clickable { openExercise("falkenberg") })
                        }
                    },
                    planPreview = { id, _, edit, _, _ -> Text("preview-$id", Modifier.clickable { edit(id) }) },
                    exerciseShare = { id, close -> Text("codes-$id", Modifier.clickable(onClick = close)) },
                )
            }
        }
        tapAndWait("details")
        tapAndWait("preview-basics")
        tapAndWait("plan untouched")
        tapAndWait("pencil")
        tapAndWait("exercise untouched")

        tapAndWait("share")
        rule.onNodeWithText("codes-falkenberg").assertIsDisplayed()
        rule.onNodeWithText("exercise changed").assertDoesNotExist()
        tapAndWait("codes-falkenberg")
        rule.onNodeWithText("codes-falkenberg").assertDoesNotExist()
        rule.onNodeWithText("exercise changed").assertIsDisplayed()

        tapAndWait("share")
        rule.onNodeWithText("codes-falkenberg").assertIsDisplayed()
        assertTrue(pressBack())
        rule.onNodeWithText("exercise changed").assertIsDisplayed()

        pressBack()
        rule.onNodeWithText("plan changed").assertIsDisplayed()
        pressBack()
        rule.onNodeWithText("preview-basics").assertIsDisplayed()
        pressBack()
        rule.onNodeWithText("details").assertIsDisplayed()
    }

    @Test
    fun theStartOfTheTrainingDoesNotShowTheDetails() {
        showThreeLayers()

        tapAndWait("go")

        assertEquals(listOf("basics"), started)
        rule.onNodeWithText("preview-basics").assertDoesNotExist()
    }

    @Test
    fun theTrainingCanAlsoBeStartedFromTheDetails() {
        showThreeLayers()
        tapAndWait("details")

        tapAndWait("start")
        assertEquals(listOf("basics"), started)
        rule.onNodeWithText("preview-basics").assertIsDisplayed()
    }

    // The training log (SPEC 6.7)

    private fun showLog() = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = { Text("page-today") },
                library = {},
                settings = {},
                exerciseEditor = { id, _, _ -> Text("exercise-editor-$id") },
                log = { actions ->
                    var taps by remember { mutableIntStateOf(0) }
                    Column {
                        Text("taps $taps", Modifier.clickable { taps++ })
                        Text("training", Modifier.clickable { actions.openLogEntry("3f1c-1") })
                    }
                },
                logEntry = { uuid, close -> Text("entry-$uuid", Modifier.clickable(onClick = close)) },
            )
        }
        Unit
    }

    @Test
    fun aTrainingOpensAboveTheLogWhichStaysAsItWas() {
        showLog()
        tapAndWait("Log")
        rule.onNodeWithText("Log").assertIsSelected()
        tapAndWait("taps 0")

        tapAndWait("training")
        rule.onNodeWithText("entry-3f1c-1").assertIsDisplayed()
        rule.onNodeWithText("taps 1").assertDoesNotExist()

        tapAndWait("entry-3f1c-1")
        rule.onNodeWithText("entry-3f1c-1").assertDoesNotExist()
        rule.onNodeWithText("taps 1").assertIsDisplayed()

        tapAndWait("training")
        assertTrue(pressBack())
        rule.onNodeWithText("taps 1").assertIsDisplayed()
        rule.onNodeWithText("Log").assertIsSelected()
    }

    private fun showWide(dirty: () -> Boolean = { false }) = rule.setContent {
        StoerspielTheme {
            MainNavigation(
                today = { Text("page-today") },
                library = { actions ->
                    Column {
                        Text("row-a", Modifier.clickable { actions.openExercise("a") })
                        Text("row-b", Modifier.clickable { actions.openExercise("b") })
                    }
                },
                settings = { Text("page-settings") },
                exerciseEditor = { id, close, _ ->
                    var asked by remember { mutableStateOf(false) }
                    BackHandler { if (dirty()) asked = true else close() }
                    Text(if (asked) "discard?" else "editor-$id")
                },
            )
        }
    }

    /** SPEC 6.11: the list stays beside the open page, and another row replaces it. */
    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun aWideWindowShowsListAndPageSideBySide() {
        showWide()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("editor-a").assertIsDisplayed()
        rule.onNodeWithText("row-b").assertIsDisplayed()
        assertTrue(left("editor-a") > left("row-a"))
        // The navigation stands at the left.
        assertTrue(left("Today") < left("row-a"))

        rule.onNodeWithText("row-b").performClick()

        rule.onNodeWithText("editor-b").assertIsDisplayed()
        rule.onNodeWithText("editor-a").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun unsavedChangesAreAskedAboutBeforeThePageIsReplaced() {
        showWide { true }
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("row-b").performClick()

        rule.onNodeWithText("discard?").assertIsDisplayed()
        rule.onNodeWithText("editor-b").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun anotherTabClosesThePageOfTheList() {
        showWide()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("Settings").performClick()

        rule.onNodeWithText("page-settings").assertIsDisplayed()
        rule.onNodeWithText("editor-a").assertDoesNotExist()
    }

    /** Like the drawing inside the exercise editor, which "Back" closes first. */
    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun aPageWithSomethingOpenInsideIsReplacedWithOneTap() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions ->
                        Column {
                            Text("row-a", Modifier.clickable { actions.openExercise("a") })
                            Text("row-b", Modifier.clickable { actions.openExercise("b") })
                        }
                    },
                    settings = {},
                    exerciseEditor = { id, close, _ ->
                        var inner by remember { mutableStateOf(true) }
                        BackHandler { if (inner) inner = false else close() }
                        Text("editor-$id")
                    },
                )
            }
        }
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("row-b").performClick()

        rule.onNodeWithText("editor-b").assertIsDisplayed()
    }

    /** SPEC 6.11: what was deleted in the list cannot stay open beside it, where "Save" would create it again. */
    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun deletingTheOpenExerciseClosesItsPage() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = {},
                    library = { actions ->
                        Column {
                            Text("row-a", Modifier.clickable { actions.openExercise("a") })
                            Text("delete-b", Modifier.clickable { actions.closeDeleted("b", false) })
                            Text("delete-a", Modifier.clickable { actions.closeDeleted("a", false) })
                        }
                    },
                    settings = {},
                    exerciseEditor = { id, close, _ ->
                        BackHandler { close() }
                        Text("editor-$id")
                    },
                )
            }
        }
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("delete-b").performClick()
        rule.onNodeWithText("editor-a").assertIsDisplayed()

        rule.onNodeWithText("delete-a").performClick()
        rule.onNodeWithText("editor-a").assertDoesNotExist()
    }

    /** A phone held sideways is wide but low. */
    @Test
    @Config(qualifiers = "en-w915dp-h412dp")
    fun aLowWindowKeepsTheNarrowLayout() {
        showWide()
        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("row-a").performClick()

        rule.onNodeWithText("editor-a").assertIsDisplayed()
        rule.onNodeWithText("row-b").assertDoesNotExist()
    }

    /** The pages parked beside the one in view lie under the navigation at the left and must not take its taps. */
    @Test
    @Config(qualifiers = "en-w1000dp-h700dp")
    fun inAWideWindowEveryTabCanBeReachedFromEveryOther() {
        rule.setContent {
            StoerspielTheme {
                MainNavigation(
                    today = { Text("page-today", Modifier.fillMaxSize().clickable {}) },
                    library = { Text("page-library", Modifier.fillMaxSize().clickable {}) },
                    log = { Text("page-log", Modifier.fillMaxSize().clickable {}) },
                    settings = { Text("page-settings", Modifier.fillMaxSize().clickable {}) },
                    exerciseEditor = { _, _, _ -> },
                )
            }
        }
        val tabs = listOf("Today", "Library", "Log", "Settings")
        for (from in tabs) {
            for (to in tabs - from) {
                rule.onNodeWithText(from).performClick()
                rule.onNodeWithText(to).performClick()
                rule.onNodeWithText(to).assertIsSelected()
            }
        }
    }

    /** A keyboard must not reach the pages that wait beside the screen or lie under an editor. */
    @Test
    fun focusStaysOnWhatIsSeen() {
        lateinit var focus: FocusManager
        rule.setContent {
            focus = LocalFocusManager.current
            StoerspielTheme {
                MainNavigation(
                    today = { Text("page-today", Modifier.clickable {}) },
                    library = { actions -> Text("page-library", Modifier.clickable { actions.openExercise("a") }) },
                    log = { Text("page-log", Modifier.clickable {}) },
                    settings = { Text("page-settings", Modifier.clickable {}) },
                    exerciseEditor = { id, _, _ -> Text("editor-$id", Modifier.clickable {}) },
                )
            }
        }

        fun walk() = repeat(FOCUS_STEPS) { step ->
            rule.runOnIdle { focus.moveFocus(FocusDirection.Next) }
            rule.onAllNodes(isFocused()).assertCountEquals(1)
        }
        rule.onNodeWithText("Settings").performClick()
        walk()

        rule.onNodeWithText("Library").performClick()
        rule.onNodeWithText("page-library").performClick()
        walk()
    }

    private fun left(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.x
}
