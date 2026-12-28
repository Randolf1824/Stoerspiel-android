// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.diagram

import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.balls
import kotlin.math.roundToLong

private const val CM_PER_SECOND = 350.0
private const val SHORTEST_LEG_MILLIS = 250L

/** Without a ball between two rounds. */
const val BALL_PAUSE_MILLIS = 800L

/**
 * The way of the ball through a diagram (SPEC 6.3): along each arrow, back if it has two heads, then on to where it
 * is hit next,
 * and after the last one a pause and from the start again.
 */
class BallFlight private constructor(private val legs: List<Leg>) {
    private class Leg(val path: ArrowPath, val millis: Long)

    /** One round without the pause. */
    val duration: Long = legs.sumOf { it.millis }

    /** `null` during the pause and if there is nothing to fly along. */
    fun ballAt(millis: Long): Vec? {
        if (legs.isEmpty()) return null
        var left = millis % (duration + BALL_PAUSE_MILLIS)
        for (leg in legs) {
            if (left < leg.millis) return leg.path.at(left.toDouble() / leg.millis)
            left -= leg.millis
        }
        return null
    }

    companion object {
        fun of(diagram: Diagram): BallFlight {
            val arrows = diagram.arrows
            // Ball for ball: an arrow comes up as often as it is played.
            val ordered = if (arrows.all { it.n != null }) {
                arrows.flatMap { arrow -> arrow.balls().map { it to arrow } }.sortedBy { it.first }.map { it.second }
            } else {
                arrows.flatMap { arrow -> List(arrow.times) { arrow } }
            }
            val paths = ordered.flatMap { arrow ->
                val path = arrow.path()
                // With two heads the ball is played back the same way.
                if (arrow.both) listOf(path, ArrowPath(path.end, path.control, path.start)) else listOf(path)
            }
            val ways = paths.flatMapIndexed { index, path ->
                val next = paths.getOrNull(index + 1)
                if (next == null || next.start == path.end) {
                    listOf(path)
                } else {
                    listOf(path, ArrowPath(path.end, (path.end + next.start) * 0.5, next.start))
                }
            }
            return BallFlight(ways.map { Leg(it, millisFor(it)) })
        }

        private fun millisFor(path: ArrowPath): Long {
            val length = (path.at(0.5) - path.start).length() + (path.end - path.at(0.5)).length()
            return maxOf(SHORTEST_LEG_MILLIS, (length / CM_PER_SECOND * 1000).roundToLong())
        }
    }
}
