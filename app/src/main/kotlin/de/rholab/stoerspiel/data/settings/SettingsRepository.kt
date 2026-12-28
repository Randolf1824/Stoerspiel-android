// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import de.rholab.stoerspiel.ui.theme.Appearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val DATA_FOLDER = stringPreferencesKey("data_folder")
private val APPEARANCE = stringPreferencesKey("appearance")
private val LANGUAGE = stringPreferencesKey("language")
private val STARTER_OFFERED = booleanPreferencesKey("starter_offered")
private val COUNTDOWN_ON = booleanPreferencesKey("countdown_on")
private val COUNTDOWN_SECONDS = intPreferencesKey("countdown_seconds")
private val WARNING = booleanPreferencesKey("warning")
private val ALARM_SOUNDS = booleanPreferencesKey("alarm_sounds")
private val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
private val NOTIFICATIONS_ASKED = booleanPreferencesKey("notifications_asked")
private val NOTIFICATION_HINT = booleanPreferencesKey("notification_hint_shown")
private val BACKGROUND_HINT = booleanPreferencesKey("background_hint_shown")

// One entry "plan/exercise/player" per left-handed player; ids contain no slash (SPEC 4.1).
private val SOUNDS = stringSetPreferencesKey("sounds")
private val LEFT_HANDED = stringSetPreferencesKey("left_handed")

private fun marks(planId: String, exerciseId: String, hands: Handedness) = listOfNotNull(
    "$planId/$exerciseId/A".takeIf { hands.leftA },
    "$planId/$exerciseId/B".takeIf { hands.leftB },
)

val COUNTDOWN_RANGE = 3..30

/** The settings of the training (SPEC 5.4, 6.5). */
data class TrainingSettings(
    val countdownOn: Boolean = true,
    val countdownSeconds: Int = 5,
    val warning: Boolean = true,
    /** Sounds also in silent mode, over the channel of alarms. */
    val alarmSounds: Boolean = false,
    val keepScreenOn: Boolean = true,
    val sounds: Sounds = Sounds(),
) {
    /** `null` if the countdown is off. */
    val countdown: Duration? get() = Duration(countdownSeconds).takeIf { countdownOn }
}

private fun read(values: Preferences): TrainingSettings {
    val defaults = TrainingSettings()
    return TrainingSettings(
        values[COUNTDOWN_ON] ?: defaults.countdownOn,
        (values[COUNTDOWN_SECONDS] ?: defaults.countdownSeconds).coerceIn(COUNTDOWN_RANGE),
        values[WARNING] ?: defaults.warning,
        values[ALARM_SOUNDS] ?: defaults.alarmSounds,
        values[KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
        Sounds.decode(values[SOUNDS].orEmpty()),
    )
}

/** App internal settings (SPEC 5.4). There must be only one [DataStore] per file in the process. */
class SettingsRepository(private val store: DataStore<Preferences>) : LeftHandedStore {
    override fun leftHanded(planId: String): Flow<Map<String, Handedness>> = store.data.map { values ->
        values[LEFT_HANDED].orEmpty()
            .map { it.split('/') }
            .filter { it.size == 3 && it[0] == planId }
            .groupBy({ it[1] }, { it[2] })
            .mapValues { (_, players) -> Handedness("A" in players, "B" in players) }
    }.distinctUntilChanged()

    override suspend fun setLeftHanded(planId: String, exerciseId: String, hands: Handedness) {
        store.edit { values ->
            val others = values[LEFT_HANDED].orEmpty().filterNot { it.startsWith("$planId/$exerciseId/") }
            values[LEFT_HANDED] = (others + marks(planId, exerciseId, hands)).toSet()
        }
    }

    override suspend fun renameExercise(from: String, to: String) = renameMarks(1, from, to)

    override suspend fun renamePlan(from: String, to: String) = renameMarks(0, from, to)

    // A mark is "plan/exercise/player".
    private suspend fun renameMarks(part: Int, from: String, to: String) {
        store.edit { values ->
            values[LEFT_HANDED] = values[LEFT_HANDED].orEmpty().map { mark ->
                val parts = mark.split('/').toMutableList()
                if (parts.getOrNull(part) == from) parts[part] = to
                parts.joinToString("/")
            }.toSet()
        }
    }

    override suspend fun replaceLeftHanded(planId: String, hands: Map<String, Handedness>) {
        store.edit { values ->
            val others = values[LEFT_HANDED].orEmpty().filterNot { it.startsWith("$planId/") }
            values[LEFT_HANDED] = (others + hands.flatMap { (exercise, value) -> marks(planId, exercise, value) })
                .toSet()
        }
    }

    /** URI of the data folder, `null` until one was chosen. */
    val dataFolder: Flow<String?> = store.data.map { it[DATA_FOLDER] }.distinctUntilChanged()

    suspend fun setDataFolder(uri: String) {
        store.edit { it[DATA_FOLDER] = uri }
    }

    /** Whether the question about the example exercises is settled (SPEC 5.4, 6.9). */
    val starterOffered: Flow<Boolean> = store.data.map { it[STARTER_OFFERED] ?: false }.distinctUntilChanged()

    suspend fun setStarterOffered() {
        store.edit { it[STARTER_OFFERED] = true }
    }

    val appearance: Flow<Appearance> = store.data
        .map { values -> Appearance.entries.find { it.name == values[APPEARANCE] } ?: Appearance.SYSTEM }
        .distinctUntilChanged()

    suspend fun setAppearance(appearance: Appearance) {
        store.edit { it[APPEARANCE] = appearance.name }
    }

    val language: Flow<AppLanguage> = store.data
        .map { values -> AppLanguage.entries.find { it.name == values[LANGUAGE] } ?: AppLanguage.SYSTEM }
        .distinctUntilChanged()

    suspend fun setLanguage(language: AppLanguage) {
        store.edit { it[LANGUAGE] = language.name }
    }

    val training: Flow<TrainingSettings> = store.data.map(::read).distinctUntilChanged()

    suspend fun updateTraining(change: (TrainingSettings) -> TrainingSettings) {
        store.edit { values ->
            val settings = change(read(values))
            values[COUNTDOWN_ON] = settings.countdownOn
            values[COUNTDOWN_SECONDS] = settings.countdownSeconds.coerceIn(COUNTDOWN_RANGE)
            values[WARNING] = settings.warning
            values[ALARM_SOUNDS] = settings.alarmSounds
            values[KEEP_SCREEN_ON] = settings.keepScreenOn
            values[SOUNDS] = settings.sounds.encode()
        }
    }

    /** Whether the hint about the battery optimisation was shown before the first training (SPEC 6.5). */
    val backgroundHintShown: Flow<Boolean> = store.data.map { it[BACKGROUND_HINT] ?: false }.distinctUntilChanged()

    suspend fun setBackgroundHintShown() {
        store.edit { it[BACKGROUND_HINT] = true }
    }

    /** The permission is asked for once, at the first start of a training (SPEC 7). */
    val notificationsAsked: Flow<Boolean> = store.data.map { it[NOTIFICATIONS_ASKED] ?: false }.distinctUntilChanged()

    suspend fun setNotificationsAsked() {
        store.edit { it[NOTIFICATIONS_ASKED] = true }
    }

    /** Whether the missing notifications were pointed out in a training (SPEC 7). */
    val notificationHintShown: Flow<Boolean> = store.data.map { it[NOTIFICATION_HINT] ?: false }
        .distinctUntilChanged()

    suspend fun setNotificationHintShown() {
        store.edit { it[NOTIFICATION_HINT] = true }
    }
}
