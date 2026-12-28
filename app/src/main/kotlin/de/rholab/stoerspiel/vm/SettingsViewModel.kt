// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.settings.TrainingSettings
import de.rholab.stoerspiel.ui.screens.settings.SettingsAction
import de.rholab.stoerspiel.ui.screens.settings.SettingsUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The settings page; the data folder and the other pages are not its business.
 *
 * @param preview plays a sound; the last argument is whether over the channel of alarms
 */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val version: String = "",
    private val preview: (Tone, SoundStyle, Boolean) -> Unit = { _, _, _ -> },
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = settings.training
        .combine(settings.appearance) { it, appearance ->
            SettingsUiState(
                it.countdownOn,
                it.countdownSeconds,
                it.warning,
                it.alarmSounds,
                it.keepScreenOn,
                it.sounds,
                appearance,
                version = version,
            )
        }
        .combine(settings.language) { state, language -> state.copy(language = language) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState(version = version))

    fun onAction(action: SettingsAction) {
        val change: (TrainingSettings) -> TrainingSettings = when (action) {
            is SettingsAction.Countdown -> { it -> it.copy(countdownOn = action.on) }
            is SettingsAction.CountdownStep -> { it -> it.copy(countdownSeconds = it.countdownSeconds + action.seconds) }
            is SettingsAction.Warning -> { it -> it.copy(warning = action.on) }
            is SettingsAction.AlarmSounds -> { it -> it.copy(alarmSounds = action.on) }
            is SettingsAction.KeepScreenOn -> { it -> it.copy(keepScreenOn = action.on) }
            is SettingsAction.Sound -> {
                preview(action.tone, action.style, state.value.alarmSounds)
                val choice: (TrainingSettings) -> TrainingSettings =
                    { it.copy(sounds = it.sounds.with(action.tone, action.style)) }
                choice
            }
            is SettingsAction.Theme -> {
                viewModelScope.launch { settings.setAppearance(action.appearance) }
                return
            }
            is SettingsAction.Language -> {
                viewModelScope.launch { settings.setLanguage(action.language) }
                return
            }
            SettingsAction.ChangeFolder, SettingsAction.OpenSchedule, SettingsAction.Background,
            SettingsAction.AddExamples, SettingsAction.BackUpLog -> return
        }
        viewModelScope.launch { settings.updateTraining(change) }
    }
}
