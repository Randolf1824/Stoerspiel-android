// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.components.PageHeader
import de.rholab.stoerspiel.ui.components.feltToggle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.diagram.Grip
import de.rholab.stoerspiel.core.diagram.Tool
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.diagram.gripAt
import de.rholab.stoerspiel.core.diagram.itemAt
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.ui.components.OutlineButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.diagram.DiagramView
import de.rholab.stoerspiel.ui.diagram.DiagramViewport
import de.rholab.stoerspiel.ui.diagram.viewOf
import de.rholab.stoerspiel.ui.icons.ArrowToolIcon
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.icons.InfoIcon
import de.rholab.stoerspiel.ui.icons.RedoIcon
import de.rholab.stoerspiel.ui.icons.SelectIcon
import de.rholab.stoerspiel.ui.icons.StrokeToolIcon
import de.rholab.stoerspiel.ui.icons.UndoIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal const val CANVAS_TAG = "diagram-canvas"

// Where something added without a gesture appears; "Position" moves it from there.
private val NEW_ARROW_FROM = Vec(0.0, -100.0)
private val NEW_ARROW_TO = Vec(0.0, 80.0)
private val NEW_STROKE = Vec(0.0, -100.0)


/** How near a finger has to be to take something, on the screen, so that it works at every zoom. */
private val REACH = 24.dp

/** A new arrow that starts this near an end of another one starts there. */
private val ARROW_SNAP = 18.dp

/** The part the builder shows: the table with room behind it, or more if the drawing needs it. */
internal fun builderBounds(diagram: Diagram): Bounds {
    val drawn = viewOf(diagram)
    val x = maxOf(drawn.right, 105.0)
    val y = maxOf(drawn.top, 180.0)
    return Bounds(0.0 - x, 0.0 - y, x, y)
}

private val Tool.icon: ImageVector
    get() = when (this) {
        Tool.SELECT -> SelectIcon
        Tool.ARROW -> ArrowToolIcon
        Tool.STROKE -> StrokeToolIcon
        Tool.DELETE -> BinIcon
    }

private val Tool.label: StringResource
    get() = when (this) {
        Tool.SELECT -> Res.string.builder_select
        Tool.ARROW -> Res.string.builder_arrow
        Tool.STROKE -> Res.string.builder_stroke
        Tool.DELETE -> Res.string.builder_delete
    }

private val Tool.hint: StringResource
    get() = when (this) {
        Tool.SELECT -> Res.string.builder_hint_select
        Tool.ARROW -> Res.string.builder_hint_arrow
        Tool.STROKE -> Res.string.builder_hint_stroke
        Tool.DELETE -> Res.string.builder_hint_delete
    }

/**
 * The diagram builder (SPEC 6.3): tools, the table and "Done". Every change is reported as a new [DiagramEdit]; only
 * the line under the finger is kept here.
 */
