// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import android.database.SQLException
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.db.HistoryDao
import de.rholab.stoerspiel.data.db.LoggedExercise
import de.rholab.stoerspiel.data.db.LoggedTraining
import de.rholab.stoerspiel.data.db.TrainingLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

sealed interface HistoryState {
    /** @property entries the whole log, in no particular order */
    data class Loaded(val entries: List<HistoryEntry>) : HistoryState

    /** The database cannot be read. This says nothing about whether there are trainings. */
    data object Failed : HistoryState
}

/** The trainings the user has saved (SPEC 5.2, 6.7). They do not depend on the data folder. */
class HistoryRepository(private val dao: HistoryDao) {
    /** The log, again after every change. It ends with [HistoryState.Failed]; to try again, collect it anew. */
    val state: Flow<HistoryState> = dao.trainings()
        .map<_, HistoryState> { trainings -> HistoryState.Loaded(trainings.mapNotNull(::entryOf)) }
        .catch { if (it is SQLException) emit(HistoryState.Failed) else throw it }
        .flowOn(Dispatchers.Default)

    /** Which trainings are there, again after every change. It ends with `null` if the log cannot be read. */
    val uuids: Flow<Set<String>?> = dao.uuids()
        .map<_, Set<String>?> { it.toSet() }
        .catch { if (it is SQLException) emit(null) else throw it }
        .flowOn(Dispatchers.Default)

    /** `false` also if the log cannot be read. */
    suspend fun exists(uuid: String): Boolean = orNull { dao.exists(uuid) } ?: false

    /**
     * Saves a training. If it is there already, it stays as it is, and that is a success too.
     *
     * @return `false` if it could not be saved
     */
    suspend fun add(entry: HistoryEntry): Boolean = import(listOf(entry)) != null

    /**
     * Adds the trainings that are not there yet, all of them or none (SPEC 5.2). The others are left untouched.
     *
     * @return how many were added; `null` if it failed and nothing was
     */
    suspend fun import(entries: List<HistoryEntry>): Int? = orNull { dao.add(entries.map(::rowsOf)) }

    /** @return `false` if it failed or the training is gone */
    suspend fun edit(uuid: String, partner: String?, note: String?): Boolean =
        orNull { dao.edit(uuid, partner, note) } == 1

    /** @return `false` if it failed */
    suspend fun delete(uuid: String): Boolean = orNull { dao.delete(uuid) } != null

    private suspend fun <T : Any> orNull(block: suspend () -> T): T? = try {
        block()
    } catch (_: SQLException) {
        null
    }
}

private fun rowsOf(entry: HistoryEntry) = LoggedTraining(
    TrainingLog(
        entry.uuid,
        entry.startedAt.format(),
        entry.planId,
        entry.planName,
        entry.totalDuration.seconds,
        entry.aborted,
        entry.partner,
        entry.note,
    ),
    entry.exercises.mapIndexed { index, exercise ->
        LoggedExercise(entry.uuid, index, exercise.id, exercise.name, exercise.active.seconds, exercise.skipped)
    },
)

/** `null` only for a time the app never writes; the row itself is kept. */
private fun entryOf(training: LoggedTraining): HistoryEntry? {
    val log = training.log
    return HistoryEntry(
        log.uuid,
        Timestamp.parse(log.startedAt) ?: return null,
        log.planId,
        log.planName,
        Duration(log.totalDuration),
        log.aborted,
        training.exercises.sortedBy { it.position }
            .map { HistoryExercise(it.exerciseId, it.name, Duration(it.active), it.skipped) },
        log.partner,
        log.note,
    )
}
