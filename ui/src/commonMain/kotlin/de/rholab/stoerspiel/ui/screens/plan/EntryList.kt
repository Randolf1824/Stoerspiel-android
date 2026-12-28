// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.resources.entry_delete
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.rholab.stoerspiel.ui.icons.GripIcon
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.entry_move_down
import de.rholab.stoerspiel.ui.resources.entry_move_up
import de.rholab.stoerspiel.ui.resources.plan_entry_missing
import de.rholab.stoerspiel.ui.resources.plan_entry_pause
import de.rholab.stoerspiel.ui.resources.plan_entry_single
import de.rholab.stoerspiel.ui.resources.plan_entry_switch
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val LIFT = 10.dp
private val GAP_HEIGHT = 56.dp
private val EDGE = 72.dp
private const val SCROLL_STEP = 8f
private const val LARGE_TYPE = 1.3f

/** Test tag of the drag handle of an entry, followed by its index. */
internal const val HANDLE_TAG = "plan-entry-handle-"

/** Which entry is dragged and how far; [target] is the place it would take if dropped now. */
private class Drag {
    var from by mutableStateOf<Int?>(null)
    var distance by mutableFloatStateOf(0f)
    val heights = mutableStateMapOf<Int, Int>()

    // Number of entries; heights of entries that are gone stay in the map.
    var count = 0

    // The dragged row has been let go and is moving into its place.
    var settling by mutableStateOf(false)

    fun target(): Int {
        val start = from ?: return 0
        var index = start
        var rest = distance
        // A neighbour is passed as soon as the dragged row covers more than half of it.
        while (rest > 0 && index + 1 < count && index + 1 in heights && rest > heights.getValue(index + 1) / 2) {
            rest -= heights.getValue(++index)
        }
        while (rest < 0 && index - 1 in heights && -rest > heights.getValue(index - 1) / 2) {
            rest += heights.getValue(--index)
        }
        return index
    }

    /** How far the row at [index] steps aside. */
    fun shift(index: Int): Float {
        val start = from ?: return 0f
        val height = heights[start] ?: return 0f
        val end = target()
        return when (index) {
            in (start + 1)..end -> -height.toFloat()
            in end until start -> height.toFloat()
            else -> 0f
        }
    }

    /** Distance from the old place of the dragged row to the place it would take. */
    fun gap(): Int {
        val start = from ?: return 0
        val end = target()
        return if (end > start) {
            (start + 1..end).sumOf { heights[it] ?: 0 }
        } else {
            -(end until start).sumOf { heights[it] ?: 0 }
        }
    }

    fun end() {
        from = null
        distance = 0f
        settling = false
    }
}

/**
 * The entries of the plan. An entry is moved by its handle (component "Ziehen" of the design system); a tap opens
 * its sheet. Screen readers move it with "Move up" and "Move down".
 *
 * @param scroll scrolls the page while an entry is dragged to the edge of [viewport]
 * @param onDragging tells when a row is picked up and put down, so that the page can lock its scrolling
 */
