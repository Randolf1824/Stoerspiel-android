// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

internal const val NET_TAG = "table-net"

private val LINE = 2.dp
private val CONTENT_PADDING = 18.dp

// How far the net reaches over the plate.
private val NET_REACH = 8.dp
private val SIDEWAYS_NET_REACH = 6.dp

/** Lets an element reach beyond the space its parent gives it. */
private fun Modifier.overhang(horizontal: Dp = 0.dp, vertical: Dp = 0.dp) = layout { measurable, constraints ->
    val x = horizontal.roundToPx()
    val y = vertical.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + 2 * x,
            maxWidth = constraints.maxWidth + 2 * x,
            minHeight = constraints.minHeight + 2 * y,
            maxHeight = constraints.maxHeight + 2 * y,
        ),
    )
    layout(placeable.width - 2 * x, placeable.height - 2 * y) { placeable.place(-x, -y) }
}

/** The band with its two edges, and a post on each end. */
@Composable
private fun Net(vertical: Boolean, modifier: Modifier) {
    val colors = StoerspielTheme.colors
    val postRadius = StoerspielTheme.dimensions.netPost / 2
    Box(
        modifier.testTag(NET_TAG).drawBehind {
            drawRect(colors.net)
            val edge = 1.dp.toPx()
            val edgeSize = if (vertical) Size(edge, size.height) else Size(size.width, edge)
            drawRect(colors.netEdge, size = edgeSize)
            val other = if (vertical) Offset(size.width - edge, 0f) else Offset(0f, size.height - edge)
            drawRect(colors.netEdge, topLeft = other, size = edgeSize)
            val first = if (vertical) Offset(center.x, 0f) else Offset(0f, center.y)
            val last = if (vertical) Offset(center.x, size.height) else Offset(size.width, center.y)
            drawCircle(colors.netEdge, postRadius.toPx(), first)
            drawCircle(colors.netEdge, postRadius.toPx(), last)
        },
    )
}

/** The square plate with the white line inside it, on which [content] lies. */
@Composable
private fun Plate(modifier: Modifier, content: @Composable () -> Unit) {
    val colors = StoerspielTheme.colors
    Box(
        modifier
            .background(colors.table)
            .padding(StoerspielTheme.dimensions.tableInset)
            .border(LINE, colors.tableLine),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.tableLine) { content() }
    }
}

/** Tisch of the design system: a table seen from above, the net between two parts. At most one large one per screen. */
@Composable
fun TableCard(
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    val inset = StoerspielTheme.dimensions.tableInset
    Plate(modifier) {
        Column(Modifier.fillMaxWidth().padding(LINE + CONTENT_PADDING)) {
            top()
            Net(
                vertical = false,
                Modifier
                    .padding(vertical = CONTENT_PADDING)
                    .fillMaxWidth()
                    .overhang(horizontal = CONTENT_PADDING + LINE + inset + NET_REACH)
                    .height(StoerspielTheme.dimensions.netHeight),
            )
            bottom()
        }
    }
}

/**
 * KennzahlenTisch of the design system: a table lying across, with the figures of a plan.
 *
 * @param details number and word, such as "6" to "exercises"
 * @param numberWeight of all numbers instead of the one of the design system (design-projekt.md, Schrift)
 */
@Composable
fun FiguresTable(
    figure: String,
    figureLabel: String,
    details: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    numberWeight: FontWeight? = null,
) {
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    val dimensions = StoerspielTheme.dimensions
    Plate(modifier) {
        Box(Modifier.fillMaxWidth().padding(LINE)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(dimensions.space4, dimensions.space3)) {
                    Text(figure, style = typography.figure.weighing(numberWeight))
                    Text(figureLabel.uppercase(), color = colors.tableMute, style = typography.label)
                }
                Column(
                    Modifier.weight(1f).padding(start = dimensions.space6, end = dimensions.space4),
                    verticalArrangement = Arrangement.spacedBy(dimensions.space1),
                ) {
                    for ((number, word) in details) {
                        Row(horizontalArrangement = Arrangement.spacedBy(dimensions.space1)) {
                            Text(number, Modifier.alignByBaseline(), style = typography.index.weighing(numberWeight))
                            Text(word, Modifier.alignByBaseline(), style = typography.bodySmall)
                        }
                    }
                }
            }
            Net(
                vertical = true,
                Modifier
                    .matchParentSize()
                    .wrapContentWidth()
                    .width(dimensions.netHeight)
                    .fillMaxHeight()
                    .overhang(vertical = LINE + dimensions.tableInset + SIDEWAYS_NET_REACH),
            )
        }
    }
}

private fun TextStyle.weighing(weight: FontWeight?) = if (weight == null) this else copy(fontWeight = weight)

/** MiniTisch of the design system, the symbol before a plan. Decoration only. */
@Composable
fun MiniTable(modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    Canvas(modifier.size(30.dp, 36.dp)) {
        fun at(x: Float, y: Float) = Offset(x.dp.toPx(), y.dp.toPx())
        fun sized(width: Float, height: Float) = Size(width.dp.toPx(), height.dp.toPx())
        drawRect(colors.table, at(4f, 0f), sized(22f, 36f))
        drawRect(colors.tableLine, at(6.5f, 2.5f), sized(17f, 31f), style = Stroke(1.dp.toPx()))
        drawLine(colors.tableLine, at(15f, 2.5f), at(15f, 33.5f), 0.5.dp.toPx())
        drawRect(colors.net, at(1.5f, 16.75f), sized(27f, 2.5f))
        drawRect(colors.netEdge, at(1.5f, 16.75f), sized(27f, 2.5f), style = Stroke(0.6.dp.toPx()))
        drawCircle(colors.netEdge, 2.dp.toPx(), at(2f, 18f))
        drawCircle(colors.netEdge, 2.dp.toPx(), at(28f, 18f))
    }
}
