// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import de.rholab.stoerspiel.ui.screens.settings.SettingsAction
import de.rholab.stoerspiel.ui.screens.settings.SettingsUiState
import de.rholab.stoerspiel.ui.theme.Appearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    @Test
    fun showsAndChangesTheSettings() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val repository = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "s.preferences_pb") },
        )
        val heard = mutableListOf<Triple<Tone, SoundStyle, Boolean>>()
        val vm = SettingsViewModel(repository) { tone, style, alarm -> heard += Triple(tone, style, alarm) }

        vm.onAction(SettingsAction.CountdownStep(1))
        vm.onAction(SettingsAction.Warning(false))
        vm.onAction(SettingsAction.AlarmSounds(true))
        vm.onAction(SettingsAction.KeepScreenOn(false))

        val expected = SettingsUiState(countdownSeconds = 6, warning = false, alarmSounds = true, keepScreenOn = false)
        assertEquals(expected, vm.state.first { it == expected })

        vm.onAction(SettingsAction.Sound(Tone.START, SoundStyle.HORN))
        assertEquals(SoundStyle.HORN, vm.state.first { it.sounds != Sounds() }.sounds.of(Tone.START))
        // A choice is heard at once, over the channel the training would use.
        assertEquals(listOf(Triple(Tone.START, SoundStyle.HORN, true)), heard)

        vm.onAction(SettingsAction.Countdown(false))
        assertEquals(false, vm.state.first { !it.countdown }.countdown)

        vm.onAction(SettingsAction.Theme(Appearance.LIGHT))
        assertEquals(Appearance.LIGHT, vm.state.first { it.appearance == Appearance.LIGHT }.appearance)
        assertEquals(Appearance.LIGHT, repository.appearance.first())

        vm.onAction(SettingsAction.Language(AppLanguage.ENGLISH))
        assertEquals(AppLanguage.ENGLISH, vm.state.first { it.language != AppLanguage.SYSTEM }.language)
        scope.cancel()
    }
}
