// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.importing.LocalLibrary
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.validation.Issue

/** One file of the data folder, whether the app can use it or not (SPEC 4.8). */
sealed interface LibraryFile<out T : Document> {
    val fileName: String
    val lastModified: Long

    /** @property warnings for example unknown fields, which saving the document drops (SPEC 4.1) */
    data class Valid<T : Document>(
        override val fileName: String,
        override val lastModified: Long,
        val document: T,
        val warnings: List<Issue>,
    ) : LibraryFile<T>

    data class Invalid(
        override val fileName: String,
        override val lastModified: Long,
        val issues: List<Issue>,
    ) : LibraryFile<Nothing>

    /** The storage did not hand out the content. */
    data class Unreadable(override val fileName: String, override val lastModified: Long) : LibraryFile<Nothing>
}

/**
 * @property exercises sorted by file name, as [plans] are
 * @property schedule `null` if there is no schedule file, which counts as an empty schedule (SPEC 4.10)
 */
data class Library(
    val exercises: List<LibraryFile<Exercise>>,
    val plans: List<LibraryFile<Plan>>,
    val schedule: LibraryFile<Schedule>?,
) {
    /** The ids of all files of exercises, also those the app cannot use: a save over them is refused. */
    fun takenExerciseIds(): Set<String> =
        exercises.mapTo(mutableSetOf()) { it.fileName.removeSuffix(".json").lowercase() }

    /** [Names.key] of the names of the readable exercises other than [except] (SPEC 6.2). */
    fun exerciseNames(except: String? = null): Set<String> = exercises.filterIsInstance<LibraryFile.Valid<Exercise>>()
        .map { it.document }.filter { it.id != except }.mapTo(mutableSetOf()) { Names.key(it.name) }

    /** As [exerciseNames], for plans. */
    fun planNames(except: String? = null): Set<String> = plans.filterIsInstance<LibraryFile.Valid<Plan>>()
        .map { it.document }.filter { it.id != except }.mapTo(mutableSetOf()) { Names.key(it.name) }

    /** The readable plans that contain [exerciseId]; deleting the exercise leaves them without it (SPEC 6.2). */
    fun plansUsing(exerciseId: String): List<Plan> = plans.filterIsInstance<LibraryFile.Valid<Plan>>()
        .map { it.document }.filter { plan -> plan.entries.any { it.exercise == exerciseId } }

    /** The days on which [planId] is scheduled, Monday first; none if the schedule is missing or invalid (SPEC 6.4). */
    fun daysOf(planId: String): List<Weekday> {
        val days = (schedule as? LibraryFile.Valid<Schedule>)?.document?.days ?: return emptyList()
        return Weekday.entries.filter { days[it] == planId }
    }
}

/** The files by the id in their name, as an import compares against them. */
fun Library.localFiles() = LocalLibrary(byId(exercises), byId(plans))

private fun <T : Document> byId(files: List<LibraryFile<T>>): Map<String, T?> = files
    .groupBy { it.fileName.removeSuffix(".json").removeSuffix(".JSON").lowercase() }
    // Two names that differ only in case are one file on some systems: then neither may be touched.
    .mapValues { (_, named) -> (named.singleOrNull() as? LibraryFile.Valid<T>)?.document }

sealed interface LibraryState {
    data object Loading : LibraryState

    data class Loaded(val library: Library) : LibraryState

    /** The data folder could not be listed. */
    data object Failed : LibraryState
}

/** How an import ended. */
enum class ImportOutcome {
    DONE,

    /** The folder is not as the preview saw it; nothing was written. */
    CHANGED,

    /** Nothing was taken over. */
    FAILED,

    /** Writing failed and what had been written could not be undone either. */
    FAILED_PARTLY,
}

enum class SaveResult {
    SAVED,

    /** There is a file of that name which the app could not read; it is never overwritten (SPEC 4.8). */
    REFUSED,

    FAILED,
}

enum class DeleteResult {
    DELETED,

    /**
     * The plan is deleted, but the schedule still names it: the schedule is invalid, which the app does not overwrite
     * (SPEC 4.10), or it could not be written. The days count as "no plan" (SPEC 4.8).
     */
    DELETED_SCHEDULE_KEPT,

    FAILED,
}

enum class CreateResult {
    CREATED,

    /** There is a file of that name, readable or not; it is never replaced by a new exercise (SPEC 6.2). */
    EXISTS,

    FAILED,
}
