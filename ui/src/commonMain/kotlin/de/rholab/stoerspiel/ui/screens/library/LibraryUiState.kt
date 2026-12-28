// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.Weekday

enum class LibraryTab { EXERCISES, PLANS }

enum class LibraryStatus { LOADING, READY, FAILED }

/** @property duration effective duration as `mm:ss` */
data class ExerciseRow(
    val id: String,
    val name: String,
    val category: Category,
    val duration: String,
    val diagram: Diagram? = null,
)

enum class QuestionKind { COPY, DELETE, DELETE_PLAN }

/**
 * The question before an exercise is copied or deleted, or a plan is deleted (SPEC 6.1, 6.4).
 *
 * @property usedByPlans names of the plans that use the exercise, for deleting it
 * @property days days of the week on which the plan stands; deleting it takes them out
 */
data class LibraryQuestion(
    val kind: QuestionKind,
    val id: String,
    val name: String,
    val usedByPlans: List<String> = emptyList(),
    val days: List<Weekday> = emptyList(),
)

enum class LibraryFailure { COPY, DELETE, DELETE_PLAN }

/** @property missing number of exercises the plan refers to that are not there; then it cannot be started */
data class PlanRow(val id: String, val name: String, val entries: Int, val missing: Int)

/**
 * The first error of a file.
 *
 * @property code of SPEC 4.11; TODO(spec): translated messages (SPEC 4.8) come with a detail view
 * @property more number of further errors
 */
data class Problem(
    val code: String,
    val line: Int?,
    val column: Int?,
    val path: String,
    val more: Int,
    val args: Map<String, String> = emptyMap(),
)

/**
 * A file the app cannot use.
 *
 * @property fileName safe to show
 * @property problem `null` if the storage did not hand out the content
 */
data class BrokenRow(val fileName: String, val problem: Problem?)

/**
 * @property exercises what matches the search and the filters, as [plans] is what matches the search
 * @property brokenExercises always shown, search and filters do not hide errors (SPEC 6.1)
 * @property question asked at the moment, about one exercise or plan
 * @property failure what could not be done with the last one
 */
data class LibraryUiState(
    val status: LibraryStatus,
    val tab: LibraryTab = LibraryTab.EXERCISES,
    val query: String = "",
    val categories: Set<Category> = emptySet(),
    val playStyles: Set<PlayStyle> = emptySet(),
    val rubbers: Set<Rubber> = emptySet(),
    val sort: LibrarySort = LibrarySort.NAME,
    val filtersOpen: Boolean = false,
    val exercises: List<ExerciseRow> = emptyList(),
    val plans: List<PlanRow> = emptyList(),
    val brokenExercises: List<BrokenRow> = emptyList(),
    val brokenPlans: List<BrokenRow> = emptyList(),
    val question: LibraryQuestion? = null,
    val failure: LibraryFailure? = null,
)

sealed interface LibraryAction {
    data class SelectTab(val tab: LibraryTab) : LibraryAction
    data class Search(val query: String) : LibraryAction
    data object ToggleFilters : LibraryAction
    data class ToggleCategory(val category: Category) : LibraryAction
    data class TogglePlayStyle(val playStyle: PlayStyle) : LibraryAction
    data class ToggleRubber(val rubber: Rubber) : LibraryAction
    data object ClearFilters : LibraryAction
    data class SortBy(val sort: LibrarySort) : LibraryAction

    data class AskCopy(val id: String) : LibraryAction

    /** @property suffix for the name of the copy, in the language of the app */
    data class ConfirmCopy(val suffix: String) : LibraryAction
    data class AskDelete(val id: String) : LibraryAction
    data class AskDeletePlan(val id: String) : LibraryAction
    data object ConfirmDelete : LibraryAction
    data object DismissQuestion : LibraryAction

    // For the navigation, which opens the editors; the library itself does not change.
    data class OpenExercise(val id: String) : LibraryAction
    data object NewExercise : LibraryAction

    /** The codes of an exercise (SPEC 6.6). */
    data class ShareExercise(val id: String) : LibraryAction

    /** The codes of a plan (SPEC 6.6). */
    data class SharePlan(val id: String) : LibraryAction
    data class OpenPlan(val id: String) : LibraryAction
    data object NewPlan : LibraryAction

    /** A plan of somebody else, from a code or a file (SPEC 6.6). */
    data object ScanPlan : LibraryAction
    data object OpenPlanFile : LibraryAction
}