@Composable
internal fun EntryList(
    rows: List<PlanEntryRow>,
    scroll: ScrollState,
    viewport: () -> Rect,
    onDragging: (Boolean) -> Unit,
    onAction: (PlanEditorAction) -> Unit,
) {
    val drag = remember { Drag() }
    // The order as it is shown: a dropped entry stays in its new place until the new state arrives.
    var shown by remember(rows) { mutableStateOf(rows) }
    val scope = rememberCoroutineScope()
    val lift = with(LocalDensity.current) { LIFT.toPx() }
    val report by rememberUpdatedState(onAction)

    // Lets the dragged row glide into the gap, and only then takes over the new order.
    fun settle(to: Int) {
        val from = drag.from ?: return
        val rest = drag.gap() + lift
        drag.settling = true
        scope.launch {
            animate(drag.distance, if (to == from) lift else rest, animationSpec = StoerspielMotion.select()) { it, _ ->
                drag.distance = it
            }
            if (to != from) {
                shown = shown.moved(from, to)
                report(PlanEditorAction.MoveEntry(from, to))
            }
            drag.end()
        }
    }
    // Window position of the middle of the dragged row, without the scrolling that happens under it.
    var finger by remember { mutableFloatStateOf(0f) }
    // Where the finger was when the row was picked up: the page only follows towards where it has moved.
    var grabbed by remember { mutableFloatStateOf(0f) }
    val edge = with(LocalDensity.current) { EDGE.toPx() }
    // Where the whole list is in the window, also the part that is scrolled away.
    var listTop by remember { mutableFloatStateOf(0f) }
    var listBottom by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(drag.from, drag.settling) {
        while (drag.from != null && !drag.settling) {
            withFrameNanos { }
            val area = viewport()
            // Until the end of the list is in view: there is nowhere to drop beyond it.
            // A row picked up close to an edge does not move the page by being held or pulled away from it.
            val step = when {
                finger < area.top + edge && finger < grabbed && listTop < area.top ->
                    -minOf(SCROLL_STEP, area.top - listTop)
                finger > area.bottom - edge && finger > grabbed && listBottom > area.bottom ->
                    minOf(SCROLL_STEP, listBottom - area.bottom)
                else -> 0f
            }
            if (step != 0f) drag.distance += scroll.scrollBy(step)
        }
    }

    drag.count = shown.size
    // The page must not be scrolled by a touch while a row is held.
    val dragging = drag.from != null
    val tellDragging by rememberUpdatedState(onDragging)
    LaunchedEffect(dragging) { tellDragging(dragging) }
    // While dragging, the list lies above what follows it on the page, so that the dragged row does too.
    Column(
        Modifier.zIndex(if (drag.from == null) 0f else 1f).onGloballyPositioned {
            listTop = it.positionInWindow().y
            listBottom = listTop + it.size.height
        },
    ) {
        shown.forEachIndexed { index, row ->
            key(index) {
                EntryItem(
                    row = row,
                    index = index,
                    last = index == shown.lastIndex,
                    drag = drag,
                    onFinger = {
                        finger = it
                        grabbed = it
                    },
                    onMoveFinger = { finger += it },
                    onDrop = ::settle,
                    onAction = onAction,
                )
            }
        }
    }
}

