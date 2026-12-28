// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlinx.coroutines.launch

/** Closes the sheet with its movement, then runs the given step. */
fun interface SheetCloser {
    fun close(then: () -> Unit)
}

/**
 * EinstellSheet of the design system: slides up from the bottom over `scrim`, `overlay` with 10 dp top corners and a
 * grip, no shadow. A swipe down, a tap on the scrim and Back close it without taking anything over ([onDismiss]).
 * The content gets a [SheetCloser], so that a choice lets the sheet slide out before it takes effect.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(SheetCloser) -> Unit) {
    val colors = StoerspielTheme.colors
    // Always fully open: a sheet that stops half way hides its button.
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val closer = SheetCloser { then ->
        scope.launch { state.hide() }.invokeOnCompletion {
            then()
            onDismiss()
        }
    }
    val shape = RoundedCornerShape(topStart = SHEET_RADIUS, topEnd = SHEET_RADIUS)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = shape,
        containerColor = colors.overlay,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = { SheetHandle() },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = StoerspielTheme.dimensions.space6, end = StoerspielTheme.dimensions.space6)
                .padding(bottom = SHEET_BOTTOM),
        ) {
            content(closer)
        }
    }
}

/**
 * Grip at the top of a sheet, 36 × 4 dp, 8 dp from the edge. Drawn inside the sheet, as is the 1 dp edge in
 * `overlay-edge` along the top (in light mode it has the colour of the surface).
 */
@Composable
private fun SheetHandle() {
    val edge = StoerspielTheme.colors.overlayEdge
    Box(
        Modifier.fillMaxWidth().drawBehind {
            val inset = SHEET_RADIUS.toPx()
            drawLine(edge, Offset(inset, 0f), Offset(size.width - inset, 0f), strokeWidth = 1.dp.toPx())
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier.padding(top = 8.dp, bottom = 18.dp).size(36.dp, 4.dp)
                .background(StoerspielTheme.colors.handle, RoundedCornerShape(2.dp)),
        )
    }
}

/**
 * The head of a sheet: an optional `label` line in capitals, the title, an optional `meta` line.
 *
 * @param action a button at the end of the line of the title
 */
@Composable
fun SheetHeader(title: String, label: String? = null, meta: String? = null, action: (@Composable () -> Unit)? = null) {
    if (label != null) {
        Text(
            label.uppercase(),
            style = StoerspielTheme.typography.label,
            color = StoerspielTheme.colors.mute,
        )
        Spacer(Modifier.height(4.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).asHeading(), style = StoerspielTheme.typography.section)
        action?.invoke()
    }
    if (meta != null) {
        Spacer(Modifier.height(4.dp))
        Text(meta, style = StoerspielTheme.typography.meta, color = StoerspielTheme.colors.mute)
    }
    Spacer(Modifier.height(StoerspielTheme.dimensions.space5))
}

/** The underlined text button below the main button of a sheet, in `mute`. */
@Composable
fun SheetTextButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = StoerspielTheme.dimensions.touchMin)
            .clip(StoerspielTheme.shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = StoerspielTheme.typography.bodySmall,
            color = StoerspielTheme.colors.mute,
            textDecoration = TextDecoration.Underline,
        )
    }
}

private val SHEET_RADIUS = 10.dp
private val SHEET_BOTTOM = 30.dp
