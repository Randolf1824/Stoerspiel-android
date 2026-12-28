// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import de.rholab.stoerspiel.core.model.Weekday

enum class LogStatus {
    LOADING,

    /** The database cannot be read, which says nothing about whether there are trainings. */
    FAILED,
    READY,
}

/** The tab with all saved trainings (SPEC 6.7), newest first. */
data class LogUiState(
    val status: LogStatus = LogStatus.LOADING,
    val summary: MonthLine? = null,
    val months: List<LogMonth> = emptyList(),
)

/** The line above the log, for the newest month. The time is [hours] and [minutes]. */
data class MonthLine(val month: String, val trainings: Int, val hours: Long, val minutes: Int)

/** @property key names the month in the list, whatever the language */
data class LogMonth(val key: String, val title: String, val rows: List<LogRow>)

/**
 * One training in the list.
 *
 * @property date the whole date and the time, for screen readers
 * @property partner `null` if there is none
 */
data class LogRow(
    val uuid: String,
    val day: Int,
    val weekday: Weekday,
    val date: String,
    val planName: String,
    val partner: String?,
    val activeTime: String,
    val aborted: Boolean = false,
)

sealed interface LogAction {
    data class Open(val uuid: String) : LogAction

    /** Read the log again after a failure. */
    data object Retry : LogAction

    /** Export or import (SPEC 5.2). */
    data object BackUp : LogAction

    /** Switches to the tab "Today". */
    data object ShowToday : LogAction
}
