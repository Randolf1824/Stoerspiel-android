// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.importing

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.slug.Slug

/** What to do with an object whose id is taken by one with other content (SPEC 6.6). */
enum class Resolution { KEEP_BOTH, OVERWRITE, SKIP }

enum class ImportType { EXERCISE, PLAN }

/** An imported object, by the id it came with. */
data class ItemKey(val type: ImportType, val id: String)

enum class ItemState { NEW, IDENTICAL, CONFLICT }

/**
 * @property options what can be chosen; empty unless [state] is [ItemState.CONFLICT]
 * @property targetId the id the object has on this device afterwards
 */
data class ImportItem(
    val key: ItemKey,
    val name: String,
    val state: ItemState,
    val options: List<Resolution>,
    val resolution: Resolution?,
    val targetId: String,
)

/** What an import does: [exercises] and [plans] are what has to be written, under their final ids. */
data class Merge(val items: List<ImportItem>, val exercises: List<Exercise>, val plans: List<Plan>)

/**
 * The files of the data folder by the id in their name, in lower case. `null` stands for a file that is there but
 * cannot be read; it is never replaced.
 */
data class LocalLibrary(
    val exercises: Map<String, Exercise?> = emptyMap(),
    val plans: Map<String, Plan?> = emptyMap(),
)

/** Conflicts and renaming for QR codes, shared files and the starter set (SPEC 6.6, 6.9). */
object ImportMerge {
    /**
     * @param choices for conflicts; one that is not offered counts as not made
     * @param allowOverwrite `false` for the starter set, which never replaces a file
     */
    fun of(
        exercises: List<Exercise>,
        plans: List<Plan>,
        local: LocalLibrary,
        choices: Map<ItemKey, Resolution> = emptyMap(),
        allowOverwrite: Boolean = true,
    ): Merge {
        val merged = merge(
            ImportType.EXERCISE, exercises, local.exercises, choices, allowOverwrite,
            canSkip = true, { it.id }, { it.name }, { exercise, id, name -> exercise.copy(id = id, name = name) },
        )
        // The references are adjusted first: a plan that now names another exercise is another plan.
        val renamed = merged.items
            .filter { it.targetId != it.key.id }
            .associate { it.key.id to it.targetId }
        val adjusted = plans.map { plan ->
            plan.copy(entries = plan.entries.map { it.copy(exercise = renamed[it.exercise] ?: it.exercise) })
        }
        val mergedPlans = merge(
            ImportType.PLAN, adjusted, local.plans, choices, allowOverwrite,
            canSkip = false, { it.id }, { it.name }, { plan, id, name -> plan.copy(id = id, name = name) },
        )
        return Merge(merged.items + mergedPlans.items, merged.written, mergedPlans.written)
    }

    private class Part<T>(val items: List<ImportItem>, val written: List<T>)

    private fun <T : Document> merge(
        type: ImportType,
        incoming: List<T>,
        local: Map<String, T?>,
        choices: Map<ItemKey, Resolution>,
        allowOverwrite: Boolean,
        canSkip: Boolean,
        id: (T) -> String,
        name: (T) -> String,
        renamed: (T, String, String) -> T,
    ): Part<T> {
        val items = mutableListOf<ImportItem>()
        val written = mutableListOf<T>()
        // A new id must not hit a local file, nor another object of this import.
        val taken = (local.keys + incoming.map(id)).toMutableSet()
        // Names in use: of the local files by their id, and of what this import writes.
        val localNames = local.mapNotNull { (id, document) -> document?.let { id to Names.key(name(it)) } }.toMap()
        val newNames = mutableSetOf<String>()
        for (document in incoming) {
            val key = ItemKey(type, id(document))
            val existing = local[id(document)]
            val state = when {
                id(document) !in local -> ItemState.NEW
                existing != null &&
                    normalized(renamed(existing, id(document), unnumbered(name(existing), name(document)))) ==
                    normalized(document) -> ItemState.IDENTICAL
                else -> ItemState.CONFLICT
            }
            val options = if (state != ItemState.CONFLICT) {
                emptyList()
            } else {
                listOfNotNull(
                    Resolution.KEEP_BOTH,
                    Resolution.OVERWRITE.takeIf { allowOverwrite && existing != null },
                    Resolution.SKIP.takeIf { canSkip && existing != null },
                )
            }
            val resolution = options.firstOrNull { it == choices[key] } ?: options.firstOrNull()
            val targetId = if (resolution == Resolution.KEEP_BOTH) {
                Slug.unique(id(document), taken).also(taken::add)
            } else {
                id(document)
            }
            var finalName = name(document)
            if (state == ItemState.NEW || resolution == Resolution.OVERWRITE || resolution == Resolution.KEEP_BOTH) {
                // The file that is replaced gives its name free.
                val taken = localNames.filterKeys { it != targetId }.values.toSet() + newNames
                finalName = Names.numbered(finalName, taken)
                newNames += Names.key(finalName)
                written += renamed(document, targetId, finalName)
            }
            items += ImportItem(key, finalName, state, options, resolution, targetId)
        }
        return Part(items, written)
    }

    // "Block (2)" counts as "Block": the number was added by an earlier import (SPEC 6.6).
    private fun unnumbered(local: String, incoming: String): String {
        val number = local.removePrefix("$incoming (").removeSuffix(")")
        val added = local == "$incoming ($number)" && number.toIntOrNull()?.let { it >= 2 } == true
        return if (added) incoming else local
    }

    // The emitter writes every object in one way, whatever order the model has its values in.
    private fun normalized(document: Document) = JsonEmitter.write(document, JsonStyle.COMPACT)
}
