// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.core.model.LAST_BALL
import de.rholab.stoerspiel.core.model.balls
import de.rholab.stoerspiel.core.model.withBalls
import kotlin.math.abs
import kotlin.math.roundToInt

/** The tools of the builder (SPEC 6.3). */
enum class Tool { SELECT, ARROW, STROKE, DELETE }

/** One thing in a diagram. */
sealed interface DiagramItem {
    data class ArrowItem(val index: Int) : DiagramItem

    data class MarkerItem(val index: Int) : DiagramItem

    data class StrokeItem(val index: Int) : DiagramItem
}

/** Where an arrow is held while it is moved. */
enum class Grip { WHOLE, FROM, TO }

private const val GRID = 5
private const val HISTORY = 100

// The limits of SPEC 4.5 and 4.9. The validator checks them again when the exercise is saved.
private val X = -250..250
private val Y = -400..400
private const val MAX_ITEMS = 50

// Half the box of a stroke in centimetres, for its widest words.
private const val STROKE_HALF_WIDTH = 18
private const val STROKE_HALF_HEIGHT = 9

/**
 * The drawing while it is edited, with what can be undone. Every change gives a new value; one that changes nothing
 * gives the same one, so it is no step. All points are kept in the range of SPEC 4.5, so the builder cannot make a
 * file that the app would reject.
 */
