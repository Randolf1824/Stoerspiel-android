// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.diagram

import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.ArrowPath
import de.rholab.stoerspiel.core.diagram.BallFlight
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.NUMBER_RADIUS
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.diagram.ballHalfWidth
import de.rholab.stoerspiel.core.diagram.ballLabel
import de.rholab.stoerspiel.core.diagram.labelSpot
import de.rholab.stoerspiel.core.diagram.numberSpots
import de.rholab.stoerspiel.core.diagram.path
import de.rholab.stoerspiel.core.diagram.toVec
import de.rholab.stoerspiel.core.diagram.viewBounds
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke as StrokeKind
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielColors
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** The part of the table and its surroundings that a diagram needs (SPEC 4.5). */
fun viewOf(diagram: Diagram): Bounds = viewBounds(diagram)

/** Distance of the line for side spin from its arrow, in centimetres. */
internal const val SIDE_DISTANCE = 6.0

internal const val BALL_TAG = "diagram-ball"

/** In centimetres. */
private const val HEAD_BEYOND = 0.25

/** In centimetres, clearly smaller than the circle of a number. */
private const val BALL_RADIUS = 5f

/** Every drawing carries this tag, whether it has something to say or not. */
internal const val DIAGRAM_VIEW = "diagramView"

/**
 * The drawing of an exercise, seen from above (Diagramm of the design system). Also the thumbnail in lists: with
 * [detail] off there are no numbers, badges or letters, and the lines are stronger.
 *
 * @param view a fixed part to show, so that the builder does not jump while drawing
 * @param grips marks the ends of the arrows, where they can be taken
 * @param animated a ball flies along the arrows (SPEC 6.3)
 * @param ballTime shows the ball as it is this many milliseconds after its start, without moving
 */
@Composable
fun DiagramView(
    diagram: Diagram,
    modifier: Modifier = Modifier,
    detail: Boolean = true,
    view: Bounds? = null,
    grips: Boolean = false,
    animated: Boolean = false,
    ballTime: Long? = null,
) {
    val colors = StoerspielTheme.colors
    val description = stringResource(Res.string.diagram_description, diagram.arrows.size)
    val badges = if (detail) diagram.arrows.map { badge(it.hand, it.stroke) } else emptyList()
    val loose = if (detail) diagram.strokes.map { badge(it.hand, it.stroke) } else emptyList()
    val measurer = rememberTextMeasurer()
    // The bundled Archivo: with the font of the system, boxes would be of another size on every machine.
    val family = StoerspielTheme.typography.body.fontFamily
    // Lists hold hundreds of thumbnails: the curves are worked out once for each diagram.
    val paths = remember(diagram) { diagram.arrows.map { it.path() } }
    val bounds = view ?: remember(diagram) { viewOf(diagram) }
    // A list shows an empty table for an exercise without a drawing; there is nothing to say about it.
    val empty = diagram.arrows.isEmpty() && diagram.strokes.isEmpty() && diagram.markers.isEmpty()
    Box(modifier.clipToBounds().testTag(DIAGRAM_VIEW).semantics { if (!empty) contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            val viewport = DiagramViewport(size, bounds)
            drawTable(viewport, colors)
            drawDiagram(diagram, paths, viewport, colors, if (detail) Labels(measurer, family, badges, loose) else null)
            if (grips) {
                paths.forEach { path ->
                    for (end in listOf(path.start, path.end)) {
                        val centre = viewport.toScreen(end)
                        drawCircle(colors.tableLine, 6.dp.toPx(), centre)
                        drawCircle(LightColors.ink, 6.dp.toPx(), centre, style = Stroke(1.5.dp.toPx()))
                    }
                }
            }
        }
        // With "remove animations" of the system there is no ball.
        val still = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (ballTime != null || animated && !still) Ball(diagram, bounds, ballTime)
    }
}

/**
 * The ball on its own layer, so that only it is drawn again in every frame. The time is read while drawing.
 */
