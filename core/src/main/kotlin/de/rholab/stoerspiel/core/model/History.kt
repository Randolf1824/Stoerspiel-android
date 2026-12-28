// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** The exported training log (SPEC 5.3). The entries are in no particular order. */
data class History(val exportedAt: Timestamp, val entries: List<HistoryEntry>) : Document

/** One training. [planId] and [planName] are those at its start. */
data class HistoryEntry(
    val uuid: String,
    val startedAt: Timestamp,
    val planId: String,
    val planName: String,
    val totalDuration: Duration,
    val aborted: Boolean,
    val exercises: List<HistoryExercise>,
    val partner: String? = null,
    val note: String? = null,
)

/** One entry of the plan. [active] is the time played; [skipped] is `false` only if it was played to the end. */
data class HistoryExercise(val id: String, val name: String, val active: Duration, val skipped: Boolean)
