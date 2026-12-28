// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Why the app should be left out of the battery optimisation (SPEC 6.5).
 *
 * @param starting before the first training, which can then be started; otherwise from the settings
 */
@Composable
fun BackgroundSheet(
    starting: Boolean,
    onBattery: () -> Unit,
    onNotifications: () -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dimensions = StoerspielTheme.dimensions
    AppSheet(onDismiss) {
        SheetHeader(stringResource(Res.string.settings_background))
        Text(
            stringResource(Res.string.background_text),
            Modifier.padding(bottom = dimensions.space5),
            style = StoerspielTheme.typography.body,
        )
        PrimaryButton(stringResource(Res.string.background_battery), onBattery, Modifier.fillMaxWidth())
        Link(stringResource(Res.string.background_notifications), onNotifications)
        if (starting) Link(stringResource(Res.string.background_later), onContinue)
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = StoerspielTheme.dimensions.buttonHeight)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val style = StoerspielTheme.typography.button
        // One line per word at most: a word that would be broken makes the label smaller instead.
        Text(
            text,
            style = style,
            textAlign = TextAlign.Center,
            maxLines = text.count { it == ' ' } + 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
        )
    }
}
