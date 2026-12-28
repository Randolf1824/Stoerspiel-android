// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** SPEC 4.7: a plan with all exercises it names. */
class BundleOfTest {
    private fun exercise(id: String) = Exercise(id, id, Category.WARMUP, Duration(60))

    private val plan = Plan("p", "P", listOf(PlanEntry("b"), PlanEntry("a"), PlanEntry("b")))

    @Test
    fun everyExerciseOnceInTheOrderOfThePlan() {
        val library = listOf("a", "b", "c").associateWith(::exercise)

        assertEquals(listOf("b", "a"), bundleOf(plan, library)!!.exercises.map { it.id })
    }

    @Test
    fun aMissingExerciseMakesNoBundle() {
        assertNull(bundleOf(plan, mapOf("a" to exercise("a"))))
    }
}
