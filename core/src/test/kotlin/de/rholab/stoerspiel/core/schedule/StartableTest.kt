// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.schedule

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StartableTest {
    private val exercises = mapOf("a" to Exercise("a", "A", Category.TECHNIQUE, Duration(60)))

    @Test
    fun aPlanWhoseExercisesAllExistCanBeStarted() {
        assertTrue(Plan("p", "P", listOf(PlanEntry("a"), PlanEntry("a"))).isStartable(exercises))
    }

    @Test
    fun oneMissingExerciseMakesAPlanNotStartable() {
        assertFalse(Plan("p", "P", listOf(PlanEntry("a"), PlanEntry("gone"))).isStartable(exercises))
    }
}
