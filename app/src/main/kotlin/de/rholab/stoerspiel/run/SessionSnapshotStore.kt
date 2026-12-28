// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.history.trainingResult
import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.sequencer.SequencerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** A training as it is kept for after a death of the process (SPEC 6.5). */
data class Snapshot(
    val bundle: Bundle,
    val options: TrainingOptions,
    val startedAt: Long,
    val offset: ZoneOffset,
    val state: SequencerState,
) {
    fun toRequest() = TrainingRequest(bundle, options, startedAt, offset, restore = state)

    /** What the training leaves for the log if it ends like this (SPEC 6.7), as it is kept until the user saves it. */
    fun finish(aborted: Boolean, uuid: String, endedAt: Long) = History(
        timestamp(endedAt, offset),
        listOf(trainingResult(bundle, options.countdown, state, timestamp(startedAt, offset), uuid, aborted)),
    )
}

private fun timestamp(millis: Long, offset: ZoneOffset) = Timestamp.of(Instant.ofEpochMilli(millis).atOffset(offset))

/** What is known about a result that waits for "Save" or "Discard" (SPEC 6.7). There is never more than one. */
sealed interface PendingResult {
    /** The app has just started. */
    data object Loading : PendingResult

    data object None : PendingResult

    data class Waiting(val entry: HistoryEntry) : PendingResult
}

internal fun newUuid(): String = UUID.randomUUID().toString()

private val BUNDLE = stringPreferencesKey("session_bundle")
private val COUNTDOWN = intPreferencesKey("session_countdown")
private val WARNING = booleanPreferencesKey("session_warning")
private val ALARM = booleanPreferencesKey("session_alarm")
private val SOUNDS = stringSetPreferencesKey("session_sounds")
private val STARTED = longPreferencesKey("session_started")
private val OFFSET = intPreferencesKey("session_offset")
private val INDEX = intPreferencesKey("session_index")
private val ELAPSED = longPreferencesKey("session_elapsed")
private val REMAINING = longPreferencesKey("session_remaining")
private val ACTIVE = stringPreferencesKey("session_active")
private val SKIPPED = stringPreferencesKey("session_skipped")
private val RESULT = stringPreferencesKey("session_result")

/** A result could not name any other time (SPEC 5.3). */
private val STARTS = Instant.parse("1900-01-02T00:00:00Z").toEpochMilli()..
    Instant.parse("9999-12-30T00:00:00Z").toEpochMilli()

private val OFFSETS = ZoneOffset.MIN.totalSeconds..ZoneOffset.MAX.totalSeconds

private fun <T> numbers(text: String, parse: (String) -> T?): List<T>? =
    if (text.isEmpty()) emptyList() else text.split(',').map { parse(it) ?: return null }

/**
 * The running training or its result, never both (SPEC 5.4). The plan is kept as it was at the start, as a bundle: the
 * files may change in the meantime.
 *
 * What counts for the result is [result]. The file only follows it, so that a result is there at once and stays even
 * if it cannot be written.
 *
 * @param scope writes, and must start what it is given in that order
 * @param isSaved whether the log has a training with this `uuid` already: the process may have died between saving it
 *   and settling the result (SPEC 6.7)
 * @param zone the time zone of the device, for a state saved by a version that did not note the offset
 */
