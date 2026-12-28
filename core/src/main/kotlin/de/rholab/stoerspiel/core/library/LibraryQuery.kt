// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.library

import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import java.text.Collator
import java.util.Locale

private const val SECONDS_PER_MINUTE = 60

/** The orders of SPEC 6.1. */
enum class LibrarySort { NAME, CATEGORY, MODIFIED }

/** A document of the library together with what its file tells about it. */
data class Listed<out T>(val item: T, val fileName: String, val lastModified: Long)

/** An empty set does not restrict anything. */
data class ExerciseFilter(
    val query: String = "",
    val categories: Set<Category> = emptySet(),
    val playStyles: Set<PlayStyle> = emptySet(),
    val rubbers: Set<Rubber> = emptySet(),
) {
    fun matches(exercise: Exercise): Boolean = exercise.name.contains(query, ignoreCase = true) &&
        (categories.isEmpty() || exercise.category in categories) &&
        suits(exercise.playStyles, playStyles) &&
        suits(exercise.rubbers, rubbers)

    // An exercise without values suits everybody (SPEC 4.3).
    private fun <T> suits(values: List<T>, selected: Set<T>) =
        selected.isEmpty() || values.isEmpty() || values.any { it in selected }
}

/** The duration is per player, so changing players doubles it (SPEC 4.4). */
val Exercise.effectiveDuration: Duration
    get() = if (playerSwitch) Duration(duration.seconds * 2) else duration

/** `mm:ss`, the same in every language (SPEC 3). */
fun clockTime(duration: Duration): String {
    val minutes = (duration.seconds / SECONDS_PER_MINUTE).toString().padStart(2, '0')
    val seconds = (duration.seconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')
    return "$minutes:$seconds"
}

fun queryExercises(
    items: List<Listed<Exercise>>,
    filter: ExerciseFilter,
    sort: LibrarySort,
    locale: Locale,
): List<Listed<Exercise>> {
    val byName = byName<Exercise>(locale) { it.name }
    val order = when (sort) {
        LibrarySort.NAME -> byName
        LibrarySort.CATEGORY -> compareBy<Listed<Exercise>> { it.item.category }.then(byName)
        LibrarySort.MODIFIED -> newestFirst<Exercise>().then(byName)
    }
    return items.filter { filter.matches(it.item) }.sortedWith(order.thenBy { it.fileName })
}

/** Plans have no category, so that order is the one by name. */
fun queryPlans(items: List<Listed<Plan>>, query: String, sort: LibrarySort, locale: Locale): List<Listed<Plan>> {
    val byName = byName<Plan>(locale) { it.name }
    val order = if (sort == LibrarySort.MODIFIED) newestFirst<Plan>().then(byName) else byName
    return items.filter { it.item.name.contains(query, ignoreCase = true) }.sortedWith(order.thenBy { it.fileName })
}

// A collator sorts umlauts next to their letters and does not put capitals first.
private fun <T> byName(locale: Locale, name: (T) -> String): Comparator<Listed<T>> {
    val collator = Collator.getInstance(locale)
    return Comparator { a, b -> collator.compare(name(a.item), name(b.item)) }
}

private fun <T> newestFirst(): Comparator<Listed<T>> = compareByDescending { it.lastModified }
