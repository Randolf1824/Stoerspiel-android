// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.diagram.Tool
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.core.model.balls
import de.rholab.stoerspiel.ui.diagram.DiagramViewport
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The diagram builder (SPEC 6.3). */
class DiagramBuilderScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val edits = mutableListOf<DiagramEdit>()
    private var done = 0

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private val empty = DiagramEdit(Diagram())
    private val drawn = empty.addArrow(Vec(-40.0, -100.0), Vec(-40.0, 100.0)).select(null)

    private fun show(edit: DiagramEdit) = rule.setContent {
        StoerspielTheme(false) {
            Box(Modifier.size(412.dp, 860.dp)) { DiagramBuilderScreen(edit, edits::add) { done++ } }
        }
    }

    // Where a point of the table is on the drawing.
    private fun TouchInjectionScope.at(x: Int, y: Int, edit: DiagramEdit): Offset {
        val size = Size(width.toFloat(), height.toFloat())
        return DiagramViewport(size, builderBounds(edit.diagram)).toScreen(Vec(x.toDouble(), y.toDouble()))
    }

    // A tap counts only when no second one follows, so the clock has to run on.
    private fun onCanvas(gesture: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(CANVAS_TAG).performTouchInput(gesture)
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.tapThenDrag(edit: DiagramEdit) {
        click(at(-20, -40, edit))
        advanceEventTime(100)
        down(at(-20, -40, edit))
        moveTo(at(0, 20, edit))
        moveTo(at(30, 80, edit))
        up()
    }

    private fun button(name: String) = rule.onNodeWithContentDescription(name)

    @Test
    fun draggingDrawsAnArrowFromPressToRelease() {
        show(empty)

        onCanvas {
            down(at(-40, -100, empty))
            moveTo(at(0, 0, empty))
            moveTo(at(50, 100, empty))
            up()
        }

        val arrow = edits.single().diagram.arrows.single()
        assertEquals(Point(-40, -100), arrow.from)
        assertEquals(Point(50, 100), arrow.to)
    }

    @Test
    fun anArrowDrawnFromTheEndOfAnotherStartsThere() {
        show(drawn)

        onCanvas {
            down(at(-36, 96, drawn))
            moveTo(at(0, 0, drawn))
            moveTo(at(40, -100, drawn))
            up()
        }

        assertEquals(Point(-40, 100), edits.single().diagram.arrows.last().from)
    }

    @Test
    fun theBallNumbersOfAnArrowAreOneStepWithApply() {
        live(drawn.withTool(Tool.SELECT).select(DiagramItem.ArrowItem(0)))

        button("Ball 3").performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(listOf(1, 3), edits.last().diagram.arrows.single().balls())
        assertEquals(listOf(1), edits.last().undo().diagram.arrows.single().balls())
    }

    @Test
    fun withoutNumbersHowOftenIsCounted() {
        live(drawn.withNumbers(false).withTool(Tool.SELECT).select(DiagramItem.ArrowItem(0)))

        button("Play more often").performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(2, edits.last().diagram.arrows.single().times)
        assertEquals(1, edits.last().undo().diagram.arrows.single().times)
    }

    @Test
    fun aTapDrawsNoArrow() {
        show(empty)

        onCanvas { click(at(0, 50, empty)) }

        assertTrue(edits.isEmpty(), "$edits")
    }

    @Test
    fun theDeleteToolRemovesWhatIsTapped() {
        val edit = drawn.withTool(Tool.DELETE)
        show(edit)

        onCanvas { click(at(-40, 40, edit)) }

        assertTrue(edits.single().diagram.arrows.isEmpty())
    }

    @Test
    fun theSelectToolSelectsOnATapAndMovesOnADrag() {
        val edit = drawn.withTool(Tool.SELECT)
        show(edit)

        onCanvas { click(at(-40, 40, edit)) }
        onCanvas {
            down(at(-40, 100, edit))
            moveTo(at(0, 100, edit))
            moveTo(at(20, 100, edit))
            up()
        }

        assertEquals(de.rholab.stoerspiel.core.diagram.DiagramItem.ArrowItem(0), edits[0].selected)
        assertEquals(Point(20, 100), edits[1].diagram.arrows.single().to)
        assertEquals(Point(-40, -100), edits[1].diagram.arrows.single().from)
    }

    @Test
    fun theChosenToolIsMarkedAndAnotherOneIsReported() {
        show(empty)

        button("Draw arrow").assertIsSelected().assertHeightIsAtLeast(48.dp)
        button("Delete").performClick()

        assertEquals(Tool.DELETE, edits.single().tool)
    }

    @Test
    fun undoRedoAndGridAreButtons() {
        show(drawn)

        button("Redo").assertIsNotEnabled()
        button("Undo").performClick()
        text("Grid").performClick()

        assertEquals(Diagram(), edits[0].diagram)
        assertEquals(false, edits[1].snap)
    }

    @Test
    fun doneAndBackBothLeave() {
        show(empty)

        rule.onNodeWithText("Done").assertIsDisplayed().performClick()
        rule.onNodeWithText("Back").performClick()

        assertEquals(2, done)
    }

    private fun text(value: String) = rule.onNodeWithText(value)

    // The screen reports a new edit and gets it back, as with the view model.
    private fun live(start: DiagramEdit) {
        var edit by mutableStateOf(start)
        rule.setContent {
            StoerspielTheme(false) {
                Box(Modifier.size(412.dp, 860.dp)) {
                    DiagramBuilderScreen(edit, { edits.add(it); edit = it }) { done++ }
                }
            }
        }
    }

    private val selected = drawn.withTool(Tool.SELECT).select(DiagramItem.ArrowItem(0))

    /** SPEC 4.5: the legend can be opened with a tap. */
    @Test
    fun theLegendExplainsLinesAndShortForms() {
        live(empty)

        text("Legend").performClick()

        text("Back spin (dashed)").assertIsDisplayed()
        rule.onNodeWithText("CH = Chop / Defense", substring = true).assertExists()
    }
    /** SPEC 6.3: tap twice and drag draws an arrow with every tool, and the first tap does nothing by itself. */
    @Test
    fun tapThenDragDrawsAnArrowWithEveryTool() {
        var edit by mutableStateOf(empty)
        rule.setContent {
            StoerspielTheme(false) {
                Box(Modifier.size(412.dp, 860.dp)) { DiagramBuilderScreen(edit, edits::add) {} }
            }
        }
        for (tool in Tool.entries) {
            edits.clear()
            edit = drawn.withTool(tool).select(null)
            rule.waitForIdle()

            onCanvas { tapThenDrag(edit) }

            val result = edits.single()
            assertEquals(2, result.diagram.arrows.size, "$tool")
            assertEquals(Point(30, 80), result.diagram.arrows.last().to)
        }
    }

    @Test
    fun aNewArrowOpensItsSheetAtOnce() {
        live(empty)

        onCanvas {
            down(at(-40, -100, empty))
            moveTo(at(0, 0, empty))
            moveTo(at(50, 100, empty))
            up()
        }

        text("Arrow 1").assertIsDisplayed()
        // There is nothing to set for curve and number.
        text("Curve").assertDoesNotExist()
        button("Higher number").assertDoesNotExist()
    }

    @Test
    fun topAndUnderExcludeEachOtherInTheSheet() {
        live(selected)

        text("Top").performClick()
        text("Under").performClick()
        text("Side").performClick()
        text("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(listOf(Spin.BACK, Spin.SIDE), edits.last().diagram.arrows.single().spin)
    }

    @Test
    fun theSheetDeletesTheArrow() {
        live(selected)

        button("Delete arrow").performScrollTo().performClick()
        rule.waitForIdle()

        assertTrue(edits.last().diagram.arrows.isEmpty())
    }

    @Test
    fun numbersAreSwitchedForTheWholeDiagram() {
        show(drawn)

        text("Numbers").performClick()

        assertEquals(listOf<Int?>(null), edits.single().diagram.arrows.map { it.n })
    }

    @Test
    fun thereAreNoPlayersAndNoZoom() {
        show(empty)

        button("Player position").assertDoesNotExist()
        button("Show the whole table").assertDoesNotExist()
    }
    // Two arrows, at x = -40 and x = 40.
    private val pair = drawn.addArrow(Vec(40.0, -100.0), Vec(40.0, 100.0)).withTool(Tool.DELETE)

    @Test
    fun aDoubleTapWithoutADragIsOneTap() {
        show(pair)

        onCanvas {
            click(at(-40, 40, pair))
            advanceEventTime(100)
            click(at(-40, 40, pair))
        }

        assertEquals(1, edits.single().diagram.arrows.size)
    }

    @Test
    fun twoQuickTapsFarApartAreTwoTaps() {
        live(pair)

        onCanvas {
            click(at(-40, 40, pair))
            advanceEventTime(100)
            click(at(40, -40, pair))
        }

        assertTrue(edits.last().diagram.arrows.isEmpty(), "${edits.last().diagram}")
    }

    /** A tap counts late; what was pressed in between stays. */
    @Test
    fun aButtonPressedWhileATapWaitsIsNotTakenBack() {
        live(pair)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        rule.onNodeWithTag(CANVAS_TAG).performTouchInput { click(at(40, 50, pair)) }
        rule.mainClock.advanceTimeByFrame()
        text("Numbers").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()

        assertEquals(listOf<Int?>(null), edits.last().diagram.arrows.map { it.n })
    }
    @Test
    fun theSheetSetsTheSecondHeadAndTheSpinAsOneStep() {
        live(selected)

        text("Arrowheads at both ends").performClick()
        text("Top").performClick()
        text("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        val after = edits.last()
        assertTrue(after.diagram.arrows.single().both)
        assertEquals(listOf(Spin.TOP), after.diagram.arrows.single().spin)
        assertNull(after.selected)
        assertEquals(drawn.diagram, after.undo().diagram)
    }

    /** SPEC 6.3: strokes are things of their own, placed with "Apply". */
    @Test
    fun aStrokeIsChosenAndPlacedWhereTapped() {
        live(empty.withTool(Tool.STROKE))

        onCanvas { click(at(60, 100, empty)) }
        text("Apply").performScrollTo().assertIsNotEnabled()
        text("Forehand").performScrollTo().performClick()
        text("Block").performScrollTo().performClick()
        text("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(listOf(StrokeLabel(Point(60, 100), Hand.FH, Stroke.BLOCK)), edits.last().diagram.strokes)
        assertNull(edits.last().placing)
    }

    private val labelled = empty.placeAt(Vec(0.0, 50.0)).addStroke(Hand.BH, Stroke.PUSH)

    @Test
    fun aStrokeIsChangedAndMovedWithTheSelectTool() {
        live(labelled.withTool(Tool.SELECT))

        onCanvas {
            down(at(0, 50, empty))
            moveTo(at(20, 20, empty))
            moveTo(at(40, -50, empty))
            up()
        }
        assertEquals(Point(40, -50), edits.last().diagram.strokes.single().pos)

        onCanvas { click(at(40, -50, empty)) }
        text("Topspin").performScrollTo().performClick()
        text("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(Stroke.TOPSPIN, edits.last().diagram.strokes.single().stroke)
    }

    @Test
    fun theDeleteToolRemovesAStroke() {
        show(labelled.withTool(Tool.DELETE))

        onCanvas { click(at(0, 50, empty)) }

        assertTrue(edits.single().diagram.strokes.isEmpty())
    }

    /** SPEC 6.3, without gestures: arrows and strokes are things of their own that a screen reader can use. */
    @Test
    fun everyArrowCanBeOpenedAndDeletedWithoutAGesture() {
        show(drawn)

        val arrow = rule.onNodeWithContentDescription("Arrow, ball 1, from side A, left to side B, left")
        arrow.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(DiagramItem.ArrowItem(0), edits.last().selected)

        val actions = arrow.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        rule.runOnUiThread { actions.single { it.label == "Delete" }.action() }
        assertTrue(edits.last().diagram.arrows.isEmpty())
    }

    @Test
    fun arrowsAndStrokesCanBeAddedFromTheTable() {
        show(empty)

        val actions = rule.onNodeWithContentDescription("Table").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        rule.runOnUiThread { actions.single { it.label == "Add arrow" }.action() }
        assertEquals(1, edits.last().diagram.arrows.size)
        rule.runOnUiThread { actions.single { it.label == "Add stroke" }.action() }
        assertTrue(edits.last().placing != null)
    }

    @Test
    fun theSheetMovesTheEndsOfAnArrow() {
        show(drawn.select(DiagramItem.ArrowItem(0)))

        rule.onNodeWithText("Position").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Start: move right").performScrollTo().performClick()
        rule.onNodeWithContentDescription("End: move towards player A").performScrollTo().performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        val arrow = edits.last().diagram.arrows.single()
        assertEquals(Point(-35, -100), arrow.from)
        assertEquals(Point(-40, 95), arrow.to)
    }

    /** Off the grid, where strokes taken from arrows lie, a step is still 5 cm and only along its axis. */
    @Test
    fun aStrokeOffTheGridMovesByOneStep() {
        val off = empty.copy(diagram = Diagram(strokes = listOf(StrokeLabel(Point(37, -88), Hand.FH))))
        show(off.select(DiagramItem.StrokeItem(0)))

        rule.onNodeWithText("Position").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Stroke: move right").performScrollTo().performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(Point(42, -88), edits.last().diagram.strokes.single().pos)
    }

    /** The canvas shows more than the table; what a finger put there stays there. */
    @Test
    fun aStrokeBesideTheTableDoesNotJumpInwards() {
        var edit by mutableStateOf(empty)
        rule.setContent {
            StoerspielTheme(false) {
                Box(Modifier.size(412.dp, 860.dp)) { DiagramBuilderScreen(edit, edits::add) {} }
            }
        }
        val beside = empty.copy(diagram = Diagram(strokes = listOf(StrokeLabel(Point(115, -100), Hand.FH))))
        edit = beside.select(DiagramItem.StrokeItem(0))

        rule.onNodeWithText("Position").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Stroke: move towards player B").performScrollTo().performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(Point(115, -95), edits.last().diagram.strokes.single().pos)
    }

    @Test
    fun theSheetMovesAStroke() {
        val edit = empty.placeAt(Vec(0.0, -100.0)).addStroke(Hand.FH, null)
        show(edit.select(DiagramItem.StrokeItem(0)))

        rule.onNodeWithText("Position").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Stroke: move left").performScrollTo().performClick()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        rule.waitForIdle()

        assertEquals(Point(-5, -100), edits.last().diagram.strokes.single().pos)
    }
}
