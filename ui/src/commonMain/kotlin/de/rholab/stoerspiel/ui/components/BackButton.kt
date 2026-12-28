// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.icons.ChevronIcon
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/** "Back" of an editor: arrow and text, 56 dp high (design-projekt.md). Shows the press layer, does not shrink. */
@Composable
fun BackButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 56.dp)
            .clip(StoerspielTheme.shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ChevronIcon, contentDescription = null, Modifier.size(28.dp).rotate(180f))
        Spacer(Modifier.width(StoerspielTheme.dimensions.space1))
        Text(text, style = StoerspielTheme.typography.section)
    }
}
