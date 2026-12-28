// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.history.HistoryFiles
import de.rholab.stoerspiel.core.history.mergeHistory
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.data.importing.ForeignFile
import de.rholab.stoerspiel.data.importing.UNREADABLE
import de.rholab.stoerspiel.data.repo.ExportOutcome
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.export
import de.rholab.stoerspiel.data.repo.importableFiles
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.ui.screens.history.BackupAction
import de.rholab.stoerspiel.ui.screens.history.BackupError
import de.rholab.stoerspiel.ui.screens.history.BackupMessage
import de.rholab.stoerspiel.ui.screens.history.BackupStep
import de.rholab.stoerspiel.ui.screens.history.BackupUiState
import de.rholab.stoerspiel.ui.screens.history.BackupWork
import de.rholab.stoerspiel.ui.screens.history.LogAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Export and import of the training log (SPEC 5.2). It belongs to the activity, because it is opened from two places
 * and what it has started goes on when its sheet is wiped away.
 *
 * @param readForeign reads a file chosen with the system; it only returns what the [SafeImporter] says about it
 */
class HistoryBackupViewModel(
    private val history: HistoryRepository,
    private val storeFor: (Uri) -> DocumentTreeStore,
    private val readForeign: suspend (Uri) -> ForeignFile,
    private val now: () -> OffsetDateTime = OffsetDateTime::now,
) : ViewModel() {
    private sealed interface Step {
        data object Menu : Step

        /** @property entries `null` if the folder cannot be read */
        class Files(val entries: List<FileEntry>?) : Step

        /** @property counts new and known trainings from the moment the import began: the log changes under it */
        class Preview(
            val name: String?,
            val file: History,
            val warnings: List<Issue>,
            val counts: Pair<Int, Int>? = null,
        ) : Step

        class Refused(val name: String?, val issues: List<Issue>) : Step
    }

    /** @property day names the files; it is the one the user is asked about */
    private data class Sheet(
        val visit: Int,
        val open: Boolean,
        val day: LocalDate,
        val step: Step = Step.Menu,
        val work: BackupWork? = null,
        val error: BackupError? = null,
        val replace: Boolean = false,
    )

    /** @property uuids `null` if the log cannot be read */
    private class Known(val uuids: Set<String>?)

    private var folder: Uri? = null
    private var store: DocumentTreeStore? = null

    // Everything that changes it runs on the main thread, so a second tap already finds the work of the first.
    private val sheet = MutableStateFlow(Sheet(0, open = false, day = now().toLocalDate()))

    /** Listing or reading, which ends with the sheet. */
    private var reading: Job? = null

    /** `null` while the log is read. Followed only while the sheet is open; each visit tries again after a failure. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val known: StateFlow<Known?> = sheet.map { if (it.open) it.visit else null }
        .distinctUntilChanged()
        .flatMapLatest { visit -> if (visit == null) flowOf(null) else uuids() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun uuids(): Flow<Known?> = history.uuids.map<_, Known?> { Known(it) }.onStart { emit(null) }

    private val mutableMessage = MutableStateFlow<BackupMessage?>(null)

    /** What has just succeeded; [seen] takes it back. */
    val message: StateFlow<BackupMessage?> = mutableMessage.asStateFlow()

    /** `null` while the sheet is closed. */
    val state: StateFlow<BackupUiState?> = combine(sheet, known, ::uiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun open(tree: Uri) {
        if (tree == folder) return
        if (folder != null) close()
        folder = tree
        store = storeFor(tree)
    }

    fun show() = sheet.update {
        when {
            it.open -> it
            // An export or import that is still running.
            it.work != null -> it.copy(visit = it.visit + 1, open = true)
            else -> Sheet(it.visit + 1, open = true, day = now().toLocalDate())
        }
    }

    fun seen() {
        mutableMessage.value = null
    }

    /** The answer of the file dialog; the app may have been ended meanwhile, so the sheet need not be open. */
    fun picked(uri: Uri) {
        if (sheet.value.work != null) return
        show()
        read {
            val file = readForeign(uri)
            stepOf(file.name, file.result)
        }
    }

    fun onAction(action: BackupAction) {
        val current = sheet.value
        if (!current.open) return
        if (action == BackupAction.Close) return close()
        if (current.work != null) return
        when (action) {
            BackupAction.Export -> export(now().toLocalDate(), overwrite = false)
            BackupAction.Replace -> if (current.replace) export(current.day, overwrite = true)
            BackupAction.Keep -> sheet.update { it.copy(replace = false) }
            BackupAction.ChooseFile -> list()
            is BackupAction.OpenFile -> openFile(action.name)
            BackupAction.TakeOver -> takeOver()
            // The activity asks the system and calls [picked].
            BackupAction.PickFile -> Unit
            BackupAction.Close -> Unit
        }
    }

    private fun close() {
        reading?.cancel()
        sheet.update {
            val goesOn = it.work == BackupWork.EXPORTING || it.work == BackupWork.IMPORTING
            if (goesOn) it.copy(open = false) else Sheet(it.visit, open = false, day = it.day)
        }
    }

    private fun begin(work: BackupWork, change: Sheet.() -> Sheet = { this }) =
        sheet.update { it.copy(work = work, error = null, replace = false).change() }

    /** Shows how the work ended, even if the sheet was closed meanwhile: a failure must not be lost. */
    private fun end(change: Sheet.() -> Sheet) = sheet.update {
        val ended = it.copy(work = null).change()
        if (it.open) ended else ended.copy(visit = it.visit + 1, open = true)
    }

    private fun succeed(message: BackupMessage) {
        sheet.update { Sheet(it.visit, open = false, day = it.day) }
        mutableMessage.value = message
    }

    private fun export(day: LocalDate, overwrite: Boolean) {
        val target = store ?: return
        // Neither while the log is read nor if it cannot be.
        if (known.value?.uuids.isNullOrEmpty()) return
        begin(BackupWork.EXPORTING) { copy(day = day) }
        viewModelScope.launch {
            when (history.export(target, day, now(), overwrite)) {
                ExportOutcome.DONE -> succeed(BackupMessage.Exported)
                ExportOutcome.EXISTS -> end { copy(replace = true) }
                // The last training was deleted just now; the row says so itself.
                ExportOutcome.EMPTY -> end { this }
                ExportOutcome.TOO_LARGE -> end { copy(error = BackupError.TOO_LARGE) }
                ExportOutcome.REFUSED -> end { copy(error = BackupError.REFUSED) }
                ExportOutcome.LOG_FAILED -> end { copy(error = BackupError.LOG_UNREADABLE) }
                ExportOutcome.FAILED -> end { copy(error = BackupError.EXPORT_FAILED) }
                ExportOutcome.FAILED_PARTLY -> end { copy(error = BackupError.EXPORT_FAILED_PARTLY) }
            }
        }
    }

    private fun list() {
        begin(BackupWork.LISTING) { copy(step = Step.Files(emptyList())) }
        reading = viewModelScope.launch {
            val entries = try {
                store?.let { importableFiles(it) }
            } catch (_: IOException) {
                null
            }
            end { copy(step = Step.Files(entries)) }
        }
    }

    private fun openFile(name: String) {
        val source = store ?: return
        val entry = (sheet.value.step as? Step.Files)?.entries?.firstOrNull { it.name == name } ?: return
        read {
            val result = try {
                source.read(entry) { SafeImporter.read(it, DocumentKind.HISTORY) }
            } catch (_: IOException) {
                null
            }
            stepOf(name, result)
        }
    }

    private fun read(block: suspend () -> Step) {
        begin(BackupWork.READING)
        reading = viewModelScope.launch {
            val step = block()
            end { copy(step = step) }
        }
    }

    private fun stepOf(name: String?, result: ImportResult?): Step = when (result) {
        null -> Step.Refused(name, listOf(Issue(UNREADABLE)))
        // Up to a thousand warnings can come before the error that matters.
        is ImportResult.Rejected -> Step.Refused(name, result.issues.filter { it.severity == Severity.ERROR })
        is ImportResult.Accepted -> Step.Preview(name, result.document as History, result.warnings)
    }

    private fun takeOver() {
        val preview = sheet.value.step as? Step.Preview ?: return
        val counts = countsOf(preview, known.value)?.takeIf { it.first > 0 } ?: return
        begin(BackupWork.IMPORTING) { copy(step = Step.Preview(preview.name, preview.file, preview.warnings, counts)) }
        viewModelScope.launch {
            val added = withContext(Dispatchers.Default) { history.import(preview.file.entries) }
            if (added == null) {
                end { copy(step = preview, error = BackupError.IMPORT_FAILED) }
            } else {
                succeed(BackupMessage.Imported(added))
            }
        }
    }

    private fun countsOf(preview: Step.Preview, known: Known?): Pair<Int, Int>? = preview.counts
        ?: known?.uuids?.let { uuids -> mergeHistory(preview.file, uuids).let { it.new.size to it.known } }

    private fun uiState(sheet: Sheet, known: Known?): BackupUiState? {
        if (!sheet.open) return null
        return BackupUiState(
            sheet.visit,
            HistoryFiles.json(sheet.day).removeSuffix(".json"),
            when (val step = sheet.step) {
                Step.Menu -> BackupStep.Menu
                is Step.Files -> BackupStep.Files(step.entries?.map { it.name })
                is Step.Preview -> {
                    val counts = countsOf(step, known)
                    BackupStep.Preview(step.name, counts?.first, counts?.second, step.warnings)
                }
                is Step.Refused -> BackupStep.Refused(step.name, step.issues)
            },
            when {
                known == null -> LogAccess.LOADING
                known.uuids == null -> LogAccess.FAILED
                known.uuids.isEmpty() -> LogAccess.EMPTY
                else -> LogAccess.READY
            },
            sheet.work,
            sheet.error,
            sheet.replace,
        )
    }
}
