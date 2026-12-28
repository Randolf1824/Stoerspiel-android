// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.editing.DurationStepper
import de.rholab.stoerspiel.core.editing.PlanField
import de.rholab.stoerspiel.core.editing.PlanForm
import de.rholab.stoerspiel.core.editing.PlanFormError
import de.rholab.stoerspiel.core.editing.PlanFormResult
import de.rholab.stoerspiel.core.library.ExerciseFilter
import de.rholab.stoerspiel.core.library.LibrarySort
import de.rholab.stoerspiel.core.library.Listed
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.library.effectiveDuration
import de.rholab.stoerspiel.core.library.planTotal
import de.rholab.stoerspiel.core.library.queryExercises
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.slug.Slug
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.data.repo.CreateResult
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.repo.Rename
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.data.repo.SaveResult
import de.rholab.stoerspiel.data.settings.LeftHandedStore
import de.rholab.stoerspiel.data.settings.MemoryLeftHandedStore
import de.rholab.stoerspiel.nav.SLIDE_MILLIS
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.plan.EntrySheetState
import de.rholab.stoerspiel.ui.screens.plan.ExercisePickerState
import de.rholab.stoerspiel.ui.screens.plan.PickerRow
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorAction
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorUiState
import de.rholab.stoerspiel.ui.screens.plan.PlanEntryRow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// A little more than the movement, so that the last frame is drawn before the list changes.
private const val SETTLE_MILLIS = 50L

/** The countdown before every exercise as long as nothing else is set (SPEC 6.5: on, 5 s). */
val DEFAULT_COUNTDOWN = Duration(5)

/**
 * The editor for one plan (SPEC 6.4), new if [planId] is `null`. One instance belongs to one visit of the editor.
 *
 * @param countdown the countdown before every exercise, which the total of the plan includes; `null` if it is off
 */
