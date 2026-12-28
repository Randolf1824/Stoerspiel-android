// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import de.rholab.stoerspiel.core.validation.Issue

/** Whether the log can be exported and compared with a file. */
enum class LogAccess {
    LOADING,

    /** It cannot be read. */
    FAILED,
    EMPTY,
    READY,
}

/** What takes a moment. Only [EXPORTING] and [IMPORTING] go on when the sheet is closed. */
enum class BackupWork { LISTING, READING, EXPORTING, IMPORTING }

enum class BackupError {
    TOO_LARGE,

    /** The app could not read the export again. */
    REFUSED,
    LOG_UNREADABLE,

    /** Nothing has changed. */
    EXPORT_FAILED,
    EXPORT_FAILED_PARTLY,

    /** Nothing was taken over. */
    IMPORT_FAILED,
}

sealed interface BackupStep {
    /** Export or import. */
    data object Menu : BackupStep

    /** @property names newest first; `null` if the folder cannot be read */
    data class Files(val names: List<String>? = emptyList()) : BackupStep

    /**
     * What an import would do.
     *
     * @property new number of the trainings to add; `null` as long as the log is not known, as is [known]
     */
    data class Preview(
        val fileName: String?,
        val new: Int?,
        val known: Int?,
        val warnings: List<Issue> = emptyList(),
    ) : BackupStep

    /** @property issues errors only */
    data class Refused(val fileName: String?, val issues: List<Issue>) : BackupStep
}

/**
 * The sheet "Back up the log" (SPEC 5.2, 6.7).
 *
 * @property visit another number each time it is opened, so that a sheet that is still leaving is not taken for it
 * @property exportName the two files of an export without their endings
 * @property replace the question whether files of this name may be replaced is open
 */
data class BackupUiState(
    val visit: Int,
    val exportName: String,
    val step: BackupStep = BackupStep.Menu,
    val log: LogAccess = LogAccess.READY,
    val work: BackupWork? = null,
    val error: BackupError? = null,
    val replace: Boolean = false,
)

sealed interface BackupAction {
    data object Export : BackupAction

    /** The answers to the question of [BackupUiState.replace]. */
    data object Replace : BackupAction

    data object Keep : BackupAction

    /** Leads to the files, also back from a preview. */
    data object ChooseFile : BackupAction

    /** One of [BackupStep.Files.names]. */
    data class OpenFile(val name: String) : BackupAction

    /** The user wants to look for a file with the system. */
    data object PickFile : BackupAction

    data object TakeOver : BackupAction

    data object Close : BackupAction
}

/** A result to say after the sheet is gone. */
sealed interface BackupMessage {
    data object Exported : BackupMessage

    data class Imported(val count: Int) : BackupMessage
}
