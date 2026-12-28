// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** The pane beside a list while no page is open (SPEC 6.11). */
@Composable
fun NothingOpen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            stringResource(Res.string.nothing_open),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.body,
        )
    }
}