data class DiagramEdit(
    val diagram: Diagram,
    val tool: Tool = Tool.ARROW,
    val snap: Boolean = true,
    val selected: DiagramItem? = null,
    val past: List<Diagram> = emptyList(),
    val future: List<Diagram> = emptyList(),
    /** Where a stroke waits to be chosen; nothing is drawn yet. */
    val placing: Point? = null,
    /** The arrows carry ball numbers, 1, 2, 3 in the order they were drawn (SPEC 6.3). */
    val numbered: Boolean = diagram.arrows.isEmpty() || diagram.arrows.any { it.n != null },
) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** What belongs into the exercise: nothing if nothing is drawn. */
    val result: Diagram? get() = diagram.takeUnless { it == Diagram() }

    fun withTool(tool: Tool) = copy(tool = tool, selected = null, placing = null)

    fun withSnap(snap: Boolean) = copy(snap = snap)

    fun select(item: DiagramItem?) = copy(selected = item, placing = null)

    fun undo(): DiagramEdit {
        val last = past.lastOrNull() ?: return this
        return restored(last).copy(past = past.dropLast(1), future = future + diagram)
    }

    fun redo(): DiagramEdit {
        val next = future.lastOrNull() ?: return this
        return restored(next).copy(past = past + diagram, future = future.dropLast(1))
    }

    // The switch follows the drawing; an empty one says nothing about it.
    private fun restored(drawing: Diagram) = copy(
        diagram = drawing,
        selected = null,
        placing = null,
        numbered = if (drawing.arrows.isEmpty()) numbered else drawing.arrows.any { it.n != null },
    )

    /** Numbers all arrows or none. */
    fun withNumbers(on: Boolean): DiagramEdit =
        change(diagram.copy(arrows = diagram.arrows.numbered(on))).copy(numbered = on)

    /** The new arrow is selected. [visible] is what can be seen and so taken again. */
    fun addArrow(from: Vec, to: Vec, visible: Bounds? = null, snapRadius: Double = 0.0): DiagramEdit {
        // Near the end of another arrow it starts exactly there.
        val arrow = Arrow(diagram.endNear(from, snapRadius) ?: point(from, visible), point(to, visible))
        if (arrow.from == arrow.to || diagram.arrows.size >= MAX_ITEMS) return this
        val arrows = diagram.arrows + arrow
        val used = diagram.arrows.flatMap { it.balls() }.toSet()
        val free = (1..LAST_BALL).firstOrNull { it !in used }
        val next = diagram.arrows + if (numbered) arrow.copy(n = free) else arrow
        val added = change(diagram.copy(arrows = next))
        return added.select(DiagramItem.ArrowItem(arrows.lastIndex))
    }

    /** Asks for a stroke at [at]. */
    fun placeAt(at: Vec, visible: Bounds? = null): DiagramEdit {
        if (diagram.strokes.size >= MAX_ITEMS) return this
        return copy(selected = null, placing = strokePoint(at, visible))
    }

    /** Where a stroke at [pos] lies after a step of [by], without pulling it onto the grid. */
    fun shiftedStroke(pos: Point, by: Vec, visible: Bounds? = null): Point =
        inside(pos.x + by.x.roundToInt(), pos.y + by.y.roundToInt(), visible)

    /** Puts the chosen stroke where it was asked for. One without hand and stroke says nothing. */
    fun addStroke(hand: Hand?, stroke: Stroke?): DiagramEdit {
        val pos = placing ?: return this
        if (hand == null && stroke == null) return this
        return change(diagram.copy(strokes = diagram.strokes + StrokeLabel(pos, hand, stroke))).copy(placing = null)
    }

    fun changeStroke(index: Int, hand: Hand?, stroke: Stroke?, pos: Point? = null): DiagramEdit {
        val label = diagram.strokes.getOrNull(index) ?: return this
        if (hand == null && stroke == null) return this
        val next = label.copy(pos = pos ?: label.pos, hand = hand, stroke = stroke)
        return change(diagram.copy(strokes = diagram.strokes.replaced(index, next)))
    }

    fun changeArrow(index: Int, changed: (Arrow) -> Arrow): DiagramEdit {
        val arrow = diagram.arrows.getOrNull(index) ?: return this
        val next = changed(arrow)
        val arrows = diagram.arrows.replaced(index, next)
        // Only other numbers move those of the other arrows, so that the numbers of a file stay.
        val renumber = numbered && next.balls() != arrow.balls()
        return change(diagram.copy(arrows = if (renumber) arrows.refilled(index) else arrows))
    }

    fun toggleSpin(index: Int, spin: Spin) = changeArrow(index) { arrow ->
        val opposite = when (spin) {
            Spin.TOP -> Spin.BACK
            Spin.BACK -> Spin.TOP
            Spin.SIDE -> null
        }
        val next = if (spin in arrow.spin) arrow.spin - spin else arrow.spin.filter { it != opposite } + spin
        arrow.copy(spin = Spin.entries.filter { it in next })
    }

    fun delete(item: DiagramItem): DiagramEdit {
        val next = when (item) {
            is DiagramItem.ArrowItem -> diagram.arrows.without(item.index).let {
                diagram.copy(arrows = if (numbered) it.refilled() else it)
            }
            is DiagramItem.MarkerItem -> diagram.copy(markers = diagram.markers.without(item.index))
            is DiagramItem.StrokeItem -> diagram.copy(strokes = diagram.strokes.without(item.index))
        }
        return change(next).select(null)
    }

    /** One drag, by [by] centimetres: one step. */
    fun move(item: DiagramItem, grip: Grip, by: Vec, visible: Bounds? = null): DiagramEdit =
        change(moved(item, grip, by, visible))

    /** The diagram as it would be after [move], for showing it while the finger is still down. */
    fun moved(item: DiagramItem, grip: Grip, by: Vec, visible: Bounds? = null): Diagram = when (item) {
        is DiagramItem.ArrowItem -> diagram.arrows.getOrNull(item.index)?.let { arrow ->
            val next = when (grip) {
                Grip.FROM -> arrow.copy(from = shifted(arrow.from, by, visible))
                Grip.TO -> arrow.copy(to = shifted(arrow.to, by, visible))
                Grip.WHOLE -> {
                    // Only as far as both ends can go, so that the arrow keeps its shape.
                    val dx = step(by.x).within(range(X, visible?.right), arrow.from.x, arrow.to.x)
                    val dy = step(by.y).within(range(Y, visible?.top), arrow.from.y, arrow.to.y)
                    arrow.copy(
                        from = Point(arrow.from.x + dx, arrow.from.y + dy),
                        to = Point(arrow.to.x + dx, arrow.to.y + dy),
                    )
                }
            }
            if (next.from == next.to) diagram else diagram.copy(arrows = diagram.arrows.replaced(item.index, next))
        } ?: diagram

        is DiagramItem.StrokeItem -> diagram.strokes.getOrNull(item.index)?.let {
            val x = it.pos.x + step(by.x)
            val y = it.pos.y + step(by.y)
            val next = it.copy(pos = inside(x, y, visible))
            diagram.copy(strokes = diagram.strokes.replaced(item.index, next))
        } ?: diagram

        is DiagramItem.MarkerItem -> diagram.markers.getOrNull(item.index)?.let {
            diagram.copy(markers = diagram.markers.replaced(item.index, it.copy(pos = shifted(it.pos, by, visible))))
        } ?: diagram
    }

    private fun change(next: Diagram): DiagramEdit =
        if (next == diagram) this else copy(diagram = next, past = (past + diagram).takeLast(HISTORY), future = emptyList())

    // A whole number of grid steps, or of centimetres without the grid.
    private fun step(value: Double): Int = if (snap) (value / GRID).roundToInt() * GRID else value.roundToInt()

    // The allowed range, cut down to the whole grid steps that can be seen.
    private fun range(allowed: IntRange, visible: Double?): IntRange {
        if (visible == null) return allowed
        val edge = minOf(allowed.last, (visible / GRID).toInt() * GRID)
        return -edge..edge
    }

    // Both ends move together, only as far as both can go. One that is already outside does not jump.
    private fun Int.within(range: IntRange, a: Int, b: Int): Int =
        coerceIn(minOf(0, range.first - minOf(a, b)), maxOf(0, range.last - maxOf(a, b)))

    // The whole box of a stroke stays inside.
    private fun inside(x: Int, y: Int, visible: Bounds?) = Point(
        x.coerceIn(range(X, visible?.right?.minus(STROKE_HALF_WIDTH))),
        y.coerceIn(range(Y, visible?.top?.minus(STROKE_HALF_HEIGHT))),
    )

    private fun strokePoint(at: Vec, visible: Bounds?) = inside(step(at.x), step(at.y), visible)

    private fun point(at: Vec, visible: Bounds? = null) =
        Point(step(at.x).coerceIn(range(X, visible?.right)), step(at.y).coerceIn(range(Y, visible?.top)))

    // Without a change along an axis a point stays where it is, also off the grid.
    private fun shifted(from: Point, by: Vec, visible: Bounds?): Point {
        val x = from.x + step(by.x)
        val y = from.y + step(by.y)
        return Point(
            if (step(by.x) == 0) from.x else x.coerceIn(range(X, visible?.right)),
            if (step(by.y) == 0) from.y else y.coerceIn(range(Y, visible?.top)),
        )
    }
}

