// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** The last ball number a file may hold (SPEC 4.5). */
const val LAST_BALL = 99

/** The numbers of the balls that fly along this arrow, in order; empty without numbers. */
fun Arrow.balls(): List<Int> {
    val first = n ?: return emptyList()
    return ((first..minOf(first + times - 1, LAST_BALL)) + also).distinct().sorted()
}

/** The arrow as the ball with these numbers: numbers in a row are kept as [Arrow.times]. */
fun Arrow.withBalls(numbers: List<Int>): Arrow {
    val sorted = numbers.distinct().sorted()
    val first = sorted.firstOrNull() ?: return copy(n = null, also = emptyList())
    val inARow = sorted.last() - first == sorted.size - 1
    return copy(n = first, times = if (inARow) sorted.size else 1, also = if (inARow) emptyList() else sorted.drop(1))
}
