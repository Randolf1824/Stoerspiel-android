// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.icons.CloseIcon
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * Filter chip of the design system (as SchnittChip): the border marks the choice, not a fill. Chosen: 1.5 dp `ink`,
 * and a tick, the text stays regular; otherwise 1 dp `rule`. 32 dp high. Only for filters; forms use selection rows.
 */
@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = StoerspielTheme.colors
    val border by animateColorAsState(if (selected) colors.ink else colors.rule, StoerspielMotion.select())
    val width by animateDpAsState(if (selected) 1.5.dp else 1.dp, StoerspielMotion.select())
    Row(
        modifier.minimumInteractiveComponentSize()
            .heightIn(min = CHIP_HEIGHT)
            .clip(StoerspielTheme.shape)
            .border(width, border, StoerspielTheme.shape)
            .toggleable(
                selected,
                role = Role.Checkbox,
                onValueChange = felt(HapticFeedbackType.SegmentTick, onClick).let { tick -> { _ -> tick() } },
            )
            .padding(horizontal = StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The tick makes room for itself, so that the text and the chips beside it do not jump.
        AnimatedVisibility(
            selected,
            enter = fadeIn(StoerspielMotion.select()) + expandHorizontally(StoerspielMotion.select()),
            exit = fadeOut(StoerspielMotion.select()) + shrinkHorizontally(StoerspielMotion.select()),
        ) {
            Icon(CheckIcon, contentDescription = null, Modifier.padding(end = 6.dp).size(14.dp))
        }
        // The text beside it says what it stands for.
        if (icon != null) Icon(icon, contentDescription = null, Modifier.padding(end = 6.dp).size(16.dp))
        Text(label, fontSize = 14.sp, maxLines = 1)
    }
}

/** An active filter above the list; a tap removes it. */
@Composable
fun RemovableChip(label: String, removeDescription: String, onRemove: () -> Unit) {
    val colors = StoerspielTheme.colors
    Row(
        Modifier.minimumInteractiveComponentSize()
            .heightIn(min = CHIP_HEIGHT)
            .clip(StoerspielTheme.shape)
            .border(1.dp, colors.rule, StoerspielTheme.shape)
            .clickable(role = Role.Button, onClick = onRemove)
            .padding(horizontal = StoerspielTheme.dimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, maxLines = 1)
        Icon(CloseIcon, contentDescription = removeDescription, Modifier.size(14.dp))
    }
}

/** Seen; the touch area is 48 dp (design-projekt.md, Formulare). */
private val CHIP_HEIGHT = 32.dp
