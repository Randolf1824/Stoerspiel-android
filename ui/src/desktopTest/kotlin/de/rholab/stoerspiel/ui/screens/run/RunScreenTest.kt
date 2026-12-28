// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.run

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import kotlin.test.assertTrue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.ui.samples.RunSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RunScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<RunAction>()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    /** A phone held upright, or turned. */
    private fun show(state: RunUiState, wide: Boolean = false) = rule.setContent {
        StoerspielTheme {
            Box(if (wide) Modifier.size(740.dp, 390.dp) else Modifier.size(390.dp, 740.dp)) {
                RunScreen(state) { actions += it }
            }
        }
    }

    @Test
    fun turnedSidewaysTheDrawingStandsBesideTheTime() {
        show(RunSamples.running, wide = true)

        rule.onNodeWithTag(RUN_DIAGRAM).assertIsDisplayed()
        text("03:42").assertIsDisplayed()
        text("Pause").assertIsDisplayed()
    }

    /** Design system: the controls of the training are 64 dp high, upright and turned. */
    @Test
    fun theControlsAreLargeUpright() {
        show(RunSamples.running)

        controls()
    }

    @Test
    fun theControlsAreLargeTurned() {
        show(RunSamples.running, wide = true)

        controls()
    }

    private fun controls() {
        rule.onNodeWithContentDescription("Start the phase again").assertHeightIsEqualTo(64.dp)
        rule.onNodeWithContentDescription("Skip").assertHeightIsEqualTo(64.dp)
        rule.onNode(hasText("Pause") and hasClickAction()).assertHeightIsAtLeast(64.dp)
    }

    /** Design system: turned, the time is much larger, and the next exercise stands beside the controls. */
    @Test
    fun turnedSidewaysTheTimeIsLarge() {
        show(RunSamples.running, wide = true)

        val time = text("03:42").getUnclippedBoundsInRoot()
        assertTrue(time.bottom - time.top >= 140.dp, "the time is ${time.bottom - time.top} high")
        rule.onNodeWithText("Up next", ignoreCase = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Player A").assertIsDisplayed()
    }

    /** Turned, there is no line below the controls: skipping is the third of them in every phase. */
    @Test
    fun turnedSidewaysTheCountdownFits() {
        show(RunSamples.countdown, wide = true)

        rule.onNodeWithContentDescription("Start now").assertHeightIsEqualTo(64.dp).performClick()
        val time = text("3").getUnclippedBoundsInRoot()
        assertTrue(time.bottom - time.top >= 140.dp, "the time is ${time.bottom - time.top} high")
        text("3").assertIsDisplayed()
        sent(RunAction.Skip)
    }

    /** Turned and with large type the time stays whole above the controls (Pixel 7a, 200 %). */
    @Test
    fun turnedSidewaysLargeTypeDoesNotCutTheTime() {
        var shown by mutableStateOf(RunSamples.countdown)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                StoerspielTheme {
                    Box(Modifier.requiredSize(860.dp, 350.dp)) { RunScreen(shown) {} }
                }
            }
        }
        for ((state, time) in listOf(RunSamples.countdown to "3", RunSamples.running to RunSamples.running.remaining)) {
            shown = state
            val digits = text(time).getUnclippedBoundsInRoot()
            val pause = rule.onNode(hasText("Pause") and hasClickAction()).getUnclippedBoundsInRoot()
            assertTrue(digits.bottom <= pause.top, "$time ends at ${digits.bottom}, Pause begins at ${pause.top}")
        }
    }

    /** Turned, in small windows and with large type, Pause keeps room for its word. */
    @Test
    fun turnedSidewaysPauseStaysWide() {
        var window by mutableStateOf(Triple(860.dp, 370.dp, 1f))
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, window.third)) {
                StoerspielTheme {
                    Box(Modifier.requiredSize(window.first, window.second)) { RunScreen(RunSamples.running) {} }
                }
            }
        }
        for (size in listOf(860 to 370, 740 to 390, 640 to 360)) {
            for (scale in listOf(1f, 2f)) {
                window = Triple(size.first.dp, size.second.dp, scale)
                val pause = rule.onNode(hasText("Pause") and hasClickAction()).getUnclippedBoundsInRoot()
                val width = pause.right - pause.left
                val height = pause.bottom - pause.top
                assertTrue(width >= 140.dp, "Pause is $width wide in $size at $scale")
                assertTrue(height <= 100.dp, "Pause is $height high in $size at $scale")
            }
        }
    }

    @Test
    fun turnedSidewaysTheMissingNotificationDoesNotCoverTheTime() {
        show(RunSamples.running.copy(notificationHint = true), wide = true)

        val time = text("03:42").getUnclippedBoundsInRoot()
        val pause = text("Pause").getUnclippedBoundsInRoot()

        assertTrue(time.bottom <= pause.top, "time ${time.top}..${time.bottom} runs under Pause at ${pause.top}")
        text("Allow").assertIsDisplayed()
    }

    /** A Pixel 7a turned, with the font size one step up: nothing of the running exercise is half hidden. */
    @Test
    fun turnedSidewaysTheLineBelowTheTimeIsWhole() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.15f)) {
                StoerspielTheme { Box(Modifier.requiredSize(860.dp, 360.dp)) { RunScreen(RunSamples.running) {} } }
            }
        }

        val total = rule.onNodeWithText("of 05:00", substring = true).getUnclippedBoundsInRoot()
        val pause = text("Pause").getUnclippedBoundsInRoot()
        // Controls start above the word on them: half of their height, and the space above them.
        val controlsTop = (pause.top + pause.bottom) / 2 - 32.dp - 12.dp

        assertTrue(total.bottom <= controlsTop, "line ${total.top}..${total.bottom} is cut at $controlsTop")
    }

    /** The same phone in a pause: name and details of what comes are whole, too. */
    @Test
    fun turnedSidewaysTheNameOfWhatComesIsWhole() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.15f)) {
                StoerspielTheme { Box(Modifier.requiredSize(860.dp, 360.dp)) { RunScreen(RunSamples.pause) {} } }
            }
        }

        val name = text(checkNotNull(RunSamples.pause.exercise).name).getUnclippedBoundsInRoot()
        val pause = rule.onNode(hasText("Pause") and hasClickAction()).getUnclippedBoundsInRoot()
        val controlsTop = (pause.top + pause.bottom) / 2 - 32.dp - 12.dp

        assertTrue(name.bottom <= controlsTop, "name ${name.top}..${name.bottom} is cut at $controlsTop")
        val next = checkNotNull(RunSamples.pause.exercise)
        val detail = rule.onNodeWithText(next.duration, substring = true).getUnclippedBoundsInRoot()
        assertTrue(detail.bottom <= controlsTop, "detail ${detail.top}..${detail.bottom} is cut at $controlsTop")
    }

    /** With large type the column beside the drawing is too narrow for the words of what comes. */
    @Test
    fun withLargeTypeWhatComesStandsBelowTheDrawing() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme { Box(Modifier.requiredSize(390.dp, 740.dp)) { RunScreen(RunSamples.pause) {} } }
            }
        }

        val drawing = rule.onNodeWithTag(RUN_DIAGRAM).getUnclippedBoundsInRoot()
        val name = text(checkNotNull(RunSamples.pause.exercise).name).getUnclippedBoundsInRoot()

        assertTrue(name.top >= drawing.bottom, "name at ${name.top} beside the drawing to ${drawing.bottom}")
    }

    private fun text(text: String) = rule.onNodeWithText(text)

    private fun sent(vararg expected: RunAction) = assertEquals(expected.toList(), actions)

    /** SPEC 6.5: time, exercise, player, progress, next exercise and the four controls. */
    @Test
    fun showsARunningExercise() {
        show(RunSamples.running)

        text("Exercise 2 of 3").assertIsDisplayed()
        text("Falkenberg").assertIsDisplayed()
        text("Player A").assertIsDisplayed()
        text("then B").assertIsDisplayed()
        text("03:42").assertIsDisplayed()
        text("of 05:00 per player").assertIsDisplayed()
        text("Push – topspin").assertIsDisplayed()

        text("Pause").performClick()
        rule.onNodeWithContentDescription("Skip").performClick()
        rule.onNodeWithContentDescription("Start the phase again").performClick()
        sent(RunAction.Pause, RunAction.Skip, RunAction.Restart)
    }

    @Test
    fun aPausedTrainingCanGoOn() {
        show(RunSamples.running.copy(paused = true))

        text("Resume").performClick()

        sent(RunAction.Resume)
    }

    @Test
    fun endingAsksFirst() {
        show(RunSamples.running)

        text("End").performClick()
        text("End the training?").assertIsDisplayed()
        text("Keep going").performClick()
        sent()

        text("End").performClick()
        rule.onAllNodesWithText("End")[1].performClick()
        sent(RunAction.Stop)
    }

    @Test
    fun aCountdownCanBeCutShort() {
        show(RunSamples.countdown)

        text("Get ready").assertIsDisplayed()
        text("3").assertIsDisplayed()
        text("Start now").performClick()

        sent(RunAction.Skip)
    }

    @Test
    fun aPauseNamesWhatComesNext() {
        show(RunSamples.pause)

        text("00:47").assertIsDisplayed()
        text("Falkenberg").assertIsDisplayed()
        text("End pause").performClick()

        sent(RunAction.Skip)
    }

    /** SPEC 6.5 "Fernansicht": a tap on the time leaves only player, time, name and pause. */
    @Test
    fun aTapOnTheTimeShowsTheViewFromFarAway() {
        show(RunSamples.running)

        text("03:42").performClick()
        text("End").assertDoesNotExist()
        rule.onNodeWithContentDescription("Skip").assertDoesNotExist()
        text("Falkenberg").assertIsDisplayed()
        text("Pause").assertIsDisplayed()

        text("03:42").performClick()
        text("End").assertIsDisplayed()
    }

    /** It has to be readable from 2 to 3 m, so a large system font must not make it smaller. */
    @Test
    fun theTimeFromFarAwayKeepsItsSizeWithALargeFont() {
        var fontScale by mutableStateOf(1f)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                StoerspielTheme {
                    Box(Modifier.size(390.dp, 740.dp)) { RunScreen(RunSamples.running) { actions += it } }
                }
            }
        }
        text("03:42").performClick()
        val normal = text("03:42").getUnclippedBoundsInRoot()

        fontScale = 2f
        val large = text("03:42").getUnclippedBoundsInRoot()

        assertEquals((normal.right - normal.left).value, (large.right - large.left).value, absoluteTolerance = 2f)
        assertEquals((normal.bottom - normal.top).value, (large.bottom - large.top).value, absoluteTolerance = 2f)
    }

    /** SPEC 4.5: the legend is a tap away. */
    @Test
    fun aTapOnTheDrawingExplainsIt() {
        show(RunSamples.running)

        rule.onNodeWithTag(RUN_DIAGRAM).performScrollTo().performClick()

        text("Legend").assertIsDisplayed()
    }

    @Test
    fun missingNotificationsArePointedOut() {
        show(RunSamples.running.copy(notificationHint = true))

        text("Allow").performClick()

        sent(RunAction.AllowNotifications)
    }

    /** SPEC 4.5, 6.5: who is left-handed can be set right while the training runs. */
    @Test
    fun leftHandersCanBeChangedWhileTraining() {
        show(RunSamples.running)

        text("Left-handed").performScrollTo().performClick()
        text("Player B is left-handed").performClick()

        sent(RunAction.LeftHanded("falkenberg", Handedness(leftB = true)))
    }

    @Test
    fun anExerciseWithoutDrawingHasNothingToMirror() {
        show(RunSamples.running.copy(exercise = RunSamples.running.next))

        text("Left-handed").assertDoesNotExist()
    }
}
