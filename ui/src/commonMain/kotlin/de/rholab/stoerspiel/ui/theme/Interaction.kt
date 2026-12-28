// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Feedback tokens of the design system (Rückmeldung and Bewegung). */
object StoerspielMotion {
    /** Opacity of the press layer. */
    const val STATE_PRESSED = 0.08f

    /** Scale while pressed; only for the main button, icon buttons and stepper buttons. */
    const val PRESS_SCALE = 0.97f

    /** Opacity of a disabled component. */
    const val STATE_DISABLED = 0.38f
    const val PRESS_IN_MILLIS = 120
    const val PRESS_OUT_MILLIS = 250
    const val SELECT_MILLIS = 150
    const val DIALOG_IN_MILLIS = 200
    const val DIALOG_OUT_MILLIS = 150
    const val SNACK_IN_MILLIS = 200
    const val SNACK_OUT_MILLIS = 150
    const val PHASE_MILLIS = 250

    /** A dialog grows from here to its full size. */
    const val DIALOG_SCALE = 0.95f
    val easeStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val easeStandardAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    val easeEmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** For what a choice changes: the fill, border and text of a switch, chip, segment or tab. */
    fun <T> select(): TweenSpec<T> = tween(SELECT_MILLIS, easing = easeStandard)
}

/**
 * The press layer instead of a ripple: the content colour, faint and rounded, over the touch area, fading in and out
 * softly. A short tap shows the full layer first and fades only then. It is softer than in the design system
 * (design-projekt.md, Rückmeldung).
 *
 * @param outset how far the layer reaches beyond the left and right edge of the component
 */
internal data class PressLayer(private val outset: Dp) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressNode(interactionSource, outset)

    private class PressNode(private val source: InteractionSource, private val outset: Dp) :
        Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        private val layer = Animatable(0f)

        /** The keyboard or a D-pad is on the component. */
        private var focused = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is FocusInteraction.Focus, is FocusInteraction.Unfocus -> {
                            focused = interaction is FocusInteraction.Focus
                            invalidateDraw()
                        }
                        is PressInteraction.Press -> launch { fade(to = 1f, StoerspielMotion.PRESS_IN_MILLIS) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                            // Show the full layer first, also after a short tap, then fade out.
                            fade(to = 1f, StoerspielMotion.PRESS_IN_MILLIS)
                            fade(to = 0f, StoerspielMotion.PRESS_OUT_MILLIS)
                        }
                    }
                }
            }
        }

        private suspend fun fade(to: Float, millis: Int) {
            layer.animateTo(to, tween(millis, easing = StoerspielMotion.easeStandard)) { invalidateDraw() }
        }

        /**
         * `focus-ring` of the design system. It lies inside the component, since many of them clip what they draw, and
         * takes the content colour, which shows on a filled button too.
         */
        private fun ContentDrawScope.focusRing() {
            val inset = FOCUS_RING.toPx()
            // As far out as the press layer, so that it does not run through the text of a row.
            val extra = outset.toPx()
            drawRoundRect(
                currentValueOf(LocalContentColor),
                topLeft = Offset(inset - extra, inset),
                size = Size(size.width + 2 * (extra - inset), size.height - 2 * inset),
                cornerRadius = CornerRadius(PRESS_RADIUS.toPx() - inset),
                style = Stroke(FOCUS_RING.toPx()),
            )
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (focused) focusRing()
            val amount = layer.value
            if (amount > 0f) {
                val color = currentValueOf(LocalContentColor)
                val extra = outset.toPx()
                drawRoundRect(
                    color.copy(alpha = StoerspielMotion.STATE_PRESSED * amount),
                    topLeft = Offset(-extra, 0f),
                    size = Size(size.width + 2 * extra, size.height),
                    cornerRadius = CornerRadius(PRESS_RADIUS.toPx()),
                )
            }
        }
    }
}

private val PRESS_RADIUS = 10.dp
private val FOCUS_RING = 2.dp

/** The press layer of everything that has its own padding, such as buttons. */
internal val PressIndication = PressLayer(0.dp)

/** For rows of a list, whose content reaches to their edges: the layer keeps a margin around it. */
internal val RowPressIndication = PressLayer(12.dp)

/**
 * Shrinks the component to [StoerspielMotion.PRESS_SCALE] while [source] is pressed. As with the press layer, a short
 * tap shows the whole movement: in a list, press and release arrive together.
 */
fun Modifier.pressScale(source: InteractionSource): Modifier = composed {
    val amount = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> launch { amount.fadeTo(1f, StoerspielMotion.PRESS_IN_MILLIS) }
                is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                    amount.fadeTo(1f, StoerspielMotion.PRESS_IN_MILLIS)
                    amount.fadeTo(0f, StoerspielMotion.PRESS_OUT_MILLIS)
                }
            }
        }
    }
    graphicsLayer {
        val scale = 1f - (1f - StoerspielMotion.PRESS_SCALE) * amount.value
        scaleX = scale
        scaleY = scale
    }
}

private suspend fun Animatable<Float, AnimationVector1D>.fadeTo(to: Float, millis: Int) {
    animateTo(to, tween(millis, easing = StoerspielMotion.easeStandard))
}
