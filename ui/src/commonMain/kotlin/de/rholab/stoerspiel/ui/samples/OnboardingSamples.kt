// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingReason
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingUiState

object OnboardingSamples {
    val firstStart = OnboardingUiState(OnboardingReason.FIRST_START)
    val folderUnavailable = OnboardingUiState(OnboardingReason.FOLDER_UNAVAILABLE)
    val choiceFailed = OnboardingUiState(OnboardingReason.FIRST_START, choiceFailed = true)
}
