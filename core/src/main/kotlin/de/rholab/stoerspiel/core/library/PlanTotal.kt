// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.library

import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.PlanEntry

/**
 * @property duration the sum of everything that can be counted
 * @property complete `false` if an exercise of the plan is missing: [duration] is then only a part
 */
data class PlanTotal(val duration: Duration, val complete: Boolean)

/**
 * The total time of a plan (SPEC 6.4, 6.5): for every entry countdown + duration × (2 with a player switch) + pause.
 * The pause after the last entry is not counted. An entry whose exercise is missing only counts its pause.
 *
 * @param countdown the countdown before every entry; `null` if it is turned off
 */
fun planTotal(entries: List<PlanEntry>, exercises: Map<String, Exercise>, countdown: Duration?): PlanTotal {
    var seconds = 0
    var complete = true
    entries.forEachIndexed { index, entry ->
        val exercise = exercises[entry.exercise]
        if (exercise == null) {
            complete = false
        } else {
            val players = if (entry.playerSwitch ?: exercise.playerSwitch) 2 else 1
            seconds += (countdown?.seconds ?: 0) + (entry.duration ?: exercise.duration).seconds * players
        }
        if (index < entries.lastIndex) seconds += entry.pauseAfter?.seconds ?: 0
    }
    return PlanTotal(Duration(seconds), complete)
}
