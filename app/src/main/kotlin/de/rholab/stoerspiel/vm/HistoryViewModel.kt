// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.history.monthSummary
import de.rholab.stoerspiel.core.history.months
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.schedule.weekdayOf
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.ui.screens.history.LogMonth
import de.rholab.stoerspiel.ui.screens.history.LogRow
import de.rholab.stoerspiel.ui.screens.history.LogStatus
import de.rholab.stoerspiel.ui.screens.history.LogUiState
import de.rholab.stoerspiel.ui.screens.history.MonthLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import java.util.Locale

/**
 * The tab with the saved trainings (SPEC 6.7). The day and the language are read with every [refresh], which belongs
 * to every `ON_START`; the log is followed by itself.
 *
 * @property drafts what is typed in the page of a training, which has no saved state of its own
 */
class HistoryViewModel(
    history: HistoryRepository,
    val drafts: SavedStateHandle,
    private val clock: () -> Clock = { Clock.systemDefaultZone() },
) : ViewModel() {
    private val attempts = MutableStateFlow(0)
    private val today = MutableStateFlow(LocalDate.now(clock()))
    private val mutableLocale = MutableStateFlow(uiLocale())
    val locale: StateFlow<Locale> = mutableLocale.asStateFlow()

    /** The whole log, also for the page of one training, which is then there at once; `null` while it is read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val log: StateFlow<HistoryState?> = attempts
        // A failure ends the flow of the repository; each attempt collects a new one.
        .flatMapLatest { history.state.map<HistoryState, HistoryState?> { it }.onStart { emit(null) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<LogUiState> = combine(log, today, locale, ::uiState)
        // Sorting and writing thousands of dates takes a while.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, LogUiState())

    fun refresh() {
        today.value = LocalDate.now(clock())
        mutableLocale.value = uiLocale()
        if (log.value == HistoryState.Failed) retry()
    }

    fun retry() = attempts.update { it + 1 }
}

private fun uiState(log: HistoryState?, today: LocalDate, locale: Locale): LogUiState = when (log) {
    null -> LogUiState(LogStatus.LOADING)
    HistoryState.Failed -> LogUiState(LogStatus.FAILED)
    is HistoryState.Loaded -> loaded(log.entries, today, locale)
}

private fun loaded(entries: List<HistoryEntry>, today: LocalDate, locale: Locale): LogUiState {
    val month = localFormatter("LLLL", locale)
    val monthAndYear = localFormatter("yMMMM", locale)
    val date = localFormatter(DATE_WITH_YEAR, locale)
    return LogUiState(
        LogStatus.READY,
        monthSummary(entries, today)?.let {
            val name = (if (it.otherYear) monthAndYear else month).format(it.month)
            MonthLine(name, it.trainings, it.hours, it.minutes)
        },
        months(entries).map { group ->
            LogMonth(
                group.month.toString(),
                monthAndYear.format(group.month),
                group.entries.map { entry ->
                    val start = entry.startedAt.value
                    LogRow(
                        entry.uuid,
                        start.dayOfMonth,
                        weekdayOf(start.toLocalDate()),
                        date.format(start),
                        entry.planName,
                        entry.partner.orNone(),
                        clockTime(entry.totalDuration),
                        entry.aborted,
                    )
                },
            )
        },
    )
}

/** An imported text can consist of spaces; that is as good as none. */
internal fun String?.orNone(): String? = this?.trim()?.ifEmpty { null }
