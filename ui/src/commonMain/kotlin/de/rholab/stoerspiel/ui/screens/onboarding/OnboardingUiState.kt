// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.onboarding

enum class OnboardingReason {
    /** No data folder was chosen yet. */
    FIRST_START,

    /** The chosen folder is gone or the permission was withdrawn (SPEC 5.1). */
    FOLDER_UNAVAILABLE,
}

/** @property choiceFailed the folder the user picked last cannot be used */
data class OnboardingUiState(val reason: OnboardingReason, val choiceFailed: Boolean = false)

sealed interface OnboardingAction {
    data object ChooseFolder : OnboardingAction
}
