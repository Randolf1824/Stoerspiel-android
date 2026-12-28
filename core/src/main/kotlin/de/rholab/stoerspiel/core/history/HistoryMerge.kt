// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry

/**
 * What an import would do (SPEC 5.2).
 *
 * @property new the trainings to add
 * @property known number of trainings that are there already and stay as they are
 */
data class HistoryMerge(val new: List<HistoryEntry>, val known: Int)

/** Trainings are told apart by their `uuid` only: a local one is kept even if the file differs from it. */
fun mergeHistory(file: History, localUuids: Set<String>): HistoryMerge {
    val new = file.entries.filter { it.uuid !in localUuids }
    return HistoryMerge(new, known = file.entries.size - new.size)
}