@Composable
private fun EntryItem(
    row: PlanEntryRow,
    index: Int,
    last: Boolean,
    drag: Drag,
    onFinger: (Float) -> Unit,
    onMoveFinger: (Float) -> Unit,
    onDrop: (to: Int) -> Unit,
    onAction: (PlanEditorAction) -> Unit,
) {
    val colors = StoerspielTheme.colors
    val dimensions = StoerspielTheme.dimensions
    val haptics = LocalHapticFeedback.current
    val dragged = drag.from == index
    var middle by remember { mutableFloatStateOf(0f) }
    val report by rememberUpdatedState(onAction)
    val up = stringResource(Res.string.entry_move_up)
    val down = stringResource(Res.string.entry_move_down)

    // The gestures outlive a recomposition, so they read the values of now.
    val at by rememberUpdatedState(index)
    val settle by rememberUpdatedState(onDrop)
    val start = {
        if (drag.from == null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onFinger(middle)
            drag.distance = 0f
            drag.from = at
        }
    }
    val move = { change: PointerInputChange, amount: Float ->
        change.consume()
        if (drag.from == at && !drag.settling) {
            val before = drag.target()
            drag.distance += amount
            onMoveFinger(amount)
            if (drag.target() != before) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    val drop = { if (drag.from == at && !drag.settling) settle(drag.target()) }
    val cancel = { if (drag.from == at && !drag.settling) settle(at) }
    val shift by animateFloatAsState(drag.shift(index), StoerspielMotion.select())

    Box(
        Modifier.fillMaxWidth()
            .zIndex(if (dragged) 1f else 0f)
            .onSizeChanged { drag.heights[index] = it.height }
            .onGloballyPositioned { middle = it.boundsInWindow().center.y },
    ) {
        if (dragged) {
            // The place where the entry would be dropped.
            val mute = colors.mute
            Box(
                Modifier.offset { IntOffset(0, drag.gap()) }.fillMaxWidth().heightIn(min = GAP_HEIGHT).drawBehind {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    drawRoundRect(
                        mute,
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = dash),
                    )
                },
            )
        }
        Column(
            Modifier.graphicsLayer {
                if (dragged) {
                    translationY = drag.distance - LIFT.toPx()
                } else {
                    translationY = if (drag.from == null) 0f else shift
                }
            }
                .then(
                    if (dragged) {
                        Modifier.background(colors.overlay, StoerspielTheme.shape)
                            .border(1.5.dp, colors.ink, StoerspielTheme.shape)
                    } else {
                        Modifier
                    },
                )
                .clickable(null, RowPressIndication) { report(PlanEditorAction.OpenEntry(index)) }
                .semantics {
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(up) {
                            report(PlanEditorAction.MoveEntry(index, index - 1))
                            true
                        }.takeIf { index > 0 },
                        CustomAccessibilityAction(down) {
                            report(PlanEditorAction.MoveEntry(index, index + 1))
                            true
                        }.takeIf { !last },
                    )
                },
        ) {
            val large = LocalDensity.current.fontScale > LARGE_TYPE
            // With large type the buttons stand below, so that the name keeps the width (SPEC 6.4).
            val buttons: @Composable () -> Unit = {
                val delete = stringResource(Res.string.entry_delete, row.title)
                Box(
                    Modifier.size(dimensions.touchMin)
                        .clip(StoerspielTheme.shape)
                        // Not while a row is held: the places would move under the finger.
                        .clickable(null, RowPressIndication, role = Role.Button) {
                            if (drag.from == null) report(PlanEditorAction.DeleteEntry(index))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(BinIcon, contentDescription = delete, Modifier.size(22.dp), tint = colors.mute)
                }
                Box(
                    Modifier.size(dimensions.touchMin)
                        // Screen readers have the actions of the row instead.
                        .testTag(HANDLE_TAG + index)
                        .pointerInput(index) {
                            detectDragGestures(
                                onDragStart = { start() },
                                onDrag = { change, amount -> move(change, amount.y) },
                                onDragEnd = { drop() },
                                onDragCancel = { cancel() },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(GripIcon, contentDescription = null, Modifier.size(22.dp), tint = colors.mute)
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = dimensions.space2),
                horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The long press covers everything but the handle: two gestures on one spot cancel each other.
                Row(
                    Modifier.weight(1f).pointerInput(index) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start() },
                            onDrag = { change, amount -> move(change, amount.y) },
                            onDragEnd = { drop() },
                            onDragCancel = { cancel() },
                        )
                    },
                    horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${row.number}",
                        Modifier.padding(start = if (dragged) dimensions.space2 else 0.dp).width(22.dp),
                        color = colors.accent,
                        style = StoerspielTheme.typography.index,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.title, style = StoerspielTheme.typography.body)
                        if (row.missing) {
                            Notice(stringResource(Res.string.plan_entry_missing))
                        } else {
                            Text(row.meta(), color = colors.mute, style = StoerspielTheme.typography.meta)
                        }
                        if (large) Text(row.duration ?: "–", style = StoerspielTheme.typography.body)
                    }
                    if (!large) Text(row.duration ?: "–", style = StoerspielTheme.typography.body)
                }
                if (!large) buttons()
            }
            if (large) Row(Modifier.align(Alignment.End)) { buttons() }
            if (!last && !dragged) HorizontalDivider(color = colors.rule)
        }
    }
}

/** "A ⇄ B · + 1:00 pause", or "One player" without a switch. */
@Composable
private fun PlanEntryRow.meta(): String {
    val players = stringResource(if (switch) Res.string.plan_entry_switch else Res.string.plan_entry_single)
    return if (pause == null) players else "$players · " + stringResource(Res.string.plan_entry_pause, pause)
}

/** The entries after the one at [from] was put to [to], numbered anew. */
private fun List<PlanEntryRow>.moved(from: Int, to: Int): List<PlanEntryRow> =
    toMutableList().apply { add(to, removeAt(from)) }.mapIndexed { index, row -> row.copy(number = index + 1) }
