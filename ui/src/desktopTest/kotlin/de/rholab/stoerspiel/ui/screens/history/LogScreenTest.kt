// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.samples.LogSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The tab with the saved trainings (SPEC 6.7). */
class LogScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<LogAction>()
    private var state by mutableStateOf(LogUiState())

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(shown: LogUiState, fontScale: Float = 1f) {
        state = shown
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                StoerspielTheme { Box(Modifier.size(412.dp, 740.dp)) { LogScreen(state) { actions += it } } }
            }
        }
    }

    private fun text(text: String) = rule.onNodeWithText(text)

    private fun list() = rule.onNode(hasScrollToNodeAction())

    @Test
    fun showsTheMonthsWithTheirTrainings() {
        show(LogSamples.filled)

        text("Log").assertIsDisplayed()
        text("December: 4 trainings · 2 h 19 min active").assertIsDisplayed()
        for (month in listOf("December 2026", "November 2026")) {
            // Written in capitals, but read as a word.
            rule.onNodeWithContentDescription(month).assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
        // A row is read as one.
        rule.onNode(hasText("Serve and return") and hasText("with Lea") and hasText("33:10")).assertIsDisplayed()
        rule.onNode(hasText("Intensive footwork") and hasText("no partner")).assertIsDisplayed()
    }

    @Test
    fun anAbortedTrainingSaysSo() {
        show(LogSamples.filled)

        rule.onNode(hasText("ended early · with Jonas") and hasText("14:05")).assertIsDisplayed()
    }

    /** "15" and "Tue" alone say little to a screen reader. */
    @Test
    fun theDateIsReadInFull() {
        show(LogSamples.filled)

        rule.onNodeWithContentDescription("15 December 2026, 18:05").assertIsDisplayed()
    }

    @Test
    fun aShortTimeNeedsNoHoursAndOneTrainingIsSingular() {
        show(LogSamples.filled.copy(summary = MonthLine("December 2025", 1, 0, 24)))

        text("December 2025: 1 training · 24 min active").assertIsDisplayed()
    }

    @Test
    fun aTapOpensTheTraining() {
        show(LogSamples.filled)

        text("Serve and return").performClick()

        assertEquals(listOf<LogAction>(LogAction.Open("December-12")), actions)
    }

    @Test
    fun withoutTrainingsThereIsNoMonthLine() {
        show(LogSamples.empty)

        text("Log").assertIsDisplayed()
        text("No training yet").assertIsDisplayed()
        text("active", substring = true).assertDoesNotExist()
    }

    /** The way out of the empty log; it must also fit on a day without a plan. */
    @Test
    fun onlyTheEmptyLogLeadsToToday() {
        show(LogSamples.empty)
        text("Go to Today").performClick()
        assertEquals(listOf<LogAction>(LogAction.ShowToday), actions)

        for (other in listOf(LogSamples.filled, LogSamples.failed, LogUiState())) {
            state = other
            rule.waitForIdle()
            text("Go to Today").assertDoesNotExist()
        }
    }

    /** An import can also fill an empty log, so the button is always there. */
    @Test
    fun theLogCanAlwaysBeBackedUp() {
        val states = listOf(LogSamples.filled, LogSamples.empty, LogSamples.failed, LogUiState())
        show(states.first())
        for (shown in states) {
            state = shown
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Back up the log").assertIsDisplayed().performClick()
        }

        assertEquals(List<LogAction>(states.size) { LogAction.BackUp }, actions)
    }

    private fun text(text: String, substring: Boolean) = rule.onNodeWithText(text, substring = substring)

    @Test
    fun aFailureCanBeTriedAgainAndIsNotAnEmptyLog() {
        show(LogSamples.failed)

        text("The log cannot be read. This does not mean that your trainings are lost.").assertIsDisplayed()
        text("No training yet").assertDoesNotExist()
        text("Try again").performClick()

        assertEquals(listOf<LogAction>(LogAction.Retry), actions)
    }

    @Test
    fun nothingIsClaimedWhileLoading() {
        show(LogUiState())

        text("Log").assertIsDisplayed()
        text("No training yet").assertDoesNotExist()
    }

    private fun many(count: Int) = List(count) {
        LogRow("u$it", 1 + it % 28, Weekday.MON, "date $it", "Plan $it", null, "10:00")
    }

    /** Only what is in view is built; the whole log stays reachable. */
    @Test
    fun thousandsOfTrainingsCanBeScrolled() {
        val months = many(6000).chunked(20).mapIndexed { index, rows -> LogMonth("m$index", "Month $index", rows) }
        show(LogUiState(LogStatus.READY, MonthLine("December", 20, 3, 20), months))

        text("Plan 5999").assertDoesNotExist()
        list().performScrollToNode(hasText("Plan 40"))
        list().performScrollToIndex(1 + months.size + 6000 - 1)
        text("Plan 5999").assertIsDisplayed()
    }

    /** The list stays at its first row by key, which would push a new training out of sight at the top. */
    @Test
    fun aNewTrainingInANewMonthIsInSightAtTheTop() {
        show(LogUiState(LogStatus.READY, MonthLine("May", 20, 3, 20), listOf(LogMonth("5", "May 2026", many(20)))))

        val added = LogRow("new", 1, Weekday.MON, "date", "The new one", null, "10:00")
        state = state.copy(
            summary = MonthLine("June", 1, 0, 10),
            months = listOf(LogMonth("6", "June 2026", listOf(added))) + state.months,
        )

        text("The new one").assertIsDisplayed()
        text("June: 1 training · 10 min active").assertIsDisplayed()
    }

    /** With large type the time goes below the name, which would break within words beside it. */
    @Test
    fun withLargeTypeTheTimeStandsBelowTheName() {
        show(LogSamples.filled, fontScale = 2f)

        val name = rule.onNodeWithText("Serve and return", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val time = rule.onNodeWithText("33:10", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(time.top >= name.bottom, "$time is below $name")
    }
}
