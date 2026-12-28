// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.diagram

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiagramViewTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    @Test
    fun theViewportTurnsCentimetresIntoPixelsAndBack() {
        val viewport = DiagramViewport(Size(400f, 800f), Bounds(-100.0, -200.0, 100.0, 200.0))

        assertEquals(Offset(200f, 400f), viewport.toScreen(Vec(0.0, 0.0)))
        // Player B (y > 0) is at the top.
        assertEquals(Offset(300f, 200f), viewport.toScreen(Vec(50.0, 100.0)))
        assertEquals(Vec(50.0, 100.0), viewport.toCm(Offset(300f, 200f)))
    }

    private fun colourAt(diagram: Diagram, at: Vec, detail: Boolean = true): Color {
        rule.setContent {
            StoerspielTheme(false) { DiagramView(diagram, Modifier.size(400.dp, 660.dp).testTag("d"), detail) }
        }
        val pixels = rule.onNodeWithTag("d").captureToImage().toPixelMap()
        val viewport = DiagramViewport(Size(pixels.width.toFloat(), pixels.height.toFloat()), viewOf(diagram))
        val spot = viewport.toScreen(at)
        return pixels[spot.x.toInt(), spot.y.toInt()]
    }

    private fun assertColour(expected: Color, actual: Color) = assertTrue(
        abs(expected.red - actual.red) + abs(expected.green - actual.green) + abs(expected.blue - actual.blue) < 0.06f,
        "expected $expected, was $actual",
    )

    private fun arrow(vararg spin: Spin) = Arrow(Point(-40, -100), Point(-40, 100), spin = spin.toList())

    @Test
    fun theTableIsGreen() = assertColour(LightColors.table, colourAt(Diagram(), Vec(30.0, 60.0)))

    @Test
    fun topSpinIsDrawnInItsColour() =
        assertColour(LightColors.spinTop, colourAt(Diagram(arrows = listOf(arrow(Spin.TOP))), Vec(-40.0, -50.0)))

    @Test
    fun sideSpinAddsALineBesideTheArrow() {
        val diagram = Diagram(arrows = listOf(arrow(Spin.TOP, Spin.SIDE)))

        assertColour(LightColors.spinSide, colourAt(diagram, Vec(-40.0 - SIDE_DISTANCE, -50.0)))
    }

    @Test
    fun theThumbnailDrawsTheArrowsToo() = assertColour(
        LightColors.spinTop,
        colourAt(Diagram(arrows = listOf(arrow(Spin.TOP))), Vec(-40.0, -50.0), detail = false),
    )

    @Test
    fun theDrawingTellsItsContentToAScreenReader() {
        rule.setContent {
            StoerspielTheme(false) { DiagramView(Diagram(arrows = listOf(arrow())), Modifier.size(200.dp)) }
        }

        rule.onNodeWithContentDescription("Diagram, arrows: 1").assertIsDisplayed()
    }
    /** SPEC 6.3: the ball flies along the arrows. */
    @Test
    fun theBallIsDrawnWhereItIsAtThatMoment() {
        val diagram = Diagram(arrows = listOf(arrow(Spin.TOP)))
        var time by mutableStateOf(0L)
        rule.setContent {
            StoerspielTheme(false) {
                DiagramView(diagram, Modifier.size(400.dp, 660.dp).testTag("d"), ballTime = time)
            }
        }
        fun colour(at: Vec): Color {
            val pixels = rule.onNodeWithTag("d").captureToImage().toPixelMap()
            val spot = DiagramViewport(Size(pixels.width.toFloat(), pixels.height.toFloat()), viewOf(diagram))
                .toScreen(at)
            return pixels[spot.x.toInt(), spot.y.toInt()]
        }
        val halfway = Vec(-40.0, 0.0 - 1)

        assertColour(LightColors.tableLine, colour(Vec(-40.0, -100.0)))
        // Half of the 200 cm at 350 cm a second.
        time = 283
        rule.waitForIdle()
        assertColour(LightColors.tableLine, colour(halfway))
        assertColour(LightColors.spinTop, colour(Vec(-40.0, -75.0)))
    }
    /** SPEC 4.5: with two heads there is one at the start too. */
    @Test
    fun theSecondHeadIsDrawnAtTheStart() {
        val plain = arrow(Spin.TOP)
        var diagram by mutableStateOf(Diagram(arrows = listOf(plain)))
        rule.setContent {
            StoerspielTheme(false) {
                DiagramView(diagram, Modifier.size(400.dp, 660.dp).testTag("d"))
            }
        }
        fun colour(at: Vec): Color {
            rule.waitForIdle()
            val pixels = rule.onNodeWithTag("d").captureToImage().toPixelMap()
            val spot = DiagramViewport(Size(pixels.width.toFloat(), pixels.height.toFloat()), viewOf(diagram))
                .toScreen(at)
            return pixels[spot.x.toInt(), spot.y.toInt()]
        }

        // Beside the line, where only the head can be.
        val atStart = Vec(-36.0, -92.0)
        assertColour(LightColors.table, colour(atStart))
        diagram = Diagram(arrows = listOf(plain.copy(both = true)))
        assertColour(LightColors.spinTop, colour(atStart))
    }
    /** SPEC 4.5: a stroke is a box of its own, anywhere on the table. */
    @Test
    fun aLooseStrokeIsDrawnAsABox() {
        val diagram = Diagram(strokes = listOf(StrokeLabel(Point(40, 60), Hand.FH, Stroke.BLOCK)))
        rule.setContent {
            StoerspielTheme(false) {
                DiagramView(diagram, Modifier.size(400.dp, 660.dp).testTag("d"))
            }
        }
        val pixels = rule.onNodeWithTag("d").captureToImage().toPixelMap()
        // Just inside the left edge of the box, beside the letters.
        val spot = DiagramViewport(Size(pixels.width.toFloat(), pixels.height.toFloat()), viewOf(diagram))
            .toScreen(Vec(27.0, 60.0))

        assertColour(LightColors.tableLine, pixels[spot.x.toInt(), spot.y.toInt()])
    }
}
