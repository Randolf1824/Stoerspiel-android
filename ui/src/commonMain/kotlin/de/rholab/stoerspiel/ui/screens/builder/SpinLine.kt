// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.path
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.ui.diagram.DiagramViewport
import de.rholab.stoerspiel.ui.diagram.drawArrow
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** A piece of table with the line of one spin, drawn like in the diagram: never told apart by colour alone. */
@Composable
internal fun SpinLine(spin: List<Spin>, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    Canvas(modifier.size(36.dp, 18.dp).background(colors.table)) {
        val arrow = Arrow(Point(-26, -3), Point(22, -3), spin = spin)
        val viewport = DiagramViewport(size, Bounds(-30.0, -15.0, 30.0, 15.0))
        drawArrow(arrow, arrow.path(), viewport, colors, 2.dp.toPx())
    }
}