@Composable
private fun Ball(diagram: Diagram, bounds: Bounds, fixedTime: Long?) {
    val flight = remember(diagram) { BallFlight.of(diagram) }
    var time by remember { mutableLongStateOf(-1L) }
    if (fixedTime == null) {
        LaunchedEffect(flight) {
            var start = -1L
            while (true) {
                withInfiniteAnimationFrameMillis {
                    if (start < 0) start = it
                    time = it - start
                }
            }
        }
    }
    Canvas(Modifier.fillMaxSize().testTag(BALL_TAG)) {
        val now = fixedTime ?: time
        if (now < 0) return@Canvas
        val viewport = DiagramViewport(size, bounds)
        val centre = viewport.toScreen(flight.ballAt(now) ?: return@Canvas)
        drawCircle(LightColors.tableLine, BALL_RADIUS * viewport.scale, centre)
        drawCircle(LightColors.ink, BALL_RADIUS * viewport.scale, centre, style = Stroke(1.2f * viewport.scale))
    }
}

/** What only the large drawing shows: texts. */
internal class Labels(
    val measurer: TextMeasurer,
    val family: FontFamily?,
    val badges: List<String?>,
    val strokes: List<String?>,
)

/** "FH-T": hand and stroke in short, as far as they are given (SPEC 4.5). */
@Composable
internal fun badge(hand: Hand?, stroke: StrokeKind?): String? {
    val hand = hand?.let { stringResource(it.short) }
    val stroke = stroke?.let { stringResource(it.short) }
    return listOfNotNull(hand, stroke).joinToString("-").ifEmpty { null }
}

internal fun DrawScope.drawTable(viewport: DiagramViewport, colors: StoerspielColors) {
    val cm = viewport.scale
    fun at(x: Double, y: Double) = viewport.toScreen(Vec(x, y))
    val topLeft = at(-76.0, 137.0)
    val table = Size(152 * cm, 274 * cm)
    drawRect(colors.table, topLeft, table)
    drawRect(colors.tableLine, topLeft, table, style = Stroke(2.5f * cm))
    for (x in listOf(-0.8, 0.8)) {
        drawLine(colors.tableLine, at(x, 137.0), at(x, -137.0), 0.6f * cm, alpha = 0.7f)
    }
    val net = at(-92.0, 3.0)
    drawRect(colors.net, net, Size(184 * cm, 6 * cm))
    drawRect(colors.netEdge, net, Size(184 * cm, 6 * cm), style = Stroke(1.2f * cm))
    for (x in listOf(-94.0, 94.0)) drawCircle(colors.netEdge, 7 * cm, at(x, 0.0))
}

internal fun DrawScope.drawDiagram(
    diagram: Diagram,
    paths: List<ArrowPath>,
    viewport: DiagramViewport,
    colors: StoerspielColors,
    labels: Labels?,
) {
    // In a thumbnail a line of 3 cm would be too thin to see.
    val width = if (labels == null) maxOf(5f * viewport.scale, 1f) else 3f * viewport.scale
    diagram.arrows.forEachIndexed { index, arrow -> drawArrow(arrow, paths[index], viewport, colors, width) }
    for (marker in diagram.markers) {
        val centre = viewport.toScreen(marker.pos.toVec())
        drawCircle(colors.tableLine, 11 * viewport.scale, centre)
        if (labels != null) {
            drawCentred(labels, marker.label, centre, LightColors.ink, 11f * viewport.scale)
        }
    }
    if (labels == null) return
    // Numbers and badges lie on top of all lines.
    val numbers = diagram.numberSpots()
    diagram.arrows.forEachIndexed { index, arrow ->
        labels.badges[index]?.let {
            drawBadge(labels, it, viewport.toScreen(paths[index].labelSpot()), viewport)
        }
        val number = arrow.ballLabel() ?: return@forEachIndexed
        val centre = viewport.toScreen(checkNotNull(numbers[index]))
        // A circle, drawn out to a capsule for "3–4".
        val radius = NUMBER_RADIUS.toFloat() * viewport.scale
        val half = ballHalfWidth(number).toFloat() * viewport.scale
        val topLeft = centre - Offset(half, radius)
        val box = Size(2 * half, 2 * radius)
        drawRoundRect(colors.tableLine, topLeft, box, CornerRadius(radius))
        drawRoundRect(LightColors.ink, topLeft, box, CornerRadius(radius), style = Stroke(viewport.scale))
        drawCentred(labels, number, centre, LightColors.ink, 11f * viewport.scale)
    }
    diagram.strokes.forEachIndexed { index, stroke ->
        labels.strokes[index]?.let {
            drawBadge(labels, it, viewport.toScreen(stroke.pos.toVec()), viewport)
        }
    }
}

