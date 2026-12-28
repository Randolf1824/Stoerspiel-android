// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** Centimetres from the centre of the table (SPEC 4.5). */
data class Point(val x: Int, val y: Int)

data class Diagram(
    val playerA: Point? = null,
    val playerB: Point? = null,
    val arrows: List<Arrow> = emptyList(),
    val markers: List<Marker> = emptyList(),
    /** Strokes placed freely on the table. */
    val strokes: List<StrokeLabel> = emptyList(),
)

data class Arrow(
    val from: Point,
    val to: Point,
    val n: Int? = null,
    val hand: Hand? = null,
    val stroke: Stroke? = null,
    val spin: List<Spin> = emptyList(),
    val bend: Int = 0,
    /** A head at each end: the ball is played back (SPEC 4.5). */
    val both: Boolean = false,
    /** Played this often one after the other; [n] is the number of the first time (SPEC 4.5). */
    val times: Int = 1,
    /** Further ball numbers of this arrow, if they do not follow on [n] (SPEC 4.5). */
    val also: List<Int> = emptyList(),
)

/** A box that names a stroke, centred on [pos]; at least one of [hand] and [stroke] is given (SPEC 4.5). */
data class StrokeLabel(val pos: Point, val hand: Hand? = null, val stroke: Stroke? = null)

data class Marker(val pos: Point, val label: String)
