// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Content of the sample set (SPEC 6.9). Format and file names are covered by the tests over all valid files. */
class StarterSetTest {
    private inline fun <reified T> documents(folder: String): List<T> =
        validFiles().filter { it.file.parentFile.path.endsWith("starter/$folder") }.map {
            assertIs<T>(Validator.validate(parsedFile(it.file), it.kind).document)
        }

    private val exercises by lazy { documents<Exercise>("exercises").associateBy { it.id } }
    private val plans by lazy { documents<Plan>("plans").associateBy { it.id } }

    @Test
    fun `holds the exercises and the plans`() {
        assertEquals(12, exercises.size)
        assertEquals(setOf("grenzau-tag-1-nachmittag", "grenzau-tag-1-vormittag", "grundlagen"), plans.keys)
    }

    @Test
    fun `plans use packaged exercises and do not end with a pause`() {
        for (plan in plans.values) {
            assertTrue(plan.entries.all { it.exercise in exercises }, plan.id)
            assertNull(plan.entries.last().pauseAfter, plan.id)
        }
    }

    @Test
    fun `diagrams show balls that go over the net and land on the table`() {
        for (exercise in exercises.values) {
            val arrows = exercise.diagram?.arrows.orEmpty()
            for (arrow in arrows) {
                assertTrue(arrow.to.x in -76..76 && arrow.to.y in -137..137, exercise.id)
                assertTrue(arrow.from.y * arrow.to.y < 0, exercise.id)
            }
            val balls = arrows.flatMap { arrow ->
                val first = arrow.n ?: return@flatMap emptyList()
                (first until first + arrow.times) + arrow.also
            }
            assertEquals((1..balls.size).toList(), balls.sorted(), exercise.id)
        }
    }
}
