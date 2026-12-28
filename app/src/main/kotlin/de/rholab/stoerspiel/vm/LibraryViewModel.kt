// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.data.undo.Undo
import kotlinx.coroutines.flow.first
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.editing.ExerciseForm
import de.rholab.stoerspiel.core.editing.FormResult
import de.rholab.stoerspiel.core.library.ExerciseFilter
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.library.Listed
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.library.effectiveDuration
import de.rholab.stoerspiel.core.library.queryExercises
import de.rholab.stoerspiel.core.library.queryPlans
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.core.validation.masked
import de.rholab.stoerspiel.data.repo.CreateResult
import de.rholab.stoerspiel.data.repo.DeleteResult
import de.rholab.stoerspiel.data.settings.LeftHandedStore
import de.rholab.stoerspiel.data.settings.MemoryLeftHandedStore
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.ui.screens.library.BrokenRow
import de.rholab.stoerspiel.ui.screens.library.LibraryFailure
import de.rholab.stoerspiel.ui.screens.library.LibraryQuestion
import de.rholab.stoerspiel.ui.screens.library.ExerciseRow
import de.rholab.stoerspiel.ui.screens.library.LibraryAction
import de.rholab.stoerspiel.ui.screens.library.LibraryStatus
import de.rholab.stoerspiel.ui.screens.library.LibraryTab
import de.rholab.stoerspiel.ui.screens.library.LibraryUiState
import de.rholab.stoerspiel.ui.screens.library.PlanRow
import de.rholab.stoerspiel.ui.screens.library.Problem
import de.rholab.stoerspiel.ui.screens.library.QuestionKind
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The library of the current data folder (SPEC 6.1). */
class LibraryViewModel(
    private val leftHanded: LeftHandedStore = MemoryLeftHandedStore(),
    private val offerUndo: (Undo) -> Unit = {},
    private val repositoryFor: (Uri) -> LibraryRepository,
) : ViewModel() {
    private data class Selection(
        val tab: LibraryTab = LibraryTab.EXERCISES,
        val filter: ExerciseFilter = ExerciseFilter(),
        val sort: LibrarySort = LibrarySort.NAME,
        val filtersOpen: Boolean = false,
        val question: LibraryQuestion? = null,
        val failure: LibraryFailure? = null,
    )

    private var folder: Uri? = null
    private val repository = MutableStateFlow<LibraryRepository?>(null)
    private val selection = MutableStateFlow(Selection())

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<LibraryUiState> = combine(
        repository.flatMapLatest { it?.state ?: flowOf(LibraryState.Loading) },
        selection,
        ::uiState,
    ).stateIn(viewModelScope, SharingStarted.Eagerly, LibraryUiState(LibraryStatus.LOADING))

    /** Shows [tree] and reads what changed in it. */
    fun open(tree: Uri) {
        if (tree != folder) {
            folder = tree
            // A question about an exercise of the other folder must not be answered here.
            selection.update { it.copy(question = null, failure = null) }
            repository.value = repositoryFor(tree)
        }
        refresh()
    }

    fun refresh() {
        val current = repository.value ?: return
        viewModelScope.launch { current.refresh() }
    }

    fun onAction(action: LibraryAction) {
        when (action) {
            is LibraryAction.AskCopy -> ask(QuestionKind.COPY, action.id)
            is LibraryAction.AskDelete -> ask(QuestionKind.DELETE, action.id)
            is LibraryAction.AskDeletePlan -> askPlan(action.id)
            is LibraryAction.ConfirmCopy -> answer(QuestionKind.COPY) { repository, id ->
                copy(repository, id, action.suffix)
            }
            LibraryAction.ConfirmDelete -> if (selection.value.question?.kind == QuestionKind.DELETE_PLAN) {
                answer(QuestionKind.DELETE_PLAN, ::deletePlan)
            } else {
                answer(QuestionKind.DELETE, ::deleteExercise)
            }
            else -> select(action)
        }
    }

    private fun content() = (repository.value?.state?.value as? LibraryState.Loaded)?.library

    private fun exercise(id: String) = content()?.exercises
        ?.filterIsInstance<LibraryFile.Valid<Exercise>>()?.firstOrNull { it.document.id == id }?.document

    private fun plan(id: String) = content()?.plans
        ?.filterIsInstance<LibraryFile.Valid<Plan>>()?.firstOrNull { it.document.id == id }?.document

    private fun ask(kind: QuestionKind, id: String) {
        val exercise = exercise(id) ?: return
        val plans = if (kind == QuestionKind.DELETE) content()?.plansUsing(id).orEmpty().map { it.name } else emptyList()
        selection.update {
            it.copy(question = LibraryQuestion(kind, id, exercise.name, plans), failure = null)
        }
    }

    private fun askPlan(id: String) {
        val content = content() ?: return
        val plan = plan(id) ?: return
        val question = LibraryQuestion(QuestionKind.DELETE_PLAN, id, plan.name, days = content.daysOf(id))
        selection.update { it.copy(question = question, failure = null) }
    }

    private suspend fun deleteExercise(repository: LibraryRepository, id: String): Boolean {
        val exercise = exercise(id)
        if (repository.deleteExercise(id) != DeleteResult.DELETED) return false
        if (exercise != null) {
            offerUndo(Undo(exercise.name) { repository.create(exercise) == CreateResult.CREATED })
        }
        return true
    }

    // A schedule that could not be changed keeps the day; it then counts as "no plan" (SPEC 4.8).
    private suspend fun deletePlan(repository: LibraryRepository, id: String): Boolean {
        val plan = plan(id)
        val hands = leftHanded.leftHanded(id).first()
        var days = emptyList<Weekday>()
        if (repository.deletePlan(id) { days = it } == DeleteResult.FAILED) return false
        leftHanded.replaceLeftHanded(id, emptyMap())
        if (plan != null) {
            offerUndo(
                Undo(plan.name) {
                    val restored = repository.restorePlan(plan, days) == CreateResult.CREATED
                    if (restored) leftHanded.replaceLeftHanded(id, hands)
                    restored
                },
            )
        }
        return true
    }

    // The question is gone before the work starts, so that a second tap finds nothing to confirm.
    private fun answer(kind: QuestionKind, work: suspend (LibraryRepository, String) -> Boolean) {
        val question = selection.value.question?.takeIf { it.kind == kind } ?: return
        val current = repository.value ?: return
        selection.update { it.copy(question = null) }
        viewModelScope.launch {
            if (!work(current, question.id) && repository.value === current) {
                val failure = when (kind) {
                    QuestionKind.COPY -> LibraryFailure.COPY
                    QuestionKind.DELETE -> LibraryFailure.DELETE
                    QuestionKind.DELETE_PLAN -> LibraryFailure.DELETE_PLAN
                }
                selection.update { it.copy(failure = failure) }
            }
        }
    }

    private suspend fun copy(repository: LibraryRepository, id: String, suffix: String): Boolean {
        val source = exercise(id) ?: return false
        val taken = content()?.takenExerciseIds() ?: return false
        val names = content()?.exerciseNames() ?: return false
        val result = ExerciseForm.of(source).asCopy(suffix, taken, names).validate(taken, names)
        return result is FormResult.Valid && repository.create(result.exercise) == CreateResult.CREATED
    }

    private fun select(action: LibraryAction) = selection.update {
        val filter = it.filter
        when (action) {
            is LibraryAction.SelectTab -> it.copy(tab = action.tab)
            is LibraryAction.Search -> it.copy(filter = filter.copy(query = action.query))
            LibraryAction.ToggleFilters -> it.copy(filtersOpen = !it.filtersOpen)
            is LibraryAction.ToggleCategory ->
                it.copy(filter = filter.copy(categories = filter.categories.toggle(action.category)))
            is LibraryAction.TogglePlayStyle ->
                it.copy(filter = filter.copy(playStyles = filter.playStyles.toggle(action.playStyle)))
            is LibraryAction.ToggleRubber ->
                it.copy(filter = filter.copy(rubbers = filter.rubbers.toggle(action.rubber)))
            LibraryAction.ClearFilters -> it.copy(filter = ExerciseFilter(query = filter.query))
            is LibraryAction.SortBy -> it.copy(sort = action.sort)
            // Handled by the navigation.
            is LibraryAction.OpenExercise, LibraryAction.NewExercise, is LibraryAction.ShareExercise,
            is LibraryAction.SharePlan,
            is LibraryAction.OpenPlan, LibraryAction.NewPlan,
            LibraryAction.ScanPlan, LibraryAction.OpenPlanFile,
            // Handled in onAction.
            is LibraryAction.AskCopy, is LibraryAction.ConfirmCopy,
            is LibraryAction.AskDelete, is LibraryAction.AskDeletePlan, LibraryAction.ConfirmDelete,
            -> it
            LibraryAction.DismissQuestion -> it.copy(question = null)
        }
    }

    private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value

    private fun uiState(library: LibraryState, selection: Selection): LibraryUiState {
        val base = LibraryUiState(
            status = LibraryStatus.READY,
            tab = selection.tab,
            query = selection.filter.query,
            categories = selection.filter.categories,
            playStyles = selection.filter.playStyles,
            rubbers = selection.filter.rubbers,
            sort = selection.sort,
            filtersOpen = selection.filtersOpen,
            question = selection.question,
            failure = selection.failure,
        )
        val content = when (library) {
            LibraryState.Loading -> return base.copy(status = LibraryStatus.LOADING)
            LibraryState.Failed -> return base.copy(status = LibraryStatus.FAILED)
            is LibraryState.Loaded -> library.library
        }
        val locale = Locale.getDefault()
        val exercises = content.exercises.valid()
        val known = exercises.mapTo(mutableSetOf()) { it.item.id }
        return base.copy(
            exercises = queryExercises(exercises, selection.filter, selection.sort, locale).map {
                val exercise = it.item
                ExerciseRow(
                    id = exercise.id,
                    name = exercise.name,
                    category = exercise.category,
                    duration = clockTime(exercise.effectiveDuration),
                    diagram = exercise.diagram,
                )
            },
            plans = queryPlans(content.plans.valid(), selection.filter.query, selection.sort, locale).map {
                val plan = it.item
                val missing = plan.entries.map { entry -> entry.exercise }.distinct().count { id -> id !in known }
                PlanRow(plan.id, plan.name, plan.entries.size, missing)
            },
            brokenExercises = content.exercises.broken(),
            brokenPlans = content.plans.broken(),
        )
    }

    private fun <T : Document> List<LibraryFile<T>>.valid() = filterIsInstance<LibraryFile.Valid<T>>()
        .map { Listed(it.document, it.fileName, it.lastModified) }

    private fun List<LibraryFile<Document>>.broken() = mapNotNull { file ->
        when (file) {
            is LibraryFile.Valid -> null
            is LibraryFile.Unreadable -> BrokenRow(masked(file.fileName), problem = null)
            is LibraryFile.Invalid -> BrokenRow(masked(file.fileName), firstProblem(file))
        }
    }

    private fun firstProblem(file: LibraryFile.Invalid): Problem {
        val errors = file.issues.filter { it.severity == Severity.ERROR }
        val first = errors.sortedWith(compareBy({ it.line }, { it.column })).first()
        return Problem(first.code, first.line, first.column, first.path, more = errors.size - 1, args = first.args)
    }
}