@Composable
fun DiagramBuilderScreen(edit: DiagramEdit, onEdit: (DiagramEdit) -> Unit, onDone: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    // Fixed while the page is open, so that the table does not jump when something is drawn beside it.
    val view = remember { builderBounds(edit.diagram) }
    var preview by remember { mutableStateOf<Diagram?>(null) }
    var legend by rememberSaveable { mutableStateOf(false) }
    // The size of the drawing: the position buttons keep to what can be seen, as the finger does.
    var canvas by remember { mutableStateOf(IntSize.Zero) }
    val current by rememberUpdatedState(edit)
    val report by rememberUpdatedState(onEdit)
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = dimensions.pageTop),
    ) {
        PageHeader(stringResource(Res.string.builder_title), onDone)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dimensions.space6).padding(top = dimensions.space2),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (tool in Tool.entries) {
                ToolButton(tool.icon, stringResource(tool.label), edit.tool == tool) { onEdit(edit.withTool(tool)) }
            }
            ToolButton(UndoIcon, stringResource(Res.string.builder_undo), enabled = edit.canUndo) { onEdit(edit.undo()) }
            ToolButton(RedoIcon, stringResource(Res.string.builder_redo), enabled = edit.canRedo) { onEdit(edit.redo()) }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dimensions.space6).padding(top = dimensions.space2),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
        ) {
            Toggle(stringResource(Res.string.builder_numbers), edit.numbered, Modifier.weight(1f)) {
                onEdit(edit.withNumbers(!edit.numbered))
            }
            Toggle(stringResource(Res.string.builder_grid_short), edit.snap, Modifier.weight(1f)) {
                onEdit(edit.withSnap(!edit.snap))
            }
        }
        // Two lines, so that the drawing does not move when the tool changes.
        Text(
            stringResource(edit.tool.hint),
            Modifier.padding(horizontal = dimensions.space6, vertical = dimensions.space2),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.bodySmall,
            minLines = 2,
        )
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        val table = stringResource(Res.string.builder_table)
        val addArrow = stringResource(Res.string.builder_add_arrow)
        val addStroke = stringResource(Res.string.builder_add_stroke)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            DiagramView(
                preview ?: edit.diagram,
                Modifier.fillMaxSize().testTag(CANVAS_TAG).onSizeChanged { canvas = it }
                    .semantics {
                        contentDescription = table
                        customActions = listOf(
                            CustomAccessibilityAction(addArrow) {
                                onEdit(current.addArrow(NEW_ARROW_FROM, NEW_ARROW_TO, view))
                                true
                            },
                            CustomAccessibilityAction(addStroke) {
                                onEdit(current.placeAt(NEW_STROKE, view))
                                true
                            },
                        )
                    }
                    .pointerInput(view) {
                        awaitEachGesture {
                            drawingGesture(view, { current }, { preview = it }) { report(it) }
                        }
                    },
                view = view,
                grips = edit.tool == Tool.SELECT || edit.tool == Tool.ARROW,
                // Nothing moves while something is drawn or a window lies over the table.
                animated = preview == null && edit.selected == null && edit.placing == null && !legend,
            )
            AccessibleItems(edit, view, onEdit, Modifier.matchParentSize())
        }
        BuilderBar(onLegend = { legend = true }, onDone = onDone)
    }
    when (val selected = edit.selected) {
        is DiagramItem.ArrowItem -> ArrowSheet(edit, selected.index, visibleBounds(canvas, view), onEdit)
        // A marker from a file can be moved and deleted, it has no settings.
        is DiagramItem.StrokeItem -> StrokeSheet(edit, selected.index, visibleBounds(canvas, view), onEdit)
        is DiagramItem.MarkerItem, null -> Unit
    }
    if (edit.placing != null) StrokeSheet(edit, null, visibleBounds(canvas, view), onEdit)
    if (legend) LegendSheet { legend = false }
}

/** "Legend" and the main action, at the lower edge like "Save" in the editors. */
@Composable
private fun BuilderBar(onLegend: () -> Unit, onDone: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxWidth().background(StoerspielTheme.colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        HorizontalDivider(color = StoerspielTheme.colors.rule)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = dimensions.space6, vertical = dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlineButton(stringResource(Res.string.legend_button), InfoIcon, onLegend, Modifier.height(56.dp))
            PrimaryButton(stringResource(Res.string.editor_done), onDone, Modifier.weight(1f))
        }
    }
}

/** How one finger moved until it was lifted; `onDrag` hears of it once it is more than a tap. */
private suspend fun AwaitPointerEventScope.follow(down: PointerInputChange, onDrag: (PointerInputChange) -> Unit): Offset? {
    var dragged = false
    var end = down.position
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        end = change.position
        if ((end - down.position).getDistance() > viewConfiguration.touchSlop) dragged = true
        if (dragged && change.pressed) onDrag(change)
        event.changes.forEach { it.consume() }
        if (!change.pressed) break
    }
    return end.takeIf { dragged }
}

/** What the drawing of [size] shows of the table: more than [view], which only has to fit into it. */
private fun visibleBounds(size: IntSize, view: Bounds): Bounds {
    if (size.width == 0 || size.height == 0) return view
    val viewport = DiagramViewport(Size(size.width.toFloat(), size.height.toFloat()), view)
    val topLeft = viewport.toCm(Offset.Zero)
    val bottomRight = viewport.toCm(Offset(size.width.toFloat(), size.height.toFloat()))
    return Bounds(topLeft.x, bottomRight.y, bottomRight.x, topLeft.y)
}

/**
 * From the first press on the table until nothing more follows. A tap waits for a moment before it counts: a second
 * press nearby that is dragged draws an arrow instead, with every tool (SPEC 6.3).
 */
