// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.core.model.withBalls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiagramEditTest {
    private val empty = DiagramEdit(Diagram())

    private fun DiagramEdit.arrow(x: Int = 0) = addArrow(Vec(x.toDouble(), -100.0), Vec(x.toDouble(), 100.0))

    private val arrows get() = DiagramEdit(Diagram()).arrow(0).arrow(20)

    /** SPEC 6.3: a repeated arrow uses up as many numbers. */
    @Test
    fun aRepeatedArrowTakesSeveralNumbers() {
        val edit = arrows.changeArrow(0) { it.copy(times = 2) }

        assertEquals(listOf(1, 3), edit.diagram.arrows.map { it.n })
        assertEquals(listOf("1–2", "3"), edit.diagram.arrows.map { it.ballLabel() })
        assertEquals(listOf(1, 2), edit.undo().diagram.arrows.map { it.n })
    }

    @Test
    fun withoutNumbersARepeatedArrowSaysHowOften() {
        val edit = arrows.changeArrow(0) { it.copy(times = 3) }.withNumbers(false)

        assertEquals(listOf("3×", null), edit.diagram.arrows.map { it.ballLabel() })
    }

    @Test
    fun otherChangesKeepTheNumbersOfAFile() {
        val drawing = Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100), n = 7)))

        assertEquals(7, DiagramEdit(drawing).toggleSpin(0, Spin.TOP).diagram.arrows.single().n)
    }

    @Test
    fun noNumberGoesBeyond99() {
        var edit = empty
        repeat(12) { edit = edit.arrow(it * 10).let { drawn -> drawn.changeArrow(it) { a -> a.copy(times = 10) } } }

        assertEquals(listOf(91, null, null), edit.diagram.arrows.takeLast(3).map { it.n })
        assertEquals("91–99", edit.diagram.arrows[9].ballLabel())
    }

    /** SPEC 6.3: chosen numbers stay, the other balls fill what is free. */
    @Test
    fun chosenNumbersPushTheOtherBallsAside() {
        val three = arrows.arrow(40)

        val edit = three.changeArrow(0) { it.withBalls(listOf(1, 3)) }

        assertEquals(listOf("1, 3", "2", "4"), edit.diagram.arrows.map { it.ballLabel() })
        assertEquals(three.diagram, edit.undo().diagram)
    }

    @Test
    fun aNewArrowFillsTheGap() {
        val edit = empty.arrow(0).changeArrow(0) { it.withBalls(listOf(1, 3)) }.arrow(20).arrow(40)

        assertEquals(listOf("1, 3", "2", "4"), edit.diagram.arrows.map { it.ballLabel() })
    }

    @Test
    fun afterDeletingTheOtherBallsMoveUp() {
        val edit = arrows.arrow(40).changeArrow(0) { it.withBalls(listOf(1, 3)) }
            .delete(DiagramItem.ArrowItem(1))

        assertEquals(listOf("1–2", "3"), edit.diagram.arrows.map { it.ballLabel() })
    }

    @Test
    fun consecutiveNumbersAreKeptAsTimes() {
        val arrow = Arrow(Point(0, -100), Point(0, 100))

        assertEquals(arrow.copy(n = 2, times = 2), arrow.withBalls(listOf(3, 2)))
        assertEquals(arrow.copy(n = 1, also = listOf(3, 4)), arrow.withBalls(listOf(1, 3, 4)))
        assertEquals("1, 3–4", arrow.withBalls(listOf(1, 3, 4)).ballLabel())
    }

    @Test
    fun switchingNumbersOffKeepsHowOften() {
        val edit = arrows.changeArrow(0) { it.withBalls(listOf(1, 3)) }.withNumbers(false)

        assertEquals(listOf("2×", null), edit.diagram.arrows.map { it.ballLabel() })
    }

    /** SPEC 6.3: drawn from the end of an arrow, the new one starts exactly there, also off the grid. */
    @Test
    fun aNewArrowStartsAtTheEndOfAnotherOne() {
        val first = empty.withSnap(false).addArrow(Vec(-40.0, -100.0), Vec(-43.0, 88.0)).withSnap(true)

        val edit = first.addArrow(Vec(-38.0, 84.0), Vec(40.0, -100.0), snapRadius = 10.0)
        val far = first.addArrow(Vec(0.0, 40.0), Vec(40.0, -100.0), snapRadius = 10.0)

        assertEquals(Point(-43, 88), edit.diagram.arrows.last().from)
        assertEquals(Point(0, 40), far.diagram.arrows.last().from)
    }

    @Test
    fun aNewEditorDrawsArrowsOnAGridWithNothingToUndo() {
        assertEquals(Tool.ARROW, empty.tool)
        assertTrue(empty.snap)
        assertFalse(empty.canUndo)
        assertFalse(empty.canRedo)
        assertNull(empty.result)
    }

    /** SPEC 6.3: press is `from`, release is `to`; new arrows get the next free number. */
    @Test
    fun anArrowSnapsToFiveCentimetresAndIsNumbered() {
        val edit = empty.addArrow(Vec(-41.0, -152.0), Vec(48.0, 93.0)).arrow()

        assertEquals(Arrow(Point(-40, -150), Point(50, 95), n = 1), edit.diagram.arrows.first())
        assertEquals(2, edit.diagram.arrows.last().n)
    }

    @Test
    fun withoutTheGridPointsAreOnlyRoundedToCentimetres() {
        val edit = empty.withSnap(false).addArrow(Vec(-41.4, -152.6), Vec(48.0, 93.0))

        assertEquals(Point(-41, -153), edit.diagram.arrows.single().from)
    }

    @Test
    fun pointsStayInTheAllowedRange() {
        val edit = empty.addArrow(Vec(-900.0, -900.0), Vec(900.0, 900.0))

        assertEquals(Point(-250, -400), edit.diagram.arrows.single().from)
        assertEquals(Point(250, 400), edit.diagram.arrows.single().to)
    }

    @Test
    fun anArrowWithoutLengthIsNotDrawn() {
        val edit = empty.addArrow(Vec(10.0, 10.0), Vec(11.0, 9.0))

        assertEquals(empty, edit)
    }

    @Test
    fun thereAreAtMostFiftyArrows() {
        var edit = empty
        repeat(60) { edit = edit.arrow(it) }

        assertEquals(50, edit.diagram.arrows.size)
    }

    @Test
    fun anItemCanBeDeletedAndNothingStaysSelected() {
        val edit = arrows.select(DiagramItem.ArrowItem(1)).delete(DiagramItem.ArrowItem(1))

        assertEquals(1, edit.diagram.arrows.size)
        assertNull(edit.selected)
        assertNull(edit.delete(DiagramItem.ArrowItem(0)).result)
    }

    @Test
    fun movingAWholeArrowKeepsItsShape() {
        val edit = empty.arrow().move(DiagramItem.ArrowItem(0), Grip.WHOLE, Vec(12.0, -400.0))

        val moved = edit.diagram.arrows.single()
        // Only as far as both ends allow: the lower end stops at the edge.
        assertEquals(Point(10, -400), moved.from)
        assertEquals(Point(10, -200), moved.to)
    }

    @Test
    fun oneEndOfAnArrowCanBeMovedAlone() {
        val edit = empty.arrow().move(DiagramItem.ArrowItem(0), Grip.TO, Vec(50.0, 0.0))

        assertEquals(Point(0, -100), edit.diagram.arrows.single().from)
        assertEquals(Point(50, 100), edit.diagram.arrows.single().to)
        // An end cannot be dragged onto the other one.
        assertEquals(edit, edit.move(DiagramItem.ArrowItem(0), Grip.TO, Vec(-50.0, -200.0)))
    }

    @Test
    fun whatIsUnderAFingerIsFound() {
        val edit = DiagramEdit(arrows.diagram.copy(markers = listOf(Marker(Point(60, 100), "M"))))

        assertEquals(DiagramItem.ArrowItem(0), edit.diagram.itemAt(Vec(3.0, 30.0), 8.0))
        assertEquals(DiagramItem.ArrowItem(1), edit.diagram.itemAt(Vec(18.0, 30.0), 8.0))
        assertEquals(DiagramItem.MarkerItem(0), edit.diagram.itemAt(Vec(63.0, 100.0), 8.0))
        assertNull(edit.diagram.itemAt(Vec(-60.0, 0.0), 8.0))
        assertEquals(Grip.FROM, edit.diagram.gripAt(0, Vec(1.0, -95.0), 8.0))
        assertEquals(Grip.TO, edit.diagram.gripAt(0, Vec(1.0, 95.0), 8.0))
        assertEquals(Grip.WHOLE, edit.diagram.gripAt(0, Vec(1.0, 0.0), 8.0))
    }

    /** SPEC 4.3: top and back exclude each other; the list is in the order of the table. */
    @Test
    fun topAndBackSpinReplaceEachOther() {
        var edit = empty.arrow()
        fun spin() = edit.diagram.arrows.single().spin
        edit = edit.toggleSpin(0, Spin.SIDE).toggleSpin(0, Spin.TOP)
        assertEquals(listOf(Spin.TOP, Spin.SIDE), spin())
        edit = edit.toggleSpin(0, Spin.BACK)
        assertEquals(listOf(Spin.BACK, Spin.SIDE), spin())
        edit = edit.toggleSpin(0, Spin.BACK)
        assertEquals(listOf(Spin.SIDE), spin())
    }

    /** SPEC 6.3: at least 50 steps back and forth. */
    @Test
    fun changesCanBeUndoneAndRedone() {
        var edit = empty.withSnap(false)
        repeat(50) { edit = edit.arrow(it) }
        repeat(50) { edit = edit.undo() }
        assertEquals(Diagram(), edit.diagram)
        assertFalse(edit.canUndo)

        repeat(50) { edit = edit.redo() }
        assertEquals(50, edit.diagram.arrows.size)
        assertFalse(edit.canRedo)
    }

    @Test
    fun aNewChangeEndsWhatCouldBeRedone() {
        val edit = arrows.undo().arrow(40)

        assertFalse(edit.canRedo)
        assertEquals(listOf(Point(0, -100), Point(40, -100)), edit.diagram.arrows.map { it.from })
    }

    @Test
    fun aChangeThatChangesNothingIsNoStep() {
        val edit = empty.arrow().move(DiagramItem.ArrowItem(0), Grip.WHOLE, Vec(1.0, 1.0)).undo()

        assertEquals(Diagram(), edit.diagram)
    }

    @Test
    fun changingTheToolDropsTheSelection() {
        val edit = empty.arrow().withTool(Tool.ARROW)

        assertNull(edit.selected)
    }
    private fun DiagramEdit.numbers() = diagram.arrows.map { it.n }

    /** SPEC 6.3: numbers follow the drawing order, also after one was deleted. */
    @Test
    fun arrowsAreNumberedInTheOrderTheyWereDrawn() {
        val three = arrows.arrow(40)
        val edit = three.delete(DiagramItem.ArrowItem(0))

        assertEquals(listOf(1, 2, 3), three.numbers())
        assertEquals(listOf(1, 2), edit.numbers())
        assertEquals(listOf(1, 2, 3), edit.undo().numbers())
    }

    @Test
    fun numbersCanBeSwitchedOffAndOnForTheWholeDiagram() {
        val off = arrows.withNumbers(false)

        assertEquals(listOf(null, null), off.numbers())
        assertEquals(listOf(null, null, null), off.arrow(40).numbers())
        assertEquals(listOf(1, 2), off.withNumbers(true).numbers())
        assertTrue(off.undo().numbered)
        assertFalse(off.undo().redo().numbered)
    }

    @Test
    fun theSwitchStaysAsChosenWhileNothingIsDrawn() {
        val off = empty.withNumbers(false)

        assertFalse(off.numbered)
        assertEquals(listOf<Int?>(null), off.arrow().numbers())
    }

    /** Opening must not change a drawing, or "Done" would make the exercise dirty. */
    @Test
    fun anExistingDrawingKeepsItsNumbersWhenOpened() {
        val own = Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100), n = 4)))

        assertEquals(own, DiagramEdit(own).diagram)
        assertTrue(DiagramEdit(own).numbered)
        assertFalse(DiagramEdit(Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100))))).numbered)
    }

    /** SPEC 6.3: the sheet of a new arrow opens at once. */
    @Test
    fun aNewArrowIsSelected() {
        assertEquals(DiagramItem.ArrowItem(1), arrows.selected)
    }

    /** Without zoom only what is on the screen can be taken again. */
    @Test
    fun pointsStayInTheVisibleArea() {
        val edit = empty.addArrow(Vec(-400.0, -400.0), Vec(400.0, 400.0), Bounds(-101.0, -183.0, 101.0, 183.0))

        assertEquals(Point(-100, -180), edit.diagram.arrows.single().from)
        assertEquals(Point(100, 180), edit.diagram.arrows.single().to)
    }
    @Test
    fun aSecondHeadIsOneStep() {
        val edit = empty.arrow().changeArrow(0) { it.copy(both = true) }

        assertTrue(edit.diagram.arrows.single().both)
        assertFalse(edit.undo().diagram.arrows.single().both)
    }
    private val visible = Bounds(-105.0, -180.0, 105.0, 180.0)

    /** SPEC 6.3: a stroke is placed with "Apply", as one step. */
    @Test
    fun aStrokeIsPlacedWhereTappedOnceItIsChosen() {
        val waiting = empty.placeAt(Vec(61.0, 99.0), visible)
        val edit = waiting.addStroke(Hand.FH, Stroke.BLOCK)

        assertEquals(emptyList(), waiting.diagram.strokes)
        assertFalse(waiting.canUndo)
        assertEquals(listOf(StrokeLabel(Point(60, 100), Hand.FH, Stroke.BLOCK)), edit.diagram.strokes)
        assertNull(edit.placing)
        assertEquals(Diagram(), edit.undo().diagram)
        assertEquals(waiting.diagram, waiting.addStroke(null, null).diagram)
    }

    @Test
    fun aStrokeStaysWhollyInTheVisibleArea() {
        val edit = empty.placeAt(Vec(-300.0, 300.0), visible).addStroke(Hand.BH, null)
        val moved = edit.move(DiagramItem.StrokeItem(0), Grip.WHOLE, Vec(500.0, -500.0), visible)

        assertEquals(Point(-85, 170), edit.diagram.strokes.single().pos)
        assertEquals(Point(85, -170), moved.diagram.strokes.single().pos)
    }

    @Test
    fun aStrokeIsChangedAndDeleted() {
        val edit = empty.placeAt(Vec(0.0, 0.0), visible).addStroke(Hand.FH, null)

        assertEquals(Stroke.PUSH, edit.changeStroke(0, null, Stroke.PUSH).diagram.strokes.single().stroke)
        assertEquals(edit, edit.changeStroke(0, null, null))
        assertTrue(edit.delete(DiagramItem.StrokeItem(0)).diagram.strokes.isEmpty())
    }

    @Test
    fun thereAreAtMostFiftyStrokes() {
        var edit = empty
        repeat(60) { edit = edit.placeAt(Vec(0.0, 0.0), visible).addStroke(Hand.FH, null) }

        assertEquals(50, edit.diagram.strokes.size)
    }

    /** The box is wide, and it lies above the arrows. */
    @Test
    fun aStrokeIsHitOnItsWholeBoxBeforeAnArrow() {
        val edit = arrows.placeAt(Vec(-40.0, 0.0), visible).addStroke(Hand.FH, Stroke.BLOCK)

        assertEquals(DiagramItem.StrokeItem(0), edit.diagram.itemAt(Vec(-24.0, 6.0), 8.0))
    }

    @Test
    fun whatAnOlderArrowSaysBecomesALooseStroke() {
        val old = Diagram(
            arrows = listOf(Arrow(Point(0, -100), Point(0, 100), hand = Hand.FH, stroke = Stroke.TOPSPIN)),
        )

        val loose = old.withLooseStrokes()

        assertEquals(listOf(Arrow(Point(0, -100), Point(0, 100))), loose.arrows)
        // Where the box was drawn: 36 cm from the start.
        assertEquals(listOf(StrokeLabel(Point(0, -64), Hand.FH, Stroke.TOPSPIN)), loose.strokes)
        assertEquals(loose, loose.withLooseStrokes())
    }

    @Test
    fun beyondFiftyStrokesTheArrowsKeepTheirWords() {
        val old = Diagram(
            arrows = listOf(Arrow(Point(0, -100), Point(0, 100), hand = Hand.FH)),
            strokes = List(50) { StrokeLabel(Point(0, 0), Hand.BH) },
        )

        assertEquals(old, old.withLooseStrokes())
    }
}
