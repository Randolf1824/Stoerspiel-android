// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.sequencer.SequencerState
import de.rholab.stoerspiel.core.sequencer.completedEntries
import de.rholab.stoerspiel.core.sequencer.phases

private const val MS_PER_SECOND = 1000

/**
 * What a training that is over leaves for the log (SPEC 6.7): one exercise per entry of the plan, also for those that
 * were not reached. Partner and note are added later.
 *
 * @param bundle the plan with its exercises as they were at the start
 * @param countdown the one the training ran with, or none if it was turned off; the index of [state] depends on it
 * @param state the last state, also a saved one. The time up to the end must already be counted.
 * @param aborted ended by the user, not by the end of the plan
 */
fun trainingResult(
    bundle: Bundle,
    countdown: Duration?,
    state: SequencerState,
    startedAt: Timestamp,
    uuid: String,
    aborted: Boolean,
): HistoryEntry {
    val exercises = bundle.exercises.associateBy { it.id }
    val entries = bundle.plan.entries
    val completed = completedEntries(phases(entries, exercises, countdown), state)
    val trained = entries.mapIndexed { index, entry ->
        HistoryExercise(
            id = entry.exercise,
            name = exercises.getValue(entry.exercise).name,
            active = withinADay((state.activeMs.getOrNull(index) ?: 0) / MS_PER_SECOND),
            skipped = index !in completed,
        )
    }
    return HistoryEntry(
        uuid = uuid,
        startedAt = startedAt,
        planId = bundle.plan.id,
        planName = bundle.plan.name,
        totalDuration = withinADay(trained.sumOf { it.active.seconds.toLong() }),
        aborted = aborted,
        exercises = trained,
    )
}

private fun withinADay(seconds: Long): Duration {
    val range = DurationRange.HISTORY
    return Duration(seconds.coerceIn(range.min.seconds.toLong(), range.max.seconds.toLong()).toInt())
}