private suspend fun AwaitPointerEventScope.drawingGesture(
    view: Bounds,
    current: () -> DiagramEdit,
    preview: (Diagram?) -> Unit,
    report: (DiagramEdit) -> Unit,
) {
    var down = awaitFirstDown()
    // What the screen knows, and what this gesture has made of it until the screen has it back.
    var known = current()
    var edit = known
    fun latest(): DiagramEdit {
        val screen = current()
        if (screen !== known) {
            known = screen
            edit = screen
        }
        return edit
    }
    val viewport = DiagramViewport(Size(size.width.toFloat(), size.height.toFloat()), view)
    val radius = (REACH.toPx() / viewport.scale).toDouble()
    // Only what can be seen can be taken again.
    val visible = visibleBounds(size, view)
    fun apply(next: DiagramEdit) {
        if (next != edit) report(next)
        edit = next
    }
    val snap = (ARROW_SNAP.toPx() / viewport.scale).toDouble()
    fun arrow(from: Offset, to: Offset) = edit.addArrow(viewport.toCm(from), viewport.toCm(to), visible, snap)

    while (true) {
        val start = viewport.toCm(down.position)
        val from = down.position
        val held = if (edit.tool == Tool.SELECT) edit.diagram.itemAt(start, radius) else null
        val grip = if (held is DiagramItem.ArrowItem) edit.diagram.gripAt(held.index, start, radius) else Grip.WHOLE
        val moved = follow(down) { change ->
            val by = viewport.toCm(change.position) - start
            when {
                edit.tool == Tool.ARROW -> preview(arrow(from, change.position).diagram)
                held != null -> preview(edit.moved(held, grip, by, visible))
            }
        }
        preview(null)
        // Buttons may have been used meanwhile: everything that follows builds on that.
        latest()
        if (moved != null) {
            when {
                edit.tool == Tool.ARROW -> apply(arrow(from, moved))
                held != null -> apply(edit.move(held, grip, viewport.toCm(moved) - start, visible))
            }
            return
        }
        val tool = edit.tool
        // The tap means what it meant when it was made, on the drawing as it is when it counts.
        fun tap() {
            val now = latest()
            apply(now.copy(tool = tool).tapped(start, radius, visible).copy(tool = now.tool))
        }
        val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
            awaitFirstDown(requireUnconsumed = false)
        }
        if (second == null) {
            tap()
            return
        }
        if ((second.position - from).getDistance() > REACH.toPx() * 2) {
            tap()
            down = second
            continue
        }
        val end = follow(second) { preview(arrow(second.position, it.position).diagram) }
        preview(null)
        latest()
        if (end != null) apply(arrow(second.position, end)) else tap()
        return
    }
}

private fun DiagramEdit.tapped(at: Vec, radius: Double, visible: Bounds): DiagramEdit = when (tool) {
    Tool.ARROW -> this
    // On a box that is there already: change it. Anywhere else: a new one.
    Tool.STROKE -> diagram.itemAt(at, radius).let { if (it is DiagramItem.StrokeItem) select(it) else placeAt(at, visible) }
    // A marker from a file has nothing to set.
    Tool.SELECT -> select(diagram.itemAt(at, radius).takeUnless { it is DiagramItem.MarkerItem })
    Tool.DELETE -> diagram.itemAt(at, radius)?.let { delete(it) } ?: this
}

/** On or off, with its name: a border and a tick while on. */
@Composable
private fun Toggle(name: String, on: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = StoerspielTheme.colors
    val shape = StoerspielTheme.shape
    Row(
        modifier.height(StoerspielTheme.dimensions.touchMin)
            .clip(shape)
            .border(if (on) 1.5.dp else 1.dp, if (on) colors.ink else colors.rule, shape)
            .toggleable(on, null, RowPressIndication, role = Role.Switch, onValueChange = feltToggle { onToggle() }),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) Icon(CheckIcon, contentDescription = null, Modifier.padding(end = 6.dp).size(16.dp))
        Text(name, style = StoerspielTheme.typography.bodySmall)
    }
}

/** A tool: 48 dp, filled while chosen. */
@Composable
private fun ToolButton(
    icon: ImageVector,
    name: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = StoerspielTheme.colors
    val shape = StoerspielTheme.shape
    Box(
        Modifier.size(StoerspielTheme.dimensions.touchMin)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(if (selected) colors.buttonBg else colors.bg)
            .border(1.dp, if (selected) colors.buttonBg else colors.rule, shape)
            .selectable(selected, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = name, Modifier.size(22.dp), tint = if (selected) colors.buttonFg else colors.ink)
    }
}
