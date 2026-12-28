// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.schedule.isStartable
import de.rholab.stoerspiel.core.schedule.weekdayOf
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.repo.SaveResult
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.schedule.DayProblem
import de.rholab.stoerspiel.ui.screens.schedule.DayRow
import de.rholab.stoerspiel.ui.screens.schedule.PlanChoice
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleAction
import de.rholab.stoerspiel.ui.screens.schedule.ScheduleUiState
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
import java.text.Collator
import java.time.LocalDate
import java.util.Locale

// A little more than the movement of the closing page (see PlanEditorViewModel).
private const val REFRESH_AFTER_MILLIS = 300L

/** The editor for the week schedule (SPEC 6.8). One instance belongs to one visit. */
class ScheduleViewModel(
    private val repository: LibraryRepository,
    private val today: () -> Weekday = { weekdayOf(LocalDate.now()) },
) : ViewModel() {
    private val mutableState = MutableStateFlow(ScheduleUiState(EditorStatus.LOADING))
    val state: StateFlow<ScheduleUiState> = mutableState.asStateFlow()

    private val channel = Channel<EditorEvent>(Channel.UNLIMITED)
    val events: Flow<EditorEvent> = channel.receiveAsFlow()

    private var plans: Map<String, Plan> = emptyMap()
    private var exercises: Map<String, Exercise> = emptyMap()
    private var initial: Map<Weekday, String> = emptyMap()
    private var days: Map<Weekday, String> = emptyMap()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val library = (repository.state.first { it !is LibraryState.Loading } as? LibraryState.Loaded)?.library
        if (library == null) {
            mutableState.update { it.copy(status = EditorStatus.MISSING) }
            return
        }
        exercises = library.exercises.filterIsInstance<LibraryFile.Valid<Exercise>>()
            .associate { it.document.id to it.document }
        val collator = Collator.getInstance(Locale.getDefault())
        val usable = library.plans.filterIsInstance<LibraryFile.Valid<Plan>>().map { it.document }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
        plans = usable.associateBy { it.id }
        val file = library.schedule
        initial = (file as? LibraryFile.Valid<Schedule>)?.document?.days.orEmpty()
        days = initial
        val dropped = (file as? LibraryFile.Valid<Schedule>)?.warnings.orEmpty()
            .filter { it.code == "schema.unknown_field" }.mapNotNull { it.args["field"] }
        mutableState.update {
            render(it).copy(
                status = EditorStatus.READY,
                choices = usable.map { plan -> PlanChoice(plan.id, plan.name, plan.isStartable(exercises)) },
                invalidFile = file != null && file !is LibraryFile.Valid,
                droppedFields = dropped,
            )
        }
    }

    fun onAction(action: ScheduleAction) {
        when (action) {
            is ScheduleAction.OpenDay -> mutableState.update { it.copy(picking = action.day) }
            is ScheduleAction.ChoosePlan -> choose(action.id)
            ScheduleAction.ClosePicker -> mutableState.update { it.copy(picking = null) }
            ScheduleAction.Save -> save(replace = false)
            ScheduleAction.ConfirmReplace -> if (mutableState.value.replaceAsked) save(replace = true)
            ScheduleAction.Back -> back()
            ScheduleAction.ConfirmDiscard -> {
                mutableState.update { it.copy(discardAsked = false) }
                channel.trySend(EditorEvent.Close)
            }
            ScheduleAction.DismissDialog ->
                mutableState.update { it.copy(discardAsked = false, replaceAsked = false) }
        }
    }

    private fun choose(id: String?) {
        val day = mutableState.value.picking ?: return
        days = if (id == null) days - day else days + (day to id)
        mutableState.update { render(it).copy(picking = null, saveFailed = false) }
    }

    private fun back() {
        val state = mutableState.value
        when {
            state.picking != null -> mutableState.update { it.copy(picking = null) }
            state.dirty -> mutableState.update { it.copy(discardAsked = true) }
            else -> channel.trySend(EditorEvent.Close)
        }
    }

    private fun save(replace: Boolean) {
        val state = mutableState.value
        if (state.saving || state.status != EditorStatus.READY) return
        if (state.invalidFile && !replace) {
            mutableState.update { it.copy(replaceAsked = true) }
            return
        }
        mutableState.update { it.copy(saving = true, saveFailed = false, replaceAsked = false) }
        val schedule = Schedule(Weekday.entries.mapNotNull { day -> days[day]?.let { day to it } }.toMap())
        viewModelScope.launch {
            when (repository.saveSchedule(schedule, replaceInvalid = replace, refresh = false)) {
                SaveResult.SAVED -> {
                    channel.trySend(EditorEvent.Close)
                    withContext(NonCancellable) {
                        delay(REFRESH_AFTER_MILLIS)
                        repository.refresh()
                    }
                }
                // The file became unreadable since it was loaded.
                SaveResult.REFUSED ->
                    mutableState.update { it.copy(saving = false, invalidFile = true, replaceAsked = true) }
                SaveResult.FAILED -> mutableState.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    private fun render(state: ScheduleUiState): ScheduleUiState {
        val now = today()
        val rows = Weekday.entries.map { day ->
            val id = days[day]
            val plan = id?.let(plans::get)
            val problem = when {
                id == null -> null
                plan == null -> DayProblem.MISSING
                !plan.isStartable(exercises) -> DayProblem.NOT_STARTABLE
                else -> null
            }
            DayRow(day, id, plan?.name ?: id, problem, today = day == now)
        }
        return state.copy(days = rows, dirty = days != initial)
    }
}
