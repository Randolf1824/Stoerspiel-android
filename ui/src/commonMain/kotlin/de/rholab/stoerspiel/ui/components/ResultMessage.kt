// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import de.rholab.stoerspiel.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * Meldung (Snackbar) of the design system: in the colours of the main button, from 16 dp below and back. A screen
 * reader says it.
 *
 * @param visible turns false shortly before the message is taken away, so that it can leave
 * @param action what can be done about it, written on the button beside the text
 */
@Composable
fun ResultMessage(
    text: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    val rise = with(LocalDensity.current) { RISE.roundToPx() }
    val coming = tween<Float>(StoerspielMotion.SNACK_IN_MILLIS, easing = StoerspielMotion.easeStandard)
    val going = tween<Float>(StoerspielMotion.SNACK_OUT_MILLIS, easing = StoerspielMotion.easeStandardAccelerate)
    AnimatedVisibility(
        state,
        modifier,
        enter = fadeIn(coming) +
            slideInVertically(tween(StoerspielMotion.SNACK_IN_MILLIS, easing = StoerspielMotion.easeStandard)) { rise },
        exit = fadeOut(going) +
            slideOutVertically(
                tween(StoerspielMotion.SNACK_OUT_MILLIS, easing = StoerspielMotion.easeStandardAccelerate),
            ) { rise },
    ) {
        Snackbar(
            Modifier.padding(StoerspielTheme.dimensions.space4).semantics { liveRegion = LiveRegionMode.Polite },
            shape = StoerspielTheme.shape,
            containerColor = StoerspielTheme.colors.buttonBg,
            contentColor = StoerspielTheme.colors.buttonFg,
            actionContentColor = StoerspielTheme.colors.buttonFg,
            // Beside a long name or large type the button would squeeze the text.
            actionOnNewLine = action != null && (text.length > LONG_TEXT || LocalDensity.current.fontScale > 1.3f),
            action = action?.let { label -> { MessageButton(label, onAction) } },
        ) {
            Text(text, style = StoerspielTheme.typography.bodySmall)
        }
    }
}

/** An underlined text button (design system, Meldung). */
@Composable
private fun MessageButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin).clip(StoerspielTheme.shape)
            .clickable(role = Role.Button, onClick = felt(HapticFeedbackType.Confirm, onClick))
            .padding(horizontal = StoerspielTheme.dimensions.space2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = StoerspielTheme.typography.button,
            textDecoration = TextDecoration.Underline,
        )
    }
}

/** A deletion that can be taken back (SPEC 6.1). */
@Composable
fun DeletedMessage(name: String, training: Boolean, onUndo: () -> Unit, modifier: Modifier, visible: Boolean) =
    ResultMessage(
        stringResource(if (training) Res.string.undo_deleted_training else Res.string.undo_deleted, name),
        modifier,
        visible,
        stringResource(Res.string.undo_action),
        onUndo,
    )

@Composable
fun NotRestoredMessage(name: String, modifier: Modifier, visible: Boolean) =
    ResultMessage(stringResource(Res.string.undo_failed, name), modifier, visible)

private val RISE = 16.dp
private const val LONG_TEXT = 40
