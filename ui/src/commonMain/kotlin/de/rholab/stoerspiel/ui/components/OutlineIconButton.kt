// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import de.rholab.stoerspiel.ui.theme.pressScale

/** A secondary action with icon and text: 48 dp, `rule` border, moving like the IconKnopf. */
@Composable
fun OutlineButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = StoerspielTheme.dimensions.touchMin)
            .pressScale(source)
            .clip(StoerspielTheme.shape)
            .border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .clickable(source, LocalIndication.current, role = Role.Button, onClickLabel = null, onClick = onClick)
            .padding(horizontal = StoerspielTheme.dimensions.space4),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = StoerspielTheme.colors.ink)
        Text(text, style = StoerspielTheme.typography.button)
    }
}

/** IconKnopf of the design system: 48 dp, `rule` border, press layer and 97 % while pressed. */
@Composable
fun OutlineIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(StoerspielTheme.dimensions.touchMin)
            .pressScale(source)
            .clip(StoerspielTheme.shape)
            .border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
            .clickable(source, LocalIndication.current, role = Role.Button, onClickLabel = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, Modifier.size(22.dp), tint = StoerspielTheme.colors.ink)
    }
}
