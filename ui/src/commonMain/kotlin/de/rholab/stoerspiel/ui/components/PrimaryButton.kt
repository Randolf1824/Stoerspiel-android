// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.ui.theme.pressScale

/**
 * HauptKnopf of the design system, at most one per screen.
 *
 * @param haptic felt on a tap; for starting a training, taking over and saving (design system, Haptik)
 * @param onTable the button lies on a [TableCard], where it is light with dark text in both modes.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onTable: Boolean = false,
    haptic: HapticFeedbackType? = null,
) {
    val click = if (haptic == null) onClick else felt(haptic, onClick)
    val colors = StoerspielTheme.colors
    val source = remember { MutableInteractionSource() }
    val container = if (onTable) colors.tableLine else colors.buttonBg
    val content = if (onTable) LightColors.ink else colors.buttonFg
    CompositionLocalProvider(LocalContentColor provides content) {
        // Not the Material button: that one knows only the ripple, which is switched off, and no press layer.
        Row(
            // A minimum: large text makes the button grow instead of being cut off.
            modifier.heightIn(min = StoerspielTheme.dimensions.buttonHeight)
                .pressScale(source)
                // A disabled component is the same, at 38 %.
                .alpha(if (enabled) 1f else StoerspielMotion.STATE_DISABLED)
                .clip(StoerspielTheme.shape)
                .background(container)
                .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = click)
                .padding(horizontal = StoerspielTheme.dimensions.space6),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                // The text beside it says what the button does.
                Icon(icon, contentDescription = null, Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = StoerspielTheme.typography.button, textAlign = TextAlign.Center)
        }
    }
}
