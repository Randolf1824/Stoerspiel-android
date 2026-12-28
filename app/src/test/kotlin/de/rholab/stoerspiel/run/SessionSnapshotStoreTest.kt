// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.audio.Tone
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.sequencer.SequencerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal const val UUID_1 = "3f1c2a9e-7b4d-4e21-9c0a-000000000001"
internal const val UUID_2 = "3f1c2a9e-7b4d-4e21-9c0a-000000000002"

class SessionSnapshotStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val snapshot = Snapshot(
        SAMPLE_BUNDLE,
        TrainingOptions(
            countdown = Duration(7),
            warning = false,
            alarmSounds = true,
            sounds = Sounds().with(Tone.START, SoundStyle.WOOD),
        ),
        startedAt = 123,
        offset = ZoneOffset.ofHoursMinutes(-9, -30),
        state = SequencerState(
            index = 2,
            elapsedMs = 1500,
            remainingMs = 28_500,
            paused = true,
            finished = false,
            activeMs = listOf(20_000, 0),
            skipped = setOf(0),
        ),
    )

    private val result = snapshot.finish(aborted = true, UUID_1, endedAt = 60_000)

    private fun test(block: suspend (SessionSnapshotStore, suspend (String, String) -> Unit) -> Unit) =
        testWithData { store, edit -> block(store) { key, value -> edit { it[stringPreferencesKey(key)] = value } } }

    private fun testWithData(
        block: suspend (SessionSnapshotStore, suspend ((MutablePreferences) -> Unit) -> Unit) -> Unit,
    ) = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val data = PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "s.preferences_pb") }
        block(open(data, scope)) { change -> data.edit { change(it) } }
        scope.cancel()
    }

    private val savedInTheLog = mutableSetOf<String>()

    private fun open(data: DataStore<Preferences>, scope: CoroutineScope) =
        SessionSnapshotStore(data, scope, { it in savedInTheLog }) { ZoneId.of("Europe/Berlin") }

    /** [block] gets a function that opens the store again, as after a death of the process. */
    private fun testRestarts(
        block: suspend (restart: () -> SessionSnapshotStore, data: DataStore<Preferences>) -> Unit,
    ) = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val data = PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "s.preferences_pb") }
        block({ open(data, scope) }, data)
        scope.cancel()
    }

    private suspend fun SessionSnapshotStore.known() = result.first { it != PendingResult.Loading }

    @Test
    fun givesBackWhatWasSaved() = test { store, _ ->
        assertNull(store.snapshot.first())
        store.save(snapshot).join()

        assertEquals(snapshot, store.snapshot.first())
        assertEquals(PendingResult.None, store.known())
    }

    /** SPEC 5.4: the state of a training or its result, never both and never neither. */
    @Test
    fun theResultReplacesTheStateAndSurvivesARestart() = testRestarts { restart, _ ->
        val store = restart()
        store.save(snapshot).join()

        store.finish(result).join()

        assertNull(store.snapshot.first())
        assertEquals(PendingResult.Waiting(result.entries.single()), store.known())
        assertEquals(PendingResult.Waiting(result.entries.single()), restart().known())
    }

    /** The controller does not wait for its states to be written. */
    @Test
    fun aLateStateDoesNotOverwriteTheResult() = testRestarts { restart, _ ->
        val store = restart()
        store.finish(result).join()

        store.save(snapshot).join()

        assertNull(store.snapshot.first())
        assertEquals(PendingResult.Waiting(result.entries.single()), restart().known())
    }

    @Test
    fun aSecondResultDoesNotReplaceTheOneThatWaits() = testRestarts { restart, _ ->
        val store = restart()
        store.finish(result).join()

        store.finish(snapshot.finish(aborted = false, UUID_2, endedAt = 60_000)).join()

        assertEquals(PendingResult.Waiting(result.entries.single()), store.known())
        assertEquals(PendingResult.Waiting(result.entries.single()), restart().known())
    }

    @Test
    fun aSettledResultIsGoneAndTheNextTrainingIsKeptAgain() = testRestarts { restart, _ ->
        val store = restart()
        store.finish(result).join()

        store.settle(UUID_2).join()
        assertEquals(PendingResult.Waiting(result.entries.single()), store.known())

        store.settle(UUID_1).join()
        assertEquals(PendingResult.None, store.known())
        assertEquals(PendingResult.None, restart().known())

        store.save(snapshot).join()
        assertEquals(snapshot, store.snapshot.first())
    }

    /** SPEC 6.7: the process died between the two steps of saving. */
    @Test
    fun aResultThatIsInTheLogAlreadyIsOnlyTidiedUp() = testRestarts { restart, _ ->
        restart().finish(result).join()

        savedInTheLog += UUID_1
        assertEquals(PendingResult.None, restart().known())

        savedInTheLog.clear()
        assertEquals(PendingResult.None, restart().known())
    }

    /** It must not keep the app from being used. */
    @Test
    fun anUnreadableResultIsNoResult() = testRestarts { restart, data ->
        val empty = """{"format":1,"kind":"history","exported_at":"2026-10-22T19:30:00+02:00","entries":[]}"""
        for (damaged in listOf("{", empty)) {
            restart().finish(result).join()
            data.edit { it[stringPreferencesKey("session_result")] = damaged }

            val store = restart()
            assertEquals(PendingResult.None, store.known())
            store.save(snapshot).join()
            assertEquals(snapshot, store.snapshot.first())
        }
    }

    /** No space left: the form still has to appear, and whoever waits for the writing must go on. */
    @Test
    fun aResultThatCannotBeWrittenStaysInMemory() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val broken = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException("broken") }

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("no space")
        }
        val store = open(broken, scope)
        assertEquals(PendingResult.None, store.known())
        assertNull(store.snapshot.first())

        store.save(snapshot).join()
        store.finish(result).join()

        assertEquals(PendingResult.Waiting(result.entries.single()), store.known())
        scope.cancel()
    }

    /** SPEC 6.7, 5.3: the time played so far, and local time as it was at the start. */
    @Test
    fun aStateGivesTheResultOfAnAbortedTraining() {
        val entry = result.entries.single()

        assertEquals("1969-12-31T14:30:00-09:30", entry.startedAt.format())
        assertEquals("1969-12-31T14:31:00-09:30", result.exportedAt.format())
        assertEquals(true, entry.aborted)
        assertEquals(UUID_1, entry.uuid)
        assertEquals(Duration(20), entry.totalDuration)
        assertEquals(listOf(20 to true, 0 to true), entry.exercises.map { it.active.seconds to it.skipped })
    }

    /** Saved by a version before M7: the zone of the device now, with the offset it had at the start. */
    @Test
    fun aStateWithoutAnOffsetGetsThatOfTheDevice() = testWithData { store, edit ->
        val offsetKey = intPreferencesKey("session_offset")
        val summer = snapshot.copy(startedAt = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli())
        store.save(summer).join()
        edit { it.remove(offsetKey) }
        assertEquals(summer.copy(offset = ZoneOffset.ofHours(2)), store.snapshot.first())

        val winter = snapshot.copy(startedAt = Instant.parse("2026-12-24T10:00:00Z").toEpochMilli())
        store.save(winter).join()
        edit { it.remove(offsetKey) }
        assertEquals(winter.copy(offset = ZoneOffset.ofHours(1)), store.snapshot.first())

        store.save(winter).join()
        edit { it[offsetKey] = Int.MAX_VALUE }
        assertEquals(winter.copy(offset = ZoneOffset.ofHours(1)), store.snapshot.first())
    }

    /** The plan goes through the SafeImporter like everything from outside (SPEC 4.9). */
    @Test
    fun aDamagedStateIsNoState() = test { store, set ->
        store.save(snapshot).join()
        set("session_bundle", "{")
        assertNull(store.snapshot.first())

        store.save(snapshot).join()
        set("session_active", "x")
        assertNull(store.snapshot.first())

        // A year no file can hold: there could be no result of it.
        store.save(snapshot.copy(startedAt = Long.MAX_VALUE)).join()
        assertNull(store.snapshot.first())
    }
}
