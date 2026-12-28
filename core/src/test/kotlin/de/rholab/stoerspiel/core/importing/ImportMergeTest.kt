// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.importing

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.PlayStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** SPEC 6.6, "Import-Konflikte". */
class ImportMergeTest {
    private fun exercise(id: String, name: String = id) =
        Exercise(id, name, Category.TECHNIQUE, Duration(60))

    private fun plan(vararg exercises: String, id: String = "abend", name: String = "Abend") =
        Plan(id, name, exercises.map { PlanEntry(it) })

    private val a = exercise("a")
    private val changed = exercise("a", "Anders")
    private val key = ItemKey(ImportType.EXERCISE, "a")
    private val planKey = ItemKey(ImportType.PLAN, "abend")

    private fun merge(
        exercises: List<Exercise> = listOf(a),
        plans: List<Plan> = listOf(plan("a")),
        local: LocalLibrary = LocalLibrary(),
        choices: Map<ItemKey, Resolution> = emptyMap(),
        allowOverwrite: Boolean = true,
    ) = ImportMerge.of(exercises, plans, local, choices, allowOverwrite)

    private fun Merge.item(key: ItemKey) = items.single { it.key == key }

    @Test
    fun whatIsNotThereIsWrittenAsItIs() {
        val merge = merge()

        assertEquals(listOf(a), merge.exercises)
        assertEquals(listOf(plan("a")), merge.plans)
        assertEquals(listOf(ItemState.NEW, ItemState.NEW), merge.items.map { it.state })
    }

    @Test
    fun theSameContentIsNoConflictAndNotWritten() {
        val local = LocalLibrary(mapOf("a" to a), mapOf("abend" to plan("a")))
        val merge = merge(local = local)

        assertEquals(emptyList(), merge.exercises)
        assertEquals(emptyList(), merge.plans)
        assertEquals(listOf(ItemState.IDENTICAL, ItemState.IDENTICAL), merge.items.map { it.state })
    }

    /** "Nach Normalisierung": the order of enum values in the model does not matter. */
    @Test
    fun theOrderOfEnumValuesMakesNoDifference() {
        val one = a.copy(playStyles = listOf(PlayStyle.entries[0], PlayStyle.entries[1]))
        val other = a.copy(playStyles = one.playStyles.reversed())

        assertEquals(ItemState.IDENTICAL, merge(listOf(one), emptyList(), LocalLibrary(mapOf("a" to other)))
            .item(key).state)
    }

    /** Nothing is destroyed unless the user says so. */
    @Test
    fun aConflictKeepsBothUnlessChosenOtherwise() {
        val merge = merge(local = LocalLibrary(mapOf("a" to changed)))

        assertEquals(ItemState.CONFLICT, merge.item(key).state)
        assertEquals(listOf(Resolution.KEEP_BOTH, Resolution.OVERWRITE, Resolution.SKIP), merge.item(key).options)
        assertEquals(Resolution.KEEP_BOTH, merge.item(key).resolution)
        assertEquals(listOf(exercise("a-2", "a")), merge.exercises)
        assertEquals(listOf(plan("a-2")), merge.plans)
    }

    @Test
    fun overwriting() {
        val merge = merge(local = LocalLibrary(mapOf("a" to changed)), choices = mapOf(key to Resolution.OVERWRITE))

        assertEquals(listOf(a), merge.exercises)
        assertEquals(listOf(plan("a")), merge.plans)
    }

    @Test
    fun skippingKeepsTheLocalOne() {
        val merge = merge(local = LocalLibrary(mapOf("a" to changed)), choices = mapOf(key to Resolution.SKIP))

        assertEquals(emptyList(), merge.exercises)
        assertEquals(listOf(plan("a")), merge.plans)
    }

    /** The new id is neither a local one nor one that the import brings itself. */
    @Test
    fun theNewIdIsFreeOnBothSides() {
        val second = exercise("a-2")
        val local = LocalLibrary(mapOf("a" to changed, "a-3" to null))
        val merge = merge(listOf(a, second), listOf(plan("a", "a-2", "a")), local)

        assertEquals(listOf("a-4", "a-2"), merge.exercises.map { it.id })
        assertEquals(listOf("a-4", "a-2", "a-4"), merge.plans.single().entries.map { it.exercise })
    }