class PlanEditorViewModel(
    private val repository: LibraryRepository,
    private val planId: String?,
    countdowns: Flow<Duration?> = flowOf(DEFAULT_COUNTDOWN),
    private val leftHandedStore: LeftHandedStore = MemoryLeftHandedStore(),
) : ViewModel() {
    // By the id of the exercise. Saved with the plan, but not in its file (SPEC 4.5).
    private var initialHands: Map<String, Handedness> = emptyMap()
    private var hands: Map<String, Handedness> = emptyMap()
    private var entryHands = Handedness()
    private var countdown: Duration? = DEFAULT_COUNTDOWN

    private val mutableState = MutableStateFlow(PlanEditorUiState(EditorStatus.LOADING, isNew = planId == null))
    val state: StateFlow<PlanEditorUiState> = mutableState.asStateFlow()

    private val channel = Channel<EditorEvent>(Channel.UNLIMITED)
    val events: Flow<EditorEvent> = channel.receiveAsFlow()

    // What the form looked like when it was loaded; the difference is what is not saved yet.
    private var initial = PlanForm(id = "", name = "")

    // The exercises the plan can refer to; the names and times of the entries come from them.
    private var exercises: Map<String, Exercise> = emptyMap()

    private var listed: List<Listed<Exercise>> = emptyList()

    // The chosen exercises of the picker, in the order they were chosen, which is the order they are added in.
    private var picked: List<String> = emptyList()

    // The entry whose sheet is open, and the copy of the form that the sheet changes.
    private var entryIndex = 0
    private var entryDraft = initial

    // A new plan takes its id from the name until the user chooses one.
    private var idChosen = false

    private val isNew get() = planId == null

    // Renames from before this editor was opened do not concern it.
    private var followed = repository.renames.value.size

    init {
        viewModelScope.launch { repository.renames.collect(::follow) }
        viewModelScope.launch {
            countdowns.collect { value ->
                countdown = value
                mutableState.update { if (it.status == EditorStatus.READY) render(it, it.form) else it }
            }
        }
        viewModelScope.launch {
            load()
            // An exercise can be edited while the plan is open; the form itself stays as it is.
            repository.state.collect { state ->
                if (state !is LibraryState.Loaded) return@collect
                read(state.library.exercises)
                mutableState.update { if (it.status == EditorStatus.READY) render(it, it.form) else it }
            }
        }
    }

    // An exercise can be renamed in its editor over this one; the plan must not keep the old id (SPEC 6.2).
    private fun follow(renames: List<Rename>) {
        for (rename in renames.drop(followed)) {
            if (rename.kind != DocumentKind.EXERCISE) continue
            fun new(id: String) = if (id == rename.from) rename.to else id
            fun PlanForm.moved() = copy(entries = entries.map { it.copy(exercise = new(it.exercise)) })
            initial = initial.moved()
            entryDraft = entryDraft.moved()
            hands = hands.mapKeys { new(it.key) }
            initialHands = initialHands.mapKeys { new(it.key) }
            picked = picked.map(::new)
            mutableState.update { it.copy(form = it.form.moved()) }
        }
        followed = renames.size
    }

    private fun read(files: List<LibraryFile<Exercise>>) {
        val usable = files.filterIsInstance<LibraryFile.Valid<Exercise>>()
        listed = usable.map { Listed(it.document, it.fileName, it.lastModified) }
        exercises = usable.associate { it.document.id to it.document }
    }

    private suspend fun load() {
        val library = (repository.state.first { it !is LibraryState.Loading } as? LibraryState.Loaded)?.library
        if (library == null) {
            mutableState.update { it.copy(status = EditorStatus.MISSING) }
            return
        }
        read(library.exercises)
        if (planId == null) {
            mutableState.update { render(it.copy(status = EditorStatus.READY), initial) }
            return
        }
        val file = library.plans.firstOrNull { (it as? LibraryFile.Valid)?.document?.id == planId }
        if (file !is LibraryFile.Valid) {
            mutableState.update { it.copy(status = EditorStatus.MISSING) }
            return
        }
        initial = PlanForm.of(file.document)
        initialHands = leftHandedStore.leftHanded(planId).first()
        hands = initialHands
        val dropped = file.warnings.filter { it.code == "schema.unknown_field" && it.severity == Severity.WARNING }
            .mapNotNull { it.args["field"] }
        mutableState.update { render(it.copy(status = EditorStatus.READY, droppedFields = dropped), initial) }
    }

    fun onAction(action: PlanEditorAction) {
        when (action) {
            is PlanEditorAction.NameChanged -> changeName(action.name)
            is PlanEditorAction.DescriptionChanged ->
                edit(PlanField.DESCRIPTION) { it.copy(description = action.description) }
            is PlanEditorAction.IdChanged -> if (isNew) {
                idChosen = true
                edit(PlanField.ID) { it.copy(id = action.id) }
            }
            PlanEditorAction.Save -> save()
            PlanEditorAction.Back -> back()
            PlanEditorAction.ConfirmDiscard -> {
                mutableState.update { it.copy(discardAsked = false) }
                close()
            }
            PlanEditorAction.DismissDialog -> mutableState.update { it.copy(discardAsked = false) }
            is PlanEditorAction.MoveEntry -> edit(PlanField.ENTRIES) { it.move(action.from, action.to) }
            is PlanEditorAction.OpenEntry -> openEntry(action.index)
            is PlanEditorAction.EntryStep ->
                changeEntry { it.stepDuration(entryIndex, action.seconds, exercises) }
            is PlanEditorAction.EntryLeftHanded -> {
                entryHands = action.hands
                changeEntry { it }
            }
            is PlanEditorAction.EntryTime -> typeTime(action.text)
            is PlanEditorAction.EntrySwitch ->
                changeEntry { it.withPlayerSwitch(entryIndex, action.on, exercises) }
            is PlanEditorAction.PauseStep -> changeEntry { it.stepPause(entryIndex, action.seconds) }
            is PlanEditorAction.PauseTime -> typePause(action.text)
            PlanEditorAction.ApplyEntry -> {
                if (mutableState.value.entrySheet != null) {
                    val exercise = entryDraft.entries[entryIndex].exercise
                    hands = if (entryHands == Handedness()) hands - exercise else hands + (exercise to entryHands)
                }
                finishEntry { entryDraft }
            }
            PlanEditorAction.RemoveEntry -> finishEntry { it.removeAt(entryIndex) }
            is PlanEditorAction.DeleteEntry -> edit(PlanField.ENTRIES) { it.removeAt(action.index) }
            PlanEditorAction.CloseEntry -> mutableState.update { it.copy(entrySheet = null) }
            // Handled by the navigation.
            is PlanEditorAction.OpenExercise -> Unit
            PlanEditorAction.OpenPicker -> openPicker()
            is PlanEditorAction.PickerSearch -> changePicker { it.copy(query = action.query) }
            PlanEditorAction.PickerToggleFilters -> changePicker { it.copy(filtersOpen = !it.filtersOpen) }
            is PlanEditorAction.PickerToggleCategory ->
                changePicker { it.copy(categories = it.categories.toggle(action.category)) }
            is PlanEditorAction.PickerTogglePlayStyle ->
                changePicker { it.copy(playStyles = it.playStyles.toggle(action.playStyle)) }
            is PlanEditorAction.PickerToggleRubber ->
                changePicker { it.copy(rubbers = it.rubbers.toggle(action.rubber)) }
            PlanEditorAction.PickerClearFilters ->
                changePicker { it.copy(categories = emptySet(), playStyles = emptySet(), rubbers = emptySet()) }
            is PlanEditorAction.PickExercise -> pick(action.id)
            PlanEditorAction.AddPicked -> addPicked()
            PlanEditorAction.ClosePicker -> mutableState.update { it.copy(picker = null) }
        }
    }

    private fun back() {
        val state = mutableState.value
        when {
            state.entrySheet != null -> mutableState.update { it.copy(entrySheet = null) }
            state.picker != null -> mutableState.update { it.copy(picker = null) }
            state.dirty -> mutableState.update { it.copy(discardAsked = true) }
            else -> close()
        }
    }

    private fun openEntry(index: Int) {
        val form = mutableState.value.form
        if (index !in form.entries.indices) return
        entryIndex = index
        entryDraft = form
        entryHands = hands[form.entries[index].exercise] ?: Handedness()
        mutableState.update { it.copy(entrySheet = sheet()) }
    }

    private fun changeEntry(change: (PlanForm) -> PlanForm) {
        if (mutableState.value.entrySheet == null) return
        entryDraft = change(entryDraft)
        mutableState.update { it.copy(entrySheet = sheet()) }
    }

    private fun typeTime(text: String) {
        val typed = entryDraft.typeDuration(entryIndex, text, exercises)
        changeEntry { typed ?: it }
        if (typed == null) {
            mutableState.update { it.copy(entrySheet = it.entrySheet?.copy(timeError = PlanForm.typingError(text))) }
        }
    }

    private fun typePause(text: String) {
        val typed = entryDraft.typePause(entryIndex, text)
        changeEntry { typed ?: it }
        if (typed == null) {
            mutableState.update { it.copy(entrySheet = it.entrySheet?.copy(pauseError = PlanForm.typingError(text))) }
        }
    }

    private fun finishEntry(change: (PlanForm) -> PlanForm) {
        if (mutableState.value.entrySheet == null) return
        edit(PlanField.ENTRIES, change)
        mutableState.update { it.copy(entrySheet = null) }
    }

    /** What the sheet shows of the draft. */
    private fun sheet(): EntrySheetState {
        val entry = entryDraft.entries[entryIndex]
        val exercise = exercises[entry.exercise]
        val switch = entry.playerSwitch ?: exercise?.playerSwitch ?: false
        val duration = entry.duration ?: exercise?.duration
        val last = entryIndex == entryDraft.entries.lastIndex
        val pause = entry.pauseAfter?.seconds
        return EntrySheetState(
            leftHanded = entryHands.takeIf { exercise?.diagram != null },
            number = entryIndex + 1,
            count = entryDraft.entries.size,
            title = exercise?.name ?: entry.exercise,
            exerciseId = entry.exercise,
            missing = exercise == null,
            defaultDuration = exercise?.let { clockTime(it.duration) },
            defaultSwitch = exercise?.playerSwitch ?: false,
            duration = exercise?.let { duration?.let(::clockTime) },
            canShorten = duration != null && duration.seconds > DurationStepper.MIN_SECONDS,
            switch = switch,
            durationChanged = exercise != null && entry.duration != null,
            pause = entry.pauseAfter?.let(::clockTime),
            last = last,
            total = exercise?.let {
                val seconds = requireNotNull(duration).seconds * (if (switch) 2 else 1)
                clockTime(Duration(seconds + if (last) 0 else pause ?: 0))
            },
        )
    }

    private fun openPicker() {
        if (mutableState.value.status != EditorStatus.READY) return
        picked = emptyList()
        mutableState.update { it.copy(picker = filled(ExercisePickerState(), it.form)) }
    }

    private fun changePicker(change: (ExercisePickerState) -> ExercisePickerState) = mutableState.update { state ->
        val picker = state.picker ?: return@update state
        state.copy(picker = filled(change(picker), state.form))
    }

    private fun pick(id: String) {
        val picker = mutableState.value.picker ?: return
        picked = when {
            id in picked -> picked - id
            picker.full || id !in exercises -> picked
            else -> picked + id
        }
        changePicker { it }
    }

    private fun addPicked() {
        if (mutableState.value.picker == null || picked.isEmpty()) return
        edit(PlanField.ENTRIES) { form -> picked.fold(form) { added, id -> added.add(id) } }
        mutableState.update { it.copy(picker = null) }
    }

    /** The picker with the rows that match it. */
    private fun filled(picker: ExercisePickerState, form: PlanForm): ExercisePickerState {
        val filter = ExerciseFilter(picker.query, picker.categories, picker.playStyles, picker.rubbers)
        val rows = queryExercises(listed, filter, LibrarySort.NAME, Locale.getDefault()).map { (exercise) ->
            PickerRow(
                id = exercise.id,
                name = exercise.name,
                category = exercise.category,
                duration = clockTime(exercise.effectiveDuration),
                chosen = exercise.id in picked,
            )
        }
        return picker.copy(
            rows = rows,
            chosen = picked.size,
            full = form.entries.size + picked.size >= PlanForm.MAX_ENTRIES,
        )
    }

    private fun <T> Set<T>.toggle(value: T) = if (value in this) this - value else this + value

    private fun changeName(name: String) {
        edit(PlanField.NAME) { form ->
            val next = form.copy(name = name)
            if (isNew && !idChosen) next.copy(id = Slug.unique(name, takenIds())) else next
        }
    }

    private fun edit(field: PlanField?, change: (PlanForm) -> PlanForm) = mutableState.update { state ->
        val form = change(state.form)
        render(state, form).copy(
            dirty = form != initial || hands != initialHands,
            // The error of a field is out of date once the field changes; the id depends on the name.
            errors = state.errors.filterNot {
                it.field == field || (field == PlanField.NAME && it.field == PlanField.ID)
            },
            saveFailed = false,
            discardAsked = false,
        )
    }

    /** What the list and the total show for [form]. */
    private fun render(state: PlanEditorUiState, form: PlanForm): PlanEditorUiState {
        val total = planTotal(form.entries, exercises, countdown)
        val ignored = form.ignoredPause
        val rows = form.entries.mapIndexed { index, entry ->
            val exercise = exercises[entry.exercise]
            val switch = entry.playerSwitch ?: exercise?.playerSwitch ?: false
            val time = exercise?.let { Duration((entry.duration ?: it.duration).seconds * if (switch) 2 else 1) }
            PlanEntryRow(
                number = index + 1,
                title = exercise?.name ?: entry.exercise,
                missing = exercise == null,
                duration = time?.let(::clockTime),
                switch = switch,
                pause = entry.pauseAfter?.let(::clockTime),
                pauseIgnored = index == ignored,
            )
        }
        return state.copy(
            form = form,
            entries = rows,
            total = clockTime(total.duration),
            totalComplete = total.complete,
        )
    }

    /** The ids of all plan files in the folder, also those the app cannot use: a save over them is refused. */
    private fun takenIds(): Set<String> {
        val library = (repository.state.value as? LibraryState.Loaded)?.library ?: return emptySet()
        return library.plans.mapTo(mutableSetOf()) { it.fileName.removeSuffix(".json").lowercase() }
    }

    private fun save() {
        val state = mutableState.value
        if (state.saving || state.status != EditorStatus.READY) return
        // A name that was double before stays allowed as long as it is not changed.
        val renamed = isNew || Names.key(state.form.name) != Names.key(initial.name)
        val library = (repository.state.value as? LibraryState.Loaded)?.library
        val names = library?.planNames(except = state.form.id.takeUnless { isNew }).orEmpty()
        val result = state.form.validate(if (isNew) takenIds() else emptySet(), if (renamed) names else emptySet())
        if (result is PlanFormResult.Invalid) {
            mutableState.update { it.copy(errors = result.errors, refused = it.refused + 1) }
            return
        }
        mutableState.update { it.copy(saving = true, errors = emptyList(), saveFailed = false) }
        viewModelScope.launch { write((result as PlanFormResult.Valid).plan) }
    }

    private suspend fun write(plan: Plan) {
        var id = plan.id
        val saved = if (isNew) {
            when (repository.create(plan, refresh = false)) {
                CreateResult.CREATED -> true
                CreateResult.EXISTS -> {
                    mutableState.update {
                        it.copy(
                            saving = false,
                            errors = listOf(PlanFormError(PlanField.ID, "id.taken")),
                            refused = it.refused + 1,
                        )
                    }
                    return
                }
                CreateResult.FAILED -> false
            }
        } else {
            val to = if (plan.name == initial.name.trim()) plan.id else Slug.unique(plan.name, takenIds() - plan.id)
            if (to == plan.id) {
                repository.save(plan, refresh = false) == SaveResult.SAVED
            } else {
                id = to
                repository.rename(plan.copy(id = to), from = plan.id, refresh = false) == SaveResult.SAVED
            }
        }
        if (saved) {
            // Only of exercises the plan still has; before closing, which ends this scope.
            val used = plan.entries.mapTo(mutableSetOf()) { it.exercise }
            if (id != plan.id) leftHandedStore.renamePlan(plan.id, id)
            leftHandedStore.replaceLeftHanded(id, hands.filterKeys { it in used })
            leaveAndRefresh()
        } else mutableState.update { it.copy(saving = false, saveFailed = true, refused = it.refused + 1) }
    }

    // The editor closes at once; the folder is read again only after it has slid out (see ExerciseEditorViewModel).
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
