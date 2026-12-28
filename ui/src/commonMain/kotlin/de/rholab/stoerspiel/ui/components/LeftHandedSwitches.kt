// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** One switch per player (SPEC 4.5). */
@Composable
fun LeftHandedSwitches(hands: Handedness, onChange: (Handedness) -> Unit) {
    Switch("A", hands.leftA) { onChange(hands.copy(leftA = it)) }
    Switch("B", hands.leftB) { onChange(hands.copy(leftB = it)) }
}

@Composable
private fun Switch(player: String, on: Boolean, onChange: (Boolean) -> Unit) {
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .toggleable(
                value = on,
                interactionSource = null,
                indication = RowPressIndication,
                role = Role.Switch,
                onValueChange = feltToggle(onChange),
            ),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.left_handed_player, player),
            Modifier.weight(1f),
            style = StoerspielTheme.typography.body,
        )
        AppSwitch(on)
    }
}
