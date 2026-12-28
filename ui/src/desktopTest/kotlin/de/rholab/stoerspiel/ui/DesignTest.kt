// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.ui.components.ResultMessage
import de.rholab.stoerspiel.ui.components.SelectChip
import de.rholab.stoerspiel.ui.samples.LibrarySamples
import de.rholab.stoerspiel.ui.samples.RunSamples
import de.rholab.stoerspiel.ui.screens.library.LibraryScreen
import de.rholab.stoerspiel.ui.screens.run.RunScreen
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the design system says about empty lists, chips, messages and the change of phase. */
class DesignTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) =
        rule.setContent { StoerspielTheme { content() } }

    @Test
    fun aSearchWithoutHitNamesWhatWasSearched() {
        show { LibraryScreen(LibrarySamples.exercises.copy(exercises = emptyList(), query = "xyz")) {} }

        rule.onNodeWithText("Nothing matches.").assertIsDisplayed()
        rule.onNodeWithText("No name contains “xyz”.").assertIsDisplayed()
    }

    @Test
    fun withAFilterTooItDoesNotBlameTheSearchAlone() {
        show {
            LibraryScreen(
                LibrarySamples.exercises.copy(
                    exercises = emptyList(),
                    query = "xyz",
                    categories = setOf(Category.WARMUP),
                ),
            ) {}
        }

        rule.onNodeWithText("Nothing with “xyz” in its name fits the chosen filters.").assertIsDisplayed()
    }

    @Test
    fun aChipIsSmallToSeeAndLargeToTouch() {
        show { SelectChip("Footwork", false, {}) }

        rule.onNodeWithText("Footwork").assertHeightIsEqualTo(32.dp).assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun aMessageShowsItsText() {
        show { ResultMessage("Imported.") }

        rule.onNodeWithText("Imported.").assertIsDisplayed()
    }

    @Test
    fun theNameFadesOverAtAChangeOfPhase() {
        val state = mutableStateOf(RunSamples.running)
        show { RunScreen(state.value.copy(paused = true)) {} }
        rule.mainClock.autoAdvance = false

        state.value = RunSamples.countdown
        rule.mainClock.advanceTimeBy(HALF_WAY)

        // Half way, the title that leaves and the one that comes are both there.
        rule.onNodeWithText("Falkenberg").assertExists()
        rule.onNodeWithText("Get ready").assertExists()

        rule.mainClock.advanceTimeBy(HALF_WAY * 3)

        // Turned (the window of the test is), the name stands nowhere else.
        rule.onNodeWithText("Falkenberg").assertDoesNotExist()
        rule.onNodeWithText("Get ready").assertExists()
    }

    private companion object {
        const val HALF_WAY = 125L
    }
}