class SessionSnapshotStore(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val isSaved: suspend (String) -> Boolean = { false },
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val data = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val snapshot: Flow<Snapshot?> = data.map(::read)

    private val mutableResult = MutableStateFlow<PendingResult>(PendingResult.Loading)
    val result: StateFlow<PendingResult> = mutableResult.asStateFlow()

    init {
        scope.launch {
            val found = readResult(data.first())
            val saved = found != null && isSaved(found.uuid)
            val waiting = found?.takeUnless { saved }?.let(PendingResult::Waiting) ?: PendingResult.None
            mutableResult.compareAndSet(PendingResult.Loading, waiting)
            if (saved) write { if (readResult(it)?.uuid == found.uuid) it.clear() }
        }
    }

    /** Keeps the state of the running training. A result that waits is never overwritten. */
    fun save(snapshot: Snapshot): Job = write { values ->
        if (result.value !is PendingResult.Waiting) {
            values.clear()
            values[BUNDLE] = JsonEmitter.write(snapshot.bundle, JsonStyle.COMPACT)
            values[COUNTDOWN] = snapshot.options.countdown?.seconds ?: 0
            values[WARNING] = snapshot.options.warning
            values[ALARM] = snapshot.options.alarmSounds
            values[SOUNDS] = snapshot.options.sounds.encode()
            values[STARTED] = snapshot.startedAt
            values[OFFSET] = snapshot.offset.totalSeconds
            values[INDEX] = snapshot.state.index
            values[ELAPSED] = snapshot.state.elapsedMs
            values[REMAINING] = snapshot.state.remainingMs
            values[ACTIVE] = snapshot.state.activeMs.joinToString(",")
            values[SKIPPED] = snapshot.state.skipped.joinToString(",")
        }
    }

    /**
     * Replaces the state of the training by its result. It waits as soon as this returns; the job ends when it is
     * written or cannot be. If another one waits already, that one stays.
     */
    fun finish(history: History): Job {
        val waiting = PendingResult.Waiting(history.entries.single())
        val before = mutableResult.getAndUpdate { if (it is PendingResult.Waiting) it else waiting }
        return write { values ->
            if (before !is PendingResult.Waiting) {
                values.clear()
                // Unless it was settled before this could be written.
                if (result.value == waiting) values[RESULT] = JsonEmitter.write(history, JsonStyle.COMPACT)
            }
        }
    }

    /** The result with this [uuid] is saved in the log or discarded. */
    fun settle(uuid: String): Job {
        val before = mutableResult.getAndUpdate { if (it.isOf(uuid)) PendingResult.None else it }
        return write { values -> if (before.isOf(uuid)) values.clear() }
    }

    private fun PendingResult.isOf(uuid: String) = this is PendingResult.Waiting && entry.uuid == uuid

    private fun write(change: (MutablePreferences) -> Unit): Job = scope.launch {
        try {
            store.edit { change(it) }
        } catch (_: IOException) {
            // The training goes on, and its result stays in memory.
        }
    }

    private fun readResult(values: Preferences): HistoryEntry? {
        val text = values[RESULT] ?: return null
        val read = SafeImporter.read(text.byteInputStream(), DocumentKind.HISTORY)
        return ((read as? ImportResult.Accepted)?.document as? History)?.entries?.singleOrNull()
    }

    private fun read(values: Preferences): Snapshot? {
        val text = values[BUNDLE] ?: return null
        val result = SafeImporter.read(text.byteInputStream(), DocumentKind.BUNDLE)
        val bundle = (result as? ImportResult.Accepted)?.document as? Bundle ?: return null
        val countdown = values[COUNTDOWN]?.takeIf { it >= 0 } ?: return null
        val startedAt = values[STARTED]?.takeIf { it in STARTS } ?: return null
        return Snapshot(
            bundle,
            TrainingOptions(
                countdown.takeIf { it > 0 }?.let(::Duration),
                values[WARNING] ?: return null,
                values[ALARM] ?: return null,
                Sounds.decode(values[SOUNDS].orEmpty()),
            ),
            startedAt,
            values[OFFSET]?.takeIf { it in OFFSETS }?.let(ZoneOffset::ofTotalSeconds)
                ?: zone().rules.getOffset(Instant.ofEpochMilli(startedAt)),
            SequencerState(
                index = values[INDEX] ?: return null,
                elapsedMs = values[ELAPSED] ?: return null,
                remainingMs = values[REMAINING] ?: return null,
                paused = true,
                finished = false,
                activeMs = numbers(values[ACTIVE] ?: return null, String::toLongOrNull) ?: return null,
                skipped = numbers(values[SKIPPED] ?: return null, String::toIntOrNull)?.toSet() ?: return null,
            ),
        )
    }
}
