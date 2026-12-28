// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.balls
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** A position in centimetres with the axes of SPEC 4.5: x to the right, y towards player B. */
data class Vec(val x: Double, val y: Double) {
    operator fun plus(other: Vec) = Vec(x + other.x, y + other.y)

    operator fun minus(other: Vec) = Vec(x - other.x, y - other.y)

    operator fun times(factor: Double) = Vec(x * factor, y * factor)

    fun length() = hypot(x, y)

    /** Length 1 in the same direction; the zero vector stays. */
    fun unit(): Vec = length().let { if (it == 0.0) Vec(0.0, 0.0) else Vec(x / it, y / it) }

    /** Turned a quarter to the left. */
    fun left() = Vec(0.0 - y, x)
}

fun Point.toVec() = Vec(x.toDouble(), y.toDouble())

private const val SAMPLES = 48

/** The way of one ball: a quadratic Bézier curve from [start] to [end]. */
data class ArrowPath(val start: Vec, val control: Vec, val end: Vec) {
    fun at(t: Double): Vec {
        val u = 1 - t
        return start * (u * u) + control * (2 * u * t) + end * (t * t)
    }

    /** The direction of flight at [t], with length 1. */
    fun direction(t: Double): Vec {
        val tangent = (control - start) * (1 - t) + (end - control) * t
        return (if (tangent.length() == 0.0) end - start else tangent).unit()
    }

    /** Points along a line [distance] cm to the left of the way, for side spin. */
    fun beside(distance: Double): List<Vec> =
        (0..SAMPLES).map { at(it.toDouble() / SAMPLES) + direction(it.toDouble() / SAMPLES).left() * distance }

    fun distanceTo(point: Vec): Double {
        var from = start
        var best = (point - start).length()
        for (i in 1..SAMPLES) {
            val to = at(i.toDouble() / SAMPLES)
            val step = to - from
            val square = step.x * step.x + step.y * step.y
            val along = if (square == 0.0) {
                0.0
            } else {
                (((point.x - from.x) * step.x + (point.y - from.y) * step.y) / square).coerceIn(0.0, 1.0)
            }
            best = minOf(best, (point - (from + step * along)).length())
            from = to
        }
        return best
    }
}

/** SPEC 4.5: the apex lies bend % of half the length beside the straight line, so the control point twice as far. */
fun Arrow.path(): ArrowPath {
    val start = from.toVec()
    val end = to.toVec()
    val middle = (start + end) * 0.5
    val chord = end - start
    return ArrowPath(start, middle + chord.left().unit() * (chord.length() * bend / 100.0), end)
}

data class Bounds(val left: Double, val bottom: Double, val right: Double, val top: Double) {
    val width get() = right - left
    val height get() = top - bottom
}

private const val VIEW_X = 100.0
private const val VIEW_Y = 165.0
private const val VIEW_MARGIN = 20.0

/** What has to be visible: the table with its net posts, grown so that everything drawn fits. Centred. */
fun viewBounds(diagram: Diagram): Bounds {
    val points = buildList {
        diagram.markers.forEach { add(it.pos.toVec()) }
        diagram.strokes.forEach { add(it.pos.toVec()) }
        // A long circle counts with its whole width.
        diagram.numberSpots().forEachIndexed { index, spot ->
            if (spot == null) return@forEachIndexed
            val extra = ballHalfWidth(checkNotNull(diagram.arrows[index].ballLabel())) - NUMBER_RADIUS
            addAll(listOf(spot - Vec(extra, 0.0), spot + Vec(extra, 0.0)))
        }
        for (arrow in diagram.arrows) {
            val path = arrow.path()
            addAll(listOf(path.start, path.at(0.5), path.end))
        }
    }
    val x = max(VIEW_X, points.maxOfOrNull { abs(it.x) + VIEW_MARGIN } ?: 0.0)
    val y = max(VIEW_Y, points.maxOfOrNull { abs(it.y) + VIEW_MARGIN } ?: 0.0)
    return Bounds(0.0 - x, 0.0 - y, x, y)
}

// How far from the start of an arrow its own words stand, in centimetres, on a short one at most at this share.
private const val LABEL_DISTANCE = 36.0
private const val LABEL_SHARE = 0.3

/** Where the box for the hand and stroke of an arrow is drawn (SPEC 4.5). */
fun ArrowPath.labelSpot(): Vec = at(minOf(LABEL_DISTANCE / (end - start).length(), LABEL_SHARE))

// The circle of a number, beside the head: how far back from the tip, how far aside, and apart from the next one.
private const val NUMBER_BACK = 6.0
private const val NUMBER_ASIDE = 15.0
private const val NUMBER_APART = 19.0
private const val NUMBER_TRIES = 5
private const val LEFT_EDGE = -100.0

/** The radius of the circle of a number, in centimetres. */
const val NUMBER_RADIUS = 9.0

private const val CHARACTER_HALF = 3.3

/**
 * What stands in the circle of an arrow (SPEC 4.5): its number, its numbers "3–4" or "1, 3" if it is played several times, "2×"
 * if it has none; `null` without anything to say.
 */
fun Arrow.ballLabel(): String? {
    if (n == null) return if (times > 1) "$times×" else null
    // Numbers in a row as "3–5".
    val rows = mutableListOf<IntRange>()
    for (ball in balls()) {
        val row = rows.lastOrNull()
        if (row != null && ball == row.last + 1) rows[rows.lastIndex] = row.first..ball else rows += ball..ball
    }
    return rows.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
}

/** Half the width of the circle, which is longer for more than two characters. */
fun ballHalfWidth(label: String): Double = maxOf(NUMBER_RADIUS, label.length * CHARACTER_HALF + 2)

/**
 * Where the number of each arrow stands, `null` without one: left of the head at `to`, as seen on the screen (above a
 * level arrow). Where that place is taken it moves back along its arrow (SPEC 4.5).
 */
fun Diagram.numberSpots(): List<Vec?> {
    // Where the circles stand, and how much wider than a circle each is.
    val taken = mutableListOf<Pair<Vec, Double>>()
    return arrows.map { arrow ->
        val extra = ballHalfWidth(arrow.ballLabel() ?: return@map null) - NUMBER_RADIUS
        val path = arrow.path()
        val length = (path.end - path.start).length()
        fun spot(back: Double): Vec {
            val t = (1 - back / length).coerceIn(0.0, 1.0)
            val side = path.direction(t).left()
            val leftwards = side.x < 0 || (side.x == 0.0 && side.y > 0)
            val aside = side * (if (leftwards) NUMBER_ASIDE + extra else -(NUMBER_ASIDE + extra))
            val left = path.at(t) + aside
            // A long circle that would leave the drawing on the left goes to the other side.
            return if (extra > 0 && left.x - NUMBER_RADIUS - extra < LEFT_EDGE) path.at(t) - aside else left
        }
        val free = (0 until NUMBER_TRIES).map { spot(NUMBER_BACK + it * NUMBER_APART) }
            .firstOrNull { candidate ->
                taken.none { (spot, wider) -> (spot - candidate).length() < NUMBER_APART + extra + wider }
            }
        (free ?: spot(NUMBER_BACK)).also { taken += it to extra }
    }
}
