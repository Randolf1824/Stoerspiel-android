// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.onboarding_choice_failed
import de.rholab.stoerspiel.ui.resources.onboarding_first_button
import de.rholab.stoerspiel.ui.resources.onboarding_first_text
import de.rholab.stoerspiel.ui.resources.onboarding_first_title
import de.rholab.stoerspiel.ui.resources.onboarding_unavailable_button
import de.rholab.stoerspiel.ui.resources.onboarding_unavailable_text
import de.rholab.stoerspiel.ui.resources.onboarding_unavailable_title
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** Shown as long as there is no usable data folder (SPEC 5.1). */
@Composable
fun OnboardingScreen(state: OnboardingUiState, onAction: (OnboardingAction) -> Unit) {
    val texts = when (state.reason) {
        OnboardingReason.FIRST_START -> Triple(
            Res.string.onboarding_first_title,
            Res.string.onboarding_first_text,
            Res.string.onboarding_first_button,
        )
        OnboardingReason.FOLDER_UNAVAILABLE -> Triple(
            Res.string.onboarding_unavailable_title,
            Res.string.onboarding_unavailable_text,
            Res.string.onboarding_unavailable_button,
        )
    }
    val (title, text, button) = texts
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StoerspielTheme.dimensions.space6, vertical = StoerspielTheme.dimensions.space9),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(title),
            modifier = Modifier.semantics { heading() },
            style = StoerspielTheme.typography.title,
        )
        Spacer(Modifier.height(StoerspielTheme.dimensions.space3))
        Text(stringResource(text), style = StoerspielTheme.typography.body)
        if (state.choiceFailed) {
            Spacer(Modifier.height(StoerspielTheme.dimensions.space5))
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
            ) {
                Icon(WarningIcon, contentDescription = null)
                Text(stringResource(Res.string.onboarding_choice_failed), style = StoerspielTheme.typography.body)
            }
        }
        Spacer(Modifier.height(StoerspielTheme.dimensions.space9))
        PrimaryButton(
            text = stringResource(button),
            onClick = { onAction(OnboardingAction.ChooseFolder) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
