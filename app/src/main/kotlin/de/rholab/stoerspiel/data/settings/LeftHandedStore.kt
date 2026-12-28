// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.settings

import de.rholab.stoerspiel.core.diagram.Handedness
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Who is left-handed at which exercise of which plan (SPEC 4.5). App internal, not part of any file. */
interface LeftHandedStore {
    /** By the id of the exercise; who is not listed is right-handed. */
    fun leftHanded(planId: String): Flow<Map<String, Handedness>>

    suspend fun setLeftHanded(planId: String, exerciseId: String, hands: Handedness)

    /** Everything of the plan at once; an empty map forgets the plan. */
    suspend fun replaceLeftHanded(planId: String, hands: Map<String, Handedness>)

    /** A renamed exercise or plan keeps who is left-handed (SPEC 6.2). */
    suspend fun renameExercise(from: String, to: String)

    suspend fun renamePlan(from: String, to: String)
}

/** For previews and tests: nothing outlives the process. */
class MemoryLeftHandedStore : LeftHandedStore {
    private val plans = MutableStateFlow(emptyMap<String, Map<String, Handedness>>())

    override fun leftHanded(planId: String) = plans.map { it[planId].orEmpty() }

    override suspend fun setLeftHanded(planId: String, exerciseId: String, hands: Handedness) = plans.update {
        val plan = it[planId].orEmpty()
        it + (planId to if (hands == Handedness()) plan - exerciseId else plan + (exerciseId to hands))
    }

    override suspend fun replaceLeftHanded(planId: String, hands: Map<String, Handedness>) = plans.update {
        it + (planId to hands.filterValues { value -> value != Handedness() })
    }

    override suspend fun renameExercise(from: String, to: String) = plans.update { all ->
        all.mapValues { (_, hands) -> hands.mapKeys { if (it.key == from) to else it.key } }
    }

    override suspend fun renamePlan(from: String, to: String) = plans.update {
        val hands = it[from] ?: return@update it
        it - from + (to to hands)
    }
}
