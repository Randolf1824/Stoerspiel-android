// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import de.rholab.stoerspiel.ui.theme.Appearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** App internal settings, SPEC 5.4. M2 only needs the data folder. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val file by lazy { File(temporary.root, "settings.preferences_pb") }

    private fun scope(dispatcher: CoroutineContext) = CoroutineScope(dispatcher + Job())

    private fun repository(scope: CoroutineScope) =
        SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { file })

    @Test
    fun theAppearanceFollowsTheSystemUntilChosenAndIsKept() = runTest {
        val first = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(first)
        assertEquals(Appearance.SYSTEM, repository.appearance.first())
        repository.setAppearance(Appearance.DARK)
        first.coroutineContext.job.cancel()
        first.coroutineContext.job.join()

        val second = scope(UnconfinedTestDispatcher(testScheduler))
        assertEquals(Appearance.DARK, repository(second).appearance.first())
        second.cancel()
    }

    @Test
    fun theLanguageFollowsTheSystemUntilChosen() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        assertEquals(AppLanguage.SYSTEM, repository.language.first())

        repository.setLanguage(AppLanguage.GERMAN)

        assertEquals(AppLanguage.GERMAN, repository.language.first())
        scope.cancel()
    }

    @Test
    fun thereIsNoDataFolderAtFirst() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))

        assertNull(repository(scope).dataFolder.first())

        scope.cancel()
    }

    @Test
    fun remembersTheDataFolderAcrossRestarts() = runTest {
        val first = scope(UnconfinedTestDispatcher(testScheduler))
        repository(first).setDataFolder("content://a/tree/1")
        first.coroutineContext.job.cancel()
        first.coroutineContext.job.join()

        val second = scope(UnconfinedTestDispatcher(testScheduler))
        assertEquals("content://a/tree/1", repository(second).dataFolder.first())
        second.cancel()
    }

    @Test
    fun replacesTheDataFolder() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)

        repository.setDataFolder("content://a/tree/1")
        repository.setDataFolder("content://a/tree/2")

        assertEquals("content://a/tree/2", repository.dataFolder.first())
        scope.cancel()
    }

    /** SPEC 5.4, 6.5: countdown on with 5 s, warning on, quiet in silent mode, screen on. */
    @Test
    fun theSettingsOfTheTrainingHaveDefaultsAndAreRemembered() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        assertEquals(TrainingSettings(), repository.training.first())
        assertEquals(5, repository.training.first().countdown?.seconds)

        repository.updateTraining { it.copy(countdownOn = false, warning = false, alarmSounds = true) }

        assertEquals(
            TrainingSettings(countdownOn = false, warning = false, alarmSounds = true),
            repository.training.first(),
        )
        assertNull(repository.training.first().countdown)
        scope.cancel()
    }

    /** SPEC 6.5: the countdown is 3 to 30 s. */
    @Test
    fun theCountdownStaysInItsRange() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)

        repository.updateTraining { it.copy(countdownSeconds = 1) }
        assertEquals(3, repository.training.first().countdownSeconds)
        repository.updateTraining { it.copy(countdownSeconds = 99) }
        assertEquals(30, repository.training.first().countdownSeconds)
        scope.cancel()
    }

    @Test
    fun remembersThatTheBackgroundHintWasShown() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        assertFalse(repository.backgroundHintShown.first())

        repository.setBackgroundHintShown()

        assertTrue(repository.backgroundHintShown.first())
        scope.cancel()
    }

    @Test
    fun remembersThatTheStarterSetWasOffered() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        assertFalse(repository.starterOffered.first())

        repository.setStarterOffered()

        assertTrue(repository.starterOffered.first())
        scope.cancel()
    }

    /** SPEC 4.5, 5.4: per plan and exercise. */
    @Test
    fun remembersWhoIsLeftHandedPerPlanAndExercise() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        repository.setLeftHanded("p", "a", Handedness(leftA = true))
        repository.setLeftHanded("p", "b", Handedness(leftA = true, leftB = true))
        repository.setLeftHanded("q", "a", Handedness(leftB = true))

        assertEquals(
            mapOf("a" to Handedness(leftA = true), "b" to Handedness(leftA = true, leftB = true)),
            repository.leftHanded("p").first(),
        )

        repository.setLeftHanded("p", "b", Handedness())
        assertEquals(setOf("a"), repository.leftHanded("p").first().keys)

        repository.replaceLeftHanded("p", emptyMap())
        assertEquals(emptyMap(), repository.leftHanded("p").first())
        assertEquals(mapOf("a" to Handedness(leftB = true)), repository.leftHanded("q").first())
        scope.cancel()
    }

    /** SPEC 6.5: a sound per event. */
    @Test
    fun leftHandersFollowARename() = runTest {
        val repository = repository(scope(UnconfinedTestDispatcher(testScheduler)))
        repository.setLeftHanded("p", "a", Handedness(leftA = true))

        repository.renameExercise("a", "b")
        repository.renamePlan("p", "q")

        assertEquals(emptyMap(), repository.leftHanded("p").first())
        assertEquals(mapOf("b" to Handedness(leftA = true)), repository.leftHanded("q").first())
    }

    @Test
    fun remembersTheChosenSounds() = runTest {
        val scope = scope(UnconfinedTestDispatcher(testScheduler))
        val repository = repository(scope)
        val sounds = Sounds().with(Tone.WARNING, SoundStyle.CLASSIC)

        repository.updateTraining { it.copy(sounds = sounds) }

        assertEquals(sounds, repository.training.first().sounds)
        scope.cancel()
    }
}