// Every arrow gets as many numbers as it is played, in the order they were drawn.
private fun List<Arrow>.numbered(on: Boolean): List<Arrow> {
    var next = 1
    return map { arrow ->
        val count = arrow.balls().size.takeIf { it > 0 } ?: arrow.times
        if (!on) return@map arrow.copy(n = null, times = count, also = emptyList())
        val numbers = (next..minOf(next + count - 1, LAST_BALL)).toList()
        next += count
        arrow.copy(times = count).withBalls(numbers)
    }
}

/**
 * The arrow [fixed] keeps its numbers; all other balls stay in their order and take the free numbers from 1 on. Arrows
 * without numbers come last.
 */
private fun List<Arrow>.refilled(fixed: Int? = null): List<Arrow> {
    val others = indices.filter { it != fixed }
    val balls = others.flatMap { index -> this[index].balls().map { it to index } }
        .sortedBy { it.first }.map { it.second }
    val unnumbered = others.filter { this[it].n == null }.flatMap { index -> List(this[index].times) { index } }
    val taken = fixed?.let { this[it].balls() }.orEmpty()
    val numbers = (balls + unnumbered).zip((1..LAST_BALL).filter { it !in taken }).groupBy({ it.first }, { it.second })
    return mapIndexed { index, arrow ->
        if (index == fixed) arrow else arrow.withBalls(numbers[index].orEmpty())
    }
}

private fun Diagram.endNear(at: Vec, radius: Double): Point? = arrows.flatMap { listOf(it.from, it.to) }
    .map { it to (it.toVec() - at).length() }
    .filter { it.second <= radius }
    .minByOrNull { it.second }
    ?.first

private fun <T> List<T>.replaced(index: Int, value: T) = toMutableList().also { it[index] = value }

private fun <T> List<T>.without(index: Int) = filterIndexed { i, _ -> i != index }

/**
 * What the arrows say about hand and stroke, as loose strokes where their boxes were drawn (SPEC 6.3). Unchanged if
 * that would be more than the file may hold.
 */
fun Diagram.withLooseStrokes(): Diagram {
    val labelled = arrows.filter { it.hand != null || it.stroke != null }
    if (labelled.isEmpty() || strokes.size + labelled.size > MAX_ITEMS) return this
    val loose = labelled.map {
        val spot = it.path().labelSpot()
        StrokeLabel(Point(spot.x.roundToInt(), spot.y.roundToInt()), it.hand, it.stroke)
    }
    return copy(arrows = arrows.map { it.copy(hand = null, stroke = null) }, strokes = strokes + loose)
}

/** What lies within [radius] cm of [at]: strokes and markers first, then the nearest arrow. */
fun Diagram.itemAt(at: Vec, radius: Double): DiagramItem? {
    fun near(point: Point) = (point.toVec() - at).length() <= radius
    strokes.indices.reversed().firstOrNull {
        val off = strokes[it].pos.toVec() - at
        abs(off.x) <= maxOf(radius, STROKE_HALF_WIDTH.toDouble()) &&
            abs(off.y) <= maxOf(radius, STROKE_HALF_HEIGHT.toDouble())
    }?.let { return DiagramItem.StrokeItem(it) }
    markers.indices.reversed().firstOrNull { near(markers[it].pos) }?.let { return DiagramItem.MarkerItem(it) }
    val numbers = numberSpots()
    // Of two equally near arrows the one drawn last, which lies on top. The number belongs to its arrow.
    return arrows.indices.reversed()
        .map { index ->
            val number = numbers[index]?.let { (it - at).length() } ?: Double.MAX_VALUE
            index to minOf(arrows[index].path().distanceTo(at), number)
        }
        .filter { it.second <= radius }
        .minByOrNull { it.second }
        ?.let { DiagramItem.ArrowItem(it.first) }
}

/** Where the arrow with [index] is held by a finger at [at]. */
fun Diagram.gripAt(index: Int, at: Vec, radius: Double): Grip {
    val arrow = arrows[index]
    val from = (arrow.from.toVec() - at).length()
    val to = (arrow.to.toVec() - at).length()
    return when {
        from <= radius && from <= to -> Grip.FROM
        to <= radius -> Grip.TO
        else -> Grip.WHOLE
    }
}