    /** SPEC 4.8: a file the app cannot read is never replaced, and it cannot stand in for the imported one. */
    @Test
    fun anUnreadableLocalFileCanOnlyBeKept() {
        val merge = merge(local = LocalLibrary(mapOf("a" to null)), choices = mapOf(key to Resolution.OVERWRITE))

        assertEquals(listOf(Resolution.KEEP_BOTH), merge.item(key).options)
        assertEquals(listOf("a-2"), merge.exercises.map { it.id })
    }

    /** A plan cannot be skipped. */
    @Test
    fun conflictingPlans() {
        val local = LocalLibrary(mapOf("a" to a), mapOf("abend" to plan("a", "a")))

        val kept = merge(local = local, choices = mapOf(planKey to Resolution.SKIP))
        assertEquals(listOf(Resolution.KEEP_BOTH, Resolution.OVERWRITE), kept.item(planKey).options)
        assertEquals(listOf("abend-2"), kept.plans.map { it.id })
        assertEquals("abend-2", kept.item(planKey).targetId)

        val replaced = merge(local = local, choices = mapOf(planKey to Resolution.OVERWRITE))
        assertEquals(listOf(plan("a")), replaced.plans)
    }

    /**
     * The imported plan is the local one, but its exercise gets a new id: then it is another plan and must not
     * replace the local one silently.
     */
    @Test
    fun aPlanIsComparedAfterItsReferencesHaveChanged() {
        val local = LocalLibrary(mapOf("a" to changed), mapOf("abend" to plan("a")))
        val merge = merge(local = local)

        assertEquals(ItemState.CONFLICT, merge.item(planKey).state)
        assertEquals(listOf(plan("a-2", id = "abend-2", name = "Abend (2)")), merge.plans)
    }

    /** SPEC 6.6: nothing imported takes a name that is in use, whatever its id. */
    @Test
    fun aTakenNameIsNumbered() {
        val local = LocalLibrary(mapOf("x" to exercise("x", "Block")), mapOf("y" to plan("x", id = "y")))
        val merge = merge(listOf(exercise("a", "block"), exercise("b", "Block")), listOf(plan("a", "b")), local)

        assertEquals(listOf("block (2)", "Block (3)"), merge.exercises.map { it.name })
        assertEquals("block (2)", merge.item(key).name)
        assertEquals("Abend (2)", merge.plans.single().name)
    }

    @Test
    fun keepingBothNumbersTheNameToo() {
        val merge = merge(local = LocalLibrary(mapOf("a" to exercise("a", "a").copy(duration = Duration(90)))))

        assertEquals(listOf(exercise("a-2", "a (2)")), merge.exercises)
    }

    @Test
    fun overwritingKeepsTheNameThatItReplaces() {
        val merge = merge(local = LocalLibrary(mapOf("a" to changed)), choices = mapOf(key to Resolution.OVERWRITE))

        assertEquals(listOf("a"), merge.exercises.map { it.name })
    }

    /** Receiving the same thing again must not add another copy. */
    @Test
    fun onlyTheNumberInTheNameIsNoDifference() {
        val merge = merge(local = LocalLibrary(mapOf("a" to exercise("a", "a (2)"))), plans = emptyList())

        assertEquals(ItemState.IDENTICAL, merge.item(key).state)
        assertEquals(emptyList(), merge.exercises)
    }

    /** SPEC 6.9: the starter set never overwrites. */
    @Test
    fun withoutOverwriting() {
        val local = LocalLibrary(mapOf("a" to changed), mapOf("abend" to plan("a", "a")))
        val merge = merge(local = local, allowOverwrite = false, choices = mapOf(key to Resolution.OVERWRITE))

        assertEquals(listOf(Resolution.KEEP_BOTH, Resolution.SKIP), merge.item(key).options)
        assertEquals(listOf(Resolution.KEEP_BOTH), merge.item(planKey).options)
    }

    @Test
    fun whatIsNotAConflictHasNoChoice() {
        val item = merge().item(key)

        assertEquals(emptyList(), item.options)
        assertNull(item.resolution)
        assertEquals("a", item.targetId)
    }
}
