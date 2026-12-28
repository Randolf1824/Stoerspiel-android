// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.center
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.ui.theme.pressScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule

/** "Bewegung" and "Rückmeldung" of the design system: what changes does not jump. The test density is 1. */
class MotionTest {
    @get:Rule
    val rule = createComposeRule()

    private fun themed(content: @Composable () -> Unit) = rule.setContent {
        StoerspielTheme(false) { Box(Modifier.fillMaxSize().background(LightColors.bg)) { content() } }
    }

    private fun pixel(tag: String, x: Int, y: Int): Color =
        rule.onNodeWithTag(tag).captureToImage().toPixelMap()[x, y]

    /** The colour before, in the middle of and after a change that [change] starts. */
    private fun overTime(read: () -> Color, change: () -> Unit): Triple<Color, Color, Color> {
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(500)
        val before = read()
        change()
        rule.mainClock.advanceTimeBy(48)
        val middle = read()
        rule.mainClock.advanceTimeBy(500)
        return Triple(before, middle, read())
    }

    private fun assertBlends(colors: Triple<Color, Color, Color>) {
        val (before, middle, after) = colors
        assertNotEquals(before, after, "the choice changes the colour")
        assertTrue(middle != before && middle != after, "no jump: $before, $middle, $after")
    }

    // Dialog

    @Test
    fun aDialogGrowsInAndFadesOut() {
        rule.mainClock.autoAdvance = false
        var visible by mutableStateOf(false)
        themed { AppDialog("Quit?", {}, DialogAction("Quit", {}), null, visible = visible) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("Quit?").assertDoesNotExist()
        fun width() = rule.onNodeWithText("Quit?").fetchSemanticsNode().boundsInRoot.width

        visible = true
        rule.mainClock.advanceTimeBy(48)
        val early = width()
        rule.mainClock.advanceTimeBy(400)
        val full = width()
        assertTrue(early < full, "it grows from 95 %: $early < $full")

        visible = false
        rule.mainClock.advanceTimeBy(80)
        rule.onNodeWithText("Quit?").assertExists()
        rule.mainClock.advanceTimeBy(200)
        rule.onNodeWithText("Quit?").assertDoesNotExist()
    }

    @Test
    fun theDimBehindADialogComesAndGoesWithIt() {
        rule.mainClock.autoAdvance = false
        var visible by mutableStateOf(true)
        val dims = mutableListOf<Float>()
        themed {
            CompositionLocalProvider(
                LocalDialogDim provides { amount ->
                    val now = amount()
                    SideEffect { dims += now }
                },
            ) { AppDialog("Quit?", {}, null, null, visible = visible) }
        }
        rule.mainClock.advanceTimeBy(500)
        val scrim = LightColors.scrim.alpha
        assertEquals(scrim, dims.last())
        assertTrue(dims.any { it > 0f && it < scrim }, "it comes in steps: $dims")

        dims.clear()
        visible = false
        rule.mainClock.advanceTimeBy(500)
        assertTrue(dims.any { it > 0f && it < scrim * 0.7f }, "it goes in steps: $dims")
    }

    @Test
    fun aDialogThatIsLeavingTakesNoMoreTaps() {
        rule.mainClock.autoAdvance = false
        var clicks = 0
        var visible by mutableStateOf(true)
        themed { AppDialog("Delete?", {}, DialogAction("Yes", { clicks++ }), null, visible = visible) }
        rule.mainClock.advanceTimeBy(500)

        visible = false
        rule.mainClock.advanceTimeBy(48)
        rule.onNodeWithText("Yes").performClick()
        rule.mainClock.advanceTimeBy(500)

        assertEquals(0, clicks)
    }

    // Press

    @Test
    fun theMainButtonShowsThePressLayer() {
        themed { PrimaryButton("", {}, Modifier.width(200.dp).testTag("button")) }
        val before = pixel("button", 20, 28)

        rule.onNodeWithTag("button").performTouchInput { down(center) }
        rule.waitForIdle()

        assertNotEquals(before, pixel("button", 20, 28))
    }

    @Test
    fun theBackButtonShowsThePressLayer() {
        themed { Box(Modifier.testTag("back")) { BackButton("Back", {}) } }
        val before = pixel("back", 6, 28)

        rule.onNodeWithText("Back").performTouchInput { down(center) }
        rule.waitForIdle()

        assertNotEquals(before, pixel("back", 6, 28))
    }

    /** Also a tap that is over at once shows the whole movement (Rückmeldung). */
    @Test
    fun aShortTapShrinksTheButtonFully() {
        rule.mainClock.autoAdvance = false
        themed {
            val source = remember { MutableInteractionSource() }
            Box(Modifier.testTag("area").size(100.dp).pressScale(source).clickable(source, null) {}) {
                Box(Modifier.testTag("inside").size(100.dp))
            }
        }
        fun width() = rule.onNodeWithTag("inside", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.width
        rule.mainClock.advanceTimeBy(100)

        rule.onNodeWithTag("area").performTouchInput {
            down(center)
            up()
        }
        val widths = List(20) {
            rule.mainClock.advanceTimeByFrame()
            width()
        }

        assertTrue(widths.min() <= 97.5f, "shrinks to 97 %: $widths")
        rule.mainClock.advanceTimeBy(300)
        assertEquals(100f, width())
    }

    // Choice

    @Test
    fun theTrackOfASwitchBlends() {
        var on by mutableStateOf(false)
        themed { AppSwitch(on, Modifier.testTag("switch")) }

        // In the middle at the top, where the thumb never is.
        assertBlends(overTime({ pixel("switch", 26, 3) }) { on = true })
    }

    @Test
    fun theBorderOfAChipBlends() {
        var chosen by mutableStateOf(false)
        themed { SelectChip("Footwork", chosen, {}, Modifier.testTag("chip")) }

        assertBlends(overTime({ pixel("chip", 0, 20) }) { chosen = true })
    }

    @Test
    fun theTickOfAChipMakesRoomGradually() {
        var chosen by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        themed { SelectChip("Footwork", chosen, {}, Modifier.testTag("chip")) }
        fun width() = rule.onNodeWithTag("chip").fetchSemanticsNode().size.width
        rule.mainClock.advanceTimeBy(100)
        val before = width()

        chosen = true
        rule.mainClock.advanceTimeBy(48)
        val middle = width()
        rule.mainClock.advanceTimeBy(400)

        assertTrue(before < middle && middle < width(), "$before < $middle < ${width()}")
    }

    @Test
    fun theBorderOfASegmentBlends() {
        var chosen by mutableStateOf(0)
        themed { Segments(listOf("One", "Two"), chosen, {}, Modifier.width(208.dp).testTag("segments")) }

        assertBlends(overTime({ pixel("segments", 0, 24) }) { chosen = 1 })
    }

    @Test
    fun theBoxOfAMultipleChoiceBlends() {
        var chosen by mutableStateOf(false)
        themed { CheckBoxMark(chosen, Modifier.testTag("box")) }

        assertBlends(overTime({ pixel("box", 0, 12) }) { chosen = true })
    }

    @Test
    fun theTextOfATabBlends() {
        var chosen by mutableStateOf(0)
        themed { Tabs(listOf("Exercises", "Plans"), chosen, {}) }
        fun color(): Color {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText("Plans", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.color
        }

        assertBlends(overTime(::color) { chosen = 1 })
    }
}
