// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.ui.theme.pressScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Dims the screen behind a dialog; `amount` is the opacity of `scrim` and changes while the dialog comes and goes. The
 * dim belongs to the window, so the platform provides this. Without it the window dims in its own way.
 */
val LocalDialogDim = staticCompositionLocalOf<(@Composable (amount: () -> Float) -> Unit)?> { null }

/** A button of an [AppDialog]. */
class DialogAction(
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** Felt on a tap: `Reject` where something is deleted (design system, Haptik). */
    val haptic: HapticFeedbackType? = null,
)

/**
 * RueckfrageDialog of the design system: [dismiss] on the left with a rule border, [confirm] on the right in the colour
 * of the main button; below each other if they do not fit side by side. Never red. A tap beside the dialog and Back
 * call [onDismissRequest].
 *
 * The caller keeps it in the composition and changes [visible], so that the dialog can also fade out: in 200 ms from
 * 95 to 100 %, out 150 ms, the dim linear with it. While it leaves, it takes no more taps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirm: DialogAction?,
    dismiss: DialogAction?,
    visible: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(StoerspielMotion.DIALOG_SCALE) }
    val dim = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) {
            shown = true
            scale.snapTo(StoerspielMotion.DIALOG_SCALE)
            val arrive = tween<Float>(
                StoerspielMotion.DIALOG_IN_MILLIS,
                easing = StoerspielMotion.easeEmphasizedDecelerate,
            )
            launch { alpha.animateTo(1f, arrive) }
            launch { scale.animateTo(1f, arrive) }
            launch { dim.animateTo(1f, tween(StoerspielMotion.DIALOG_IN_MILLIS, easing = LinearEasing)) }
        } else if (shown) {
            coroutineScope {
                launch {
                    alpha.animateTo(
                        0f,
                        tween(StoerspielMotion.DIALOG_OUT_MILLIS, easing = StoerspielMotion.easeStandardAccelerate),
                    )
                }
                launch { dim.animateTo(0f, tween(StoerspielMotion.DIALOG_OUT_MILLIS, easing = LinearEasing)) }
            }
            shown = false
        }
    }
    if (!visible && !shown) return

    val scrim = StoerspielTheme.colors.scrim.alpha
    val platformDim = LocalDialogDim.current
    val dimensions = StoerspielTheme.dimensions
    BasicAlertDialog(
        onDismissRequest = { if (visible) onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        platformDim?.invoke { scrim * dim.value }
        Surface(
            Modifier.padding(horizontal = dimensions.space6).widthIn(max = 560.dp).fillMaxWidth()
                .graphicsLayer {
                    this.alpha = alpha.value
                    scaleX = scale.value
                    scaleY = scale.value
                },
            shape = StoerspielTheme.shape,
            color = StoerspielTheme.colors.overlay,
            contentColor = StoerspielTheme.colors.ink,
            // A hairline instead of a shadow; only visible in dark mode, where the surface differs from the page.
            border = BorderStroke(1.dp, StoerspielTheme.colors.overlayEdge),
        ) {
            Column(Modifier.padding(dimensions.space6)) {
                Text(title, Modifier.asHeading(), style = StoerspielTheme.typography.section)
                if (content != null) {
                    Spacer(Modifier.height(dimensions.space3))
                    CompositionLocalProvider(
                        LocalTextStyle provides StoerspielTheme.typography.bodySmall,
                        LocalContentColor provides StoerspielTheme.colors.mute,
                    ) {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
                    }
                }
                if (confirm != null || dismiss != null) {
                    Spacer(Modifier.height(dimensions.space6))
                    DialogButtons(dimensions.space3) {
                        if (dismiss != null) DialogButton(dismiss, filled = false, live = visible)
                        if (confirm != null) DialogButton(confirm, filled = true, live = visible)
                    }
                }
            }
        }
    }
}

/**
 * Side by side, all of the same size. If a word would be broken apart there, as with large type, they stand below each
 * other in the same order, each over the whole width.
 */
@Composable
private fun DialogButtons(gap: Dp, buttons: @Composable () -> Unit) = Layout(buttons) { measurables, constraints ->
    val space = gap.roundToPx()
    val width = constraints.maxWidth
    val share = (width - space * (measurables.size - 1)) / measurables.size
    // The smallest width of a text is that of its longest word.
    val beside = measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= share }
    val each = if (beside) share else width
    val height = measurables.maxOf { it.minIntrinsicHeight(each) }
    val placeables = measurables.map { it.measure(Constraints(each, each, height)) }
    val total = if (beside) placeables.maxOf { it.height } else placeables.sumOf { it.height + space } - space
    layout(width, total) {
        var offset = 0
        for (placeable in placeables) {
            if (beside) placeable.placeRelative(offset, 0) else placeable.placeRelative(0, offset)
            offset += space + if (beside) placeable.width else placeable.height
        }
    }
}

@Composable
private fun DialogButton(action: DialogAction, filled: Boolean, live: Boolean) {
    val colors = StoerspielTheme.colors
    val source = remember { MutableInteractionSource() }
    val foreground = if (filled) colors.buttonFg else colors.ink
    val click = action.haptic?.let { felt(it, action.onClick) } ?: action.onClick
    CompositionLocalProvider(LocalContentColor provides foreground) {
        Box(
            Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin)
                .alpha(if (action.enabled) 1f else StoerspielMotion.STATE_DISABLED)
                .pressScale(source)
                .clip(StoerspielTheme.shape)
                .then(
                    if (filled) {
                        Modifier.background(colors.buttonBg)
                    } else {
                        Modifier.border(1.dp, colors.rule, StoerspielTheme.shape)
                    },
                )
                .clickable(source, LocalIndication.current, enabled = action.enabled, role = Role.Button) {
                    if (live) click()
                }
                .padding(horizontal = StoerspielTheme.dimensions.space3),
            contentAlignment = Alignment.Center,
        ) {
            Text(action.text, style = StoerspielTheme.typography.button, textAlign = TextAlign.Center)
        }
    }
}