internal fun DrawScope.drawArrow(
    arrow: Arrow,
    path: ArrowPath,
    viewport: DiagramViewport,
    colors: StoerspielColors,
    width: Float,
) {
    // Colour and pattern together carry the spin, so that it can be told without colours (SPEC 4.5).
    val colour = when {
        Spin.TOP in arrow.spin -> colors.spinTop
        Spin.BACK in arrow.spin -> colors.spinBack
        else -> colors.spinNone
    }
    val pattern = when {
        Spin.TOP in arrow.spin -> null
        Spin.BACK in arrow.spin -> PathEffect.dashPathEffect(floatArrayOf(3.3f * width, 2.3f * width))
        else -> PathEffect.dashPathEffect(floatArrayOf(0.1f, 2.3f * width))
    }
    val start = viewport.toScreen(path.start)
    val control = viewport.toScreen(path.control)
    val end = viewport.toScreen(path.end)
    val line = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(control.x, control.y, end.x, end.y)
    }
    drawPath(line, colour, style = Stroke(width, cap = StrokeCap.Round, pathEffect = pattern))
    if (Spin.SIDE in arrow.spin) {
        val beside = Path()
        path.beside(SIDE_DISTANCE).map(viewport::toScreen).forEachIndexed { index, point ->
            if (index == 0) beside.moveTo(point.x, point.y) else beside.lineTo(point.x, point.y)
        }
        drawPath(beside, colors.spinSide, style = Stroke(width * 0.7f, cap = StrokeCap.Round))
    }
    val length = 4.0 * width / viewport.scale
    // The head at the bounce point has its tip a little beyond it.
    drawHead(path.end, path.direction(1.0), length, viewport, colour)
    if (arrow.both) {
        val outward = path.direction(0.0) * -1.0
        drawHead(path.start, outward, length, viewport, colour)
    }
}

private fun DrawScope.drawHead(at: Vec, direction: Vec, length: Double, viewport: DiagramViewport, colour: Color) {
    if (direction == Vec(0.0, 0.0)) return
    val tip = at + direction * (length * HEAD_BEYOND)
    val back = tip - direction * length
    val half = direction.left() * (length * 0.5)
    val head = Path().apply {
        val points = listOf(tip, back + half, back - half).map(viewport::toScreen)
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    drawPath(head, colour)
}

private fun DrawScope.textStyle(family: FontFamily?, colour: Color, pixels: Float) =
    TextStyle(color = colour, fontSize = pixels.toSp(), fontFamily = family, fontWeight = FontWeight.SemiBold)

private fun DrawScope.drawCentred(labels: Labels, text: String, centre: Offset, colour: Color, pixels: Float) {
    val layout = labels.measurer.measure(text, textStyle(labels.family, colour, pixels))
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private fun DrawScope.drawBadge(labels: Labels, text: String, centre: Offset, viewport: DiagramViewport) {
    val layout = labels.measurer.measure(text, textStyle(labels.family, LightColors.ink, 10f * viewport.scale))
    val box = Size(layout.size.width + 8 * viewport.scale, layout.size.height + 2 * viewport.scale)
    val topLeft = centre - Offset(box.width / 2, box.height / 2)
    drawRect(LightColors.tableLine, topLeft, box)
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}
