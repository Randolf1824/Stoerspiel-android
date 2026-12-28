// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.diagram.ballLabel
import de.rholab.stoerspiel.core.diagram.path
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.ui.diagram.DiagramViewport
import de.rholab.stoerspiel.ui.diagram.badge
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.StepButton
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** One step of the buttons, in centimetres: the grid of the builder. */
internal const val POSITION_STEP = 5

// Nearer to the middle line than this is "middle".
private const val MIDDLE_HALF = 25

/** Where the table can be drawn on, without gestures: what lies on it, each with its own words (SPEC 6.3). */
@Composable
internal fun AccessibleItems(edit: DiagramEdit, view: Bounds, onEdit: (DiagramEdit) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val viewport = DiagramViewport(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()), view)

        @Composable
        fun item(at: Vec, name: String, item: DiagramItem, opens: Boolean) {
            val delete = stringResource(Res.string.delete_confirm)
            val spot = viewport.toScreen(at)
            // Nothing but words and actions: a finger goes through to the drawing below.
            Box(
                Modifier.offset {
                    val half = SPOT.roundToPx() / 2
                    IntOffset(spot.x.roundToInt() - half, spot.y.roundToInt() - half)
                }.size(SPOT).semantics {
                    contentDescription = name
                    if (opens) {
                        role = Role.Button
                        onClick {
                            onEdit(edit.select(item))
                            true
                        }
                    }
                    customActions = listOf(
                        CustomAccessibilityAction(delete) {
                            onEdit(edit.delete(item))
                            true
                        },
                    )
                },
            )
        }

        val diagram = edit.diagram
        diagram.arrows.forEachIndexed { index, arrow ->
            val title = arrow.n?.let { stringResource(Res.string.builder_arrow_ball, checkNotNull(arrow.ballLabel())) }
                ?: stringResource(Res.string.arrow_title_plain)
            val spin = arrow.spin.map { stringResource(it.label) }
            val way = stringResource(Res.string.builder_from_to, place(arrow.from), place(arrow.to))
            val name = (listOf(title) + spin + way).joinToString(", ")
            item(arrow.path().at(0.5), name, DiagramItem.ArrowItem(index), opens = true)
        }
        diagram.strokes.forEachIndexed { index, label ->
            val title = stringResource(Res.string.builder_stroke_named, badge(label.hand, label.stroke).orEmpty())
            val name = title + ", " + place(label.pos)
            item(label.pos.toSpot(), name, DiagramItem.StrokeItem(index), opens = true)
        }
        diagram.markers.forEachIndexed { index, marker ->
            val name = stringResource(Res.string.builder_marker_named, marker.label) + ", " + place(marker.pos)
            // A marker has nothing to set.
            item(marker.pos.toSpot(), name, DiagramItem.MarkerItem(index), opens = false)
        }
    }
}

private val SPOT = 48.dp

private fun Point.toSpot() = Vec(x.toDouble(), y.toDouble())

@Composable
private fun place(point: Point): String = stringResource(
    Res.string.builder_place,
    if (point.y > 0) "B" else "A",
    stringResource(
        when {
            point.x < -MIDDLE_HALF -> Res.string.builder_left
            point.x > MIDDLE_HALF -> Res.string.builder_right
            else -> Res.string.builder_middle
        },
    ),
)

/** The row "Position", which unfolds the buttons; they are for who cannot drag. */
@Composable
internal fun PositionSection(content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(open, null, RowPressIndication, role = Role.Button) { open = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.position_title), Modifier.weight(1f), style = StoerspielTheme.typography.body)
        Text(if (open) "−" else "+", style = StoerspielTheme.typography.counter)
    }
    if (open) content()
}

/** Four buttons for one point; [onMove] gets the step in centimetres. */
@Composable
internal fun PositionSteps(name: String, onMove: (Vec) -> Unit) {
    val step = POSITION_STEP.toDouble()
    val buttons = listOf(
        Triple("←", Res.string.position_left, Vec(-step, 0.0)),
        Triple("→", Res.string.position_right, Vec(step, 0.0)),
        Triple("↑", Res.string.position_to_b, Vec(0.0, step)),
        Triple("↓", Res.string.position_to_a, Vec(0.0, -step)),
    )
    Label(name)
    Row(horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2)) {
        for ((symbol, description, by) in buttons) {
            StepButton(symbol, stringResource(description, name)) { onMove(by) }
        }
    }
}
