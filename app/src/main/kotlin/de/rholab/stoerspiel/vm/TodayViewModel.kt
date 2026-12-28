// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.library.planTotal
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.schedule.Today
import de.rholab.stoerspiel.core.schedule.TodayHint
import de.rholab.stoerspiel.core.schedule.resolveToday
import de.rholab.stoerspiel.data.repo.Library
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.ui.screens.today.DuePlan
import de.rholab.stoerspiel.ui.screens.today.TodayNotice
import de.rholab.stoerspiel.ui.screens.today.TodayPlanRow
import de.rholab.stoerspiel.ui.screens.today.TodayStatus
import de.rholab.stoerspiel.ui.screens.today.TodayUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.text.Collator
import java.time.Clock
import java.time.LocalDate

/** The weekday and the date in the language of the texts, such as "Donnerstag, 17. Dezember". */
private fun longDate(date: LocalDate): String = localFormatter("EEEEdMMMM", uiLocale()).format(date)

/**
 * The start page (SPEC 6.0). The day is read with every [refresh], which belongs to every `ON_START`; the content of
 * the folder is followed by itself.
 */
class TodayViewModel(
    private val repositoryFor: (Uri) -> LibraryRepository,
    countdown: Flow<Duration?> = flowOf(DEFAULT_COUNTDOWN),
    private val clock: () -> Clock = { Clock.systemDefaultZone() },
    private val formatDate: (LocalDate) -> String = ::longDate,
) : ViewModel() {
    private val repository = MutableStateFlow<LibraryRepository?>(null)
    private val date = MutableStateFlow(LocalDate.now(clock()))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TodayUiState> = combine(
        repository.flatMapLatest { it?.start ?: flowOf(LibraryState.Loading) },
        date,
        countdown,
        ::uiState,
    ).stateIn(viewModelScope, SharingStarted.Eagerly, TodayUiState(TodayStatus.LOADING))

    fun open(tree: Uri) {
        repository.value = repositoryFor(tree)
    }

    fun refresh() {
        date.value = LocalDate.now(clock())
    }

    private fun uiState(library: LibraryState, date: LocalDate, countdown: Duration?): TodayUiState {
        val shownDate = formatDate(date)
        return when (library) {
            LibraryState.Loading -> TodayUiState(TodayStatus.LOADING, shownDate)
            LibraryState.Failed -> TodayUiState(TodayStatus.FAILED, shownDate)
            is LibraryState.Loaded -> ready(library.library, date, shownDate, countdown)
        }
    }

    private fun ready(library: Library, date: LocalDate, shownDate: String, countdown: Duration?): TodayUiState {
        val exercises = library.exercises.filterIsInstance<LibraryFile.Valid<Exercise>>()
            .associate { it.document.id to it.document }
        val collator = Collator.getInstance(uiLocale())
        val plans = library.plans.filterIsInstance<LibraryFile.Valid<Plan>>().map { it.document }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
        val file = library.schedule
        val today = resolveToday(
            date,
            schedule = (file as? LibraryFile.Valid<Schedule>)?.document,
            scheduleInvalid = file != null && file !is LibraryFile.Valid,
            plans = plans,
            exercises = exercises,
        )
        fun total(plan: Plan) = clockTime(planTotal(plan.entries, exercises, countdown).duration)
        fun rows(list: List<Plan>) = list.map { TodayPlanRow(it.id, it.name, it.entries.size, total(it)) }
        return when (today) {
            // An invalid schedule is announced even when there is nothing to choose (SPEC 4.10).
            Today.NoPlans -> TodayUiState(
                TodayStatus.NO_PLANS,
                shownDate,
                notice = TodayNotice.ScheduleInvalid.takeIf { file != null && file !is LibraryFile.Valid },
            )
            is Today.Due -> TodayUiState(
                TodayStatus.READY,
                shownDate,
                due = DuePlan(
                    today.plan.id,
                    today.plan.name,
                    // A plan that is due can be started, so all its exercises exist.
                    today.plan.entries.mapNotNull { exercises[it.exercise]?.name },
                    total(today.plan),
                ),
                plans = rows(today.others),
            )
            is Today.Choose -> TodayUiState(
                TodayStatus.READY,
                shownDate,
                plans = rows(today.plans),
                notice = when (val hint = today.hint) {
                    null -> null
                    is TodayHint.PlanMissing -> TodayNotice.PlanMissing(hint.id)
                    is TodayHint.PlanNotStartable -> TodayNotice.PlanNotStartable(hint.name)
                    TodayHint.ScheduleInvalid -> TodayNotice.ScheduleInvalid
                },
            )
        }
    }
}
