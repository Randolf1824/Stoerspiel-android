// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.withLooseStrokes
import de.rholab.stoerspiel.core.editing.ExerciseField
import de.rholab.stoerspiel.core.editing.ExerciseForm
import de.rholab.stoerspiel.core.editing.FormError
import de.rholab.stoerspiel.core.editing.FormResult
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.slug.Slug
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.data.repo.CreateResult
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.settings.LeftHandedStore
import de.rholab.stoerspiel.data.settings.MemoryLeftHandedStore
import de.rholab.stoerspiel.data.repo.SaveResult
import de.rholab.stoerspiel.nav.SLIDE_MILLIS
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorAction
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorUiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A little more than the movement, so that the last frame is drawn before the list changes.
private const val SETTLE_MILLIS = 50L

/** What the screen has to do besides showing the state. */
sealed interface EditorEvent {
    data object Close : EditorEvent
}

/**
 * The editor for one exercise (SPEC 6.2), new if [exerciseId] is `null`. One instance belongs to one visit of the
 * editor, so that nothing of an earlier edit is left in the next one.
 */
class ExerciseEditorViewModel(
    private val repository: LibraryRepository,
    private val exerciseId: String?,
    private val leftHanded: LeftHandedStore = MemoryLeftHandedStore(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(ExerciseEditorUiState(EditorStatus.LOADING, isNew = exerciseId == null))
    val state: StateFlow<ExerciseEditorUiState> = mutableState.asStateFlow()

    private val channel = Channel<EditorEvent>(Channel.UNLIMITED)
    val events: Flow<EditorEvent> = channel.receiveAsFlow()

    // What the form looked like when it was loaded; the difference is what is not saved yet.
    private var initial = ExerciseForm(id = "", name = "", category = null, duration = "")

    // A new exercise takes its id from the name until the user chooses one.
    private var idChosen = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val library = (repository.state.first { it !is LibraryState.Loading } as? LibraryState.Loaded)?.library
        if (library == null) {
            mutableState.update { it.copy(status = EditorStatus.MISSING) }
            return
        }
        if (exerciseId == null) {
            mutableState.update {
                it.copy(status = EditorStatus.READY, form = initial)
            }
            return
        }
        val file = library.exercises.firstOrNull { (it as? LibraryFile.Valid)?.document?.id == exerciseId }
        if (file !is LibraryFile.Valid) {
            mutableState.update { it.copy(status = EditorStatus.MISSING) }
            return
        }
        initial = ExerciseForm.of(file.document)
        val dropped = file.warnings.filter { it.code == "schema.unknown_field" && it.severity == Severity.WARNING }
            .mapNotNull { it.args["field"] }
        mutableState.update { it.copy(status = EditorStatus.READY, form = initial, droppedFields = dropped) }
    }

    fun onAction(action: ExerciseEditorAction) {
        when (action) {
            is ExerciseEditorAction.NameChanged -> changeName(action.name)
            is ExerciseEditorAction.IdChanged -> if (isNew) {
                idChosen = true
                edit(ExerciseField.ID) { it.copy(id = action.id) }
            }
            is ExerciseEditorAction.CategoryChosen -> edit(ExerciseField.CATEGORY) { it.copy(category = action.category) }
            is ExerciseEditorAction.DurationChanged -> edit(ExerciseField.DURATION) { it.copy(duration = action.duration) }
            is ExerciseEditorAction.StepDuration ->
                edit(ExerciseField.DURATION) { it.stepDuration(action.seconds) }
            is ExerciseEditorAction.TogglePlayStyle ->
                edit(null) { it.copy(playStyles = it.playStyles.toggle(action.playStyle)) }
            is ExerciseEditorAction.ToggleRubber -> edit(null) { it.copy(rubbers = it.rubbers.toggle(action.rubber)) }
            is ExerciseEditorAction.LanguageChosen -> edit(null) { it.copy(language = action.language) }
            is ExerciseEditorAction.DescriptionChanged ->
                edit(ExerciseField.DESCRIPTION) { it.copy(description = action.description) }
            ExerciseEditorAction.Save -> save()
            ExerciseEditorAction.OpenDiagram -> mutableState.update {
                it.copy(builder = DiagramEdit(opened(it.form.diagram)))
            }
            is ExerciseEditorAction.DiagramEdited -> mutableState.update {
                if (it.builder == null) it else it.copy(builder = action.edit)
            }
            ExerciseEditorAction.CloseDiagram -> closeDiagram()
            ExerciseEditorAction.Back ->
                if (mutableState.value.builder != null) {
                    closeDiagram()
                } else if (mutableState.value.dirty) mutableState.update { it.copy(discardAsked = true) } else close()
            ExerciseEditorAction.ConfirmDiscard -> {
                mutableState.update { it.copy(discardAsked = false) }
                close()
            }
            ExerciseEditorAction.DismissDialog -> mutableState.update { it.copy(discardAsked = false) }
            // Opening the codes is up to the activity.
            ExerciseEditorAction.Share -> Unit
        }
    }

    private val isNew get() = exerciseId == null

    private fun opened(diagram: Diagram?) = (diagram ?: Diagram()).withLooseStrokes()

    private fun closeDiagram() {
        val builder = mutableState.value.builder ?: return
        // Without a change the drawing stays as it was, also where opening had converted it.
        if (builder.diagram != opened(mutableState.value.form.diagram)) {
            edit(null) { it.copy(diagram = builder.result) }
        }
        mutableState.update { it.copy(builder = null) }
    }

    private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value

    private fun changeName(name: String) {
        edit(ExerciseField.NAME) { form ->
            val next = form.copy(name = name)
            if (isNew && !idChosen) next.copy(id = Slug.unique(name, takenIds())) else next
        }
    }

    private fun edit(field: ExerciseField?, change: (ExerciseForm) -> ExerciseForm) = mutableState.update { state ->
        val form = change(state.form)
        state.copy(
            form = form,
            dirty = form != initial,
            // The error of a field is out of date once the field changes; the id depends on the name.
            errors = state.errors.filterNot { it.field == field || (field == ExerciseField.NAME && it.field == ExerciseField.ID) },
            saveFailed = false,
            discardAsked = false,
        )
    }

    private val library get() = (repository.state.value as? LibraryState.Loaded)?.library

    private fun takenIds(): Set<String> = library?.takenExerciseIds().orEmpty()

    private fun save() {
        val state = mutableState.value
        if (state.saving || state.status != EditorStatus.READY) return
        // A name that was double before stays allowed as long as it is not changed.
        val renamed = isNew || Names.key(state.form.name) != Names.key(initial.name)
        val names = library?.exerciseNames(except = exerciseId).orEmpty()
        val result = state.form.validate(if (isNew) takenIds() else emptySet(), if (renamed) names else emptySet())
        if (result is FormResult.Invalid) {
            mutableState.update { it.copy(errors = result.errors, refused = it.refused + 1) }
            return
        }
        mutableState.update { it.copy(saving = true, errors = emptyList(), saveFailed = false) }
        viewModelScope.launch { write((result as FormResult.Valid).exercise) }
    }

    // A new name is also a new id and file name (SPEC 6.2).
    private suspend fun update(exercise: Exercise): Boolean {
        val to = if (exercise.name == initial.name.trim()) {
            exercise.id
        } else {
            Slug.unique(exercise.name, takenIds() - exercise.id)
        }
        if (to == exercise.id) return repository.save(exercise, refresh = false) == SaveResult.SAVED
        val renamed = repository.rename(exercise.copy(id = to), from = exercise.id, refresh = false)
        if (renamed != SaveResult.SAVED) return false
        leftHanded.renameExercise(exercise.id, to)
        return true
    }

    private suspend fun write(exercise: Exercise) {
        val saved = if (isNew) {
            when (repository.create(exercise, refresh = false)) {
                CreateResult.CREATED -> true
                CreateResult.EXISTS -> {
                    mutableState.update {
                        it.copy(
                            saving = false,
                            errors = listOf(FormError(ExerciseField.ID, "id.taken")),
                            refused = it.refused + 1,
                        )
                    }
                    return
                }
                CreateResult.FAILED -> false
            }
        } else {
            update(exercise)
        }
        if (saved) leaveAndRefresh() else mutableState.update { it.copy(saving = false, saveFailed = true, refused = it.refused + 1) }
    }

    // The editor closes at once. The folder is read again only after the editor has slid out: a list that gains or
    // loses a row while the page moves made the movement stutter. The reading must not be stopped when this
    // ViewModel is cleared at the end of the movement.
    private suspend fun leaveAndRefresh() {
        close()
        withContext(NonCancellable) {
            delay(SLIDE_MILLIS + SETTLE_MILLIS)
            repository.refresh()
        }
    }

    private fun close() {
        channel.trySend(EditorEvent.Close)
    }
}
