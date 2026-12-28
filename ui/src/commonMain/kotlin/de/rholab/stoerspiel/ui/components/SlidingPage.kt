// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

private const val SLIDE_MILLIS = 250

/**
 * A page that slides in over `below` from the right and out again, moving like the editors (design-projekt.md,
 * Bewegung): it is built outside the screen first and only then moved.
 *
 * @param page what the page shows, or `null` if it is closed; the last value is shown while it slides out
 */
@Composable
fun <T : Any> SlidingPage(page: T?, below: @Composable () -> Unit, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(page) }
    if (page != null) last = page
    val open = page != null
    val progress = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) {
        val move = tween<Float>(SLIDE_MILLIS, easing = LinearOutSlowInEasing)
        if (open) {
            if (progress.value == 0f) {
                withFrameNanos { }
                withFrameNanos { }
            }
            progress.animateTo(1f, move)
        } else if (progress.value > 0f) {
            progress.animateTo(0f, move)
            last = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = -progress.value * size.width / 3 }
                .then(if (open) Modifier.clearAndSetSemantics {} else Modifier),
        ) { below() }
        val shown = page ?: last
        if (shown != null) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = (1f - progress.value) * size.width }
                    .background(StoerspielTheme.colors.bg)
                    // Touches beside its controls must not reach the page below.
                    .pointerInput(Unit) {},
            ) { content(shown) }
        }
    }
}
