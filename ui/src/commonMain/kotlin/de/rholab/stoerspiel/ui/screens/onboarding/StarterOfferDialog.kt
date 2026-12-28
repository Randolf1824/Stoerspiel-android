// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.starter_failed
import de.rholab.stoerspiel.ui.resources.starter_insert
import de.rholab.stoerspiel.ui.resources.starter_retry
import de.rholab.stoerspiel.ui.resources.starter_skip
import de.rholab.stoerspiel.ui.resources.starter_text
import de.rholab.stoerspiel.ui.resources.starter_title
import org.jetbrains.compose.resources.stringResource

/** @property failed the last attempt did not write all examples */
data class StarterOfferUiState(val busy: Boolean = false, val failed: Boolean = false)

sealed interface StarterOfferAction {
    data object Insert : StarterOfferAction
    data object Skip : StarterOfferAction
}

/**
 * "Insert the example exercises?" (SPEC 6.9). Inserting is the suggested answer, and an answer is needed.
 *
 * @param state `null` while there is nothing to ask
 */
@Composable
fun StarterOfferDialog(state: StarterOfferUiState?, onAction: (StarterOfferAction) -> Unit) {
    // What it showed last stays while it fades out.
    var last by remember { mutableStateOf(StarterOfferUiState()) }
    if (state != null) last = state
    AppDialog(
        visible = state != null,
        title = stringResource(Res.string.starter_title),
        onDismissRequest = {},
        confirm = DialogAction(
            stringResource(if (last.failed) Res.string.starter_retry else Res.string.starter_insert),
            { onAction(StarterOfferAction.Insert) },
            enabled = !last.busy,
        ),
        dismiss = DialogAction(
            stringResource(Res.string.starter_skip),
            { onAction(StarterOfferAction.Skip) },
            enabled = !last.busy,
        ),
        content = { Text(stringResource(if (last.failed) Res.string.starter_failed else Res.string.starter_text)) },
    )
}
