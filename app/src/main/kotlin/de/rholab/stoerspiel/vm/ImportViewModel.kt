// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.importing.ImportMerge
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.ItemState
import de.rholab.stoerspiel.core.importing.Merge
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.data.importing.ImportSession
import de.rholab.stoerspiel.data.importing.UNREADABLE
import de.rholab.stoerspiel.data.importing.ImportSource
import de.rholab.stoerspiel.data.importing.Incoming
import de.rholab.stoerspiel.data.repo.ImportOutcome
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.repo.localFiles
import de.rholab.stoerspiel.ui.screens.share.ImportAction
import de.rholab.stoerspiel.ui.screens.share.ImportError
import de.rholab.stoerspiel.ui.screens.share.ImportOrigin
import de.rholab.stoerspiel.ui.screens.share.ImportStatus
import de.rholab.stoerspiel.ui.screens.share.ImportUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** The preview of what waits in [session], against the data folder. */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModel(
    private val session: ImportSession,
    private val examples: suspend () -> List<Document>,
    private val repositoryFor: (Uri) -> LibraryRepository,
) : ViewModel() {
    /** What the user has done with [incoming]; another import starts with none of it. */
    private data class Answers(
        val incoming: Incoming? = null,
        val choices: Map<ItemKey, Resolution> = emptyMap(),
        val busy: Boolean = false,
        val error: ImportError? = null,
    )

    private val folder = MutableStateFlow<LibraryRepository?>(null)
    private val answers = MutableStateFlow(Answers())
    private val mutableImported = MutableStateFlow(false)

    /** An import has just succeeded; [seen] takes it back. */
    val imported: StateFlow<Boolean> = mutableImported.asStateFlow()

    private var merge: Merge? = null

    private val library = folder.flatMapLatest { it?.state ?: emptyFlow() }
        .onStart<LibraryState> { emit(LibraryState.Loading) }

    val state: StateFlow<ImportUiState?> = combine(session.state, library, answers, ::uiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // The preview compares against the folder as it is now, not as it was when the app came to the front.
        viewModelScope.launch {
            combine(session.state, folder, ::Pair).collect { (incoming, repository) ->
                if (incoming is Incoming.Documents) repository?.refresh()
            }
        }
    }

    fun open(tree: Uri) {
        folder.value = repositoryFor(tree)
    }

    /** "Add the examples again" of the settings (SPEC 6.9). */
    fun addExamples() {
        viewModelScope.launch {
            session.offer(
                try {
                    val documents = examples()
                    Incoming.Documents(
                        ImportSource.Examples,
                        documents.filterIsInstance<Exercise>(),
                        documents.filterIsInstance<Plan>(),
                    )
                } catch (_: IOException) {
                    Incoming.Refused(ImportSource.Examples, listOf(Issue(UNREADABLE)))
                },
            )
        }
    }

    fun seen() {
        mutableImported.value = false
    }

    fun onAction(action: ImportAction) {
        val incoming = session.state.value ?: return
        if (answers.value.busy) return
        when (action) {
            is ImportAction.Choose -> answers.update {
                val choices = if (it.incoming === incoming) it.choices else emptyMap()
                Answers(incoming, choices + (action.key to action.resolution))
            }
            ImportAction.Close -> close()
            ImportAction.Confirm -> confirm(incoming)
        }
    }

    private fun close() {
        answers.value = Answers()
        session.clear()
    }

    private fun confirm(incoming: Incoming) {
        val documents = incoming as? Incoming.Documents ?: return
        val repository = folder.value ?: return
        val expected = merge ?: return
        val choices = answers.value.choices.takeIf { answers.value.incoming === incoming }.orEmpty()
        answers.value = Answers(incoming, choices, busy = true)
        viewModelScope.launch {
            val outcome = repository.import(
                documents.exercises,
                documents.plans,
                choices,
                documents.source != ImportSource.Examples,
                expected,
            )
            val error = when (outcome) {
                ImportOutcome.DONE -> null
                ImportOutcome.CHANGED -> ImportError.CHANGED
                ImportOutcome.FAILED -> ImportError.FAILED
                ImportOutcome.FAILED_PARTLY -> ImportError.FAILED_PARTLY
            }
            if (error == null) {
                mutableImported.value = true
                close()
            } else {
                answers.value = Answers(incoming, choices, error = error)
            }
        }
    }

    private fun uiState(incoming: Incoming?, library: LibraryState, answers: Answers): ImportUiState? {
        merge = null
        if (incoming == null) return null
        val source = incoming.source
        val base = ImportUiState(
            status = ImportStatus.LOADING,
            origin = when (source) {
                is ImportSource.Qr -> ImportOrigin.QR
                is ImportSource.File -> ImportOrigin.FILE
                ImportSource.Examples -> ImportOrigin.EXAMPLES
            },
            parts = (source as? ImportSource.Qr)?.parts ?: 1,
            fileName = (source as? ImportSource.File)?.name,
        )
        if (incoming is Incoming.Refused) return base.copy(status = ImportStatus.REFUSED, issues = incoming.issues)
        incoming as Incoming.Documents
        val loaded = (library as? LibraryState.Loaded)?.library
        if (loaded == null) {
            val error = ImportError.FAILED.takeIf { library == LibraryState.Failed }
            return base.copy(error = error)
        }
        val mine = answers.takeIf { it.incoming === incoming } ?: Answers()
        val merged = ImportMerge.of(
            incoming.exercises,
            incoming.plans,
            loaded.localFiles(),
            mine.choices,
            source != ImportSource.Examples,
        )
        merge = merged
        val nothing = merged.exercises.isEmpty() && merged.plans.isEmpty() &&
            merged.items.none { it.state == ItemState.CONFLICT }
        return base.copy(
            status = if (nothing) ImportStatus.NOTHING_NEW else ImportStatus.READY,
            title = (incoming.plans.singleOrNull()?.name ?: incoming.exercises.singleOrNull()?.name)
                ?.takeIf { source != ImportSource.Examples },
            exercises = incoming.exercises.size,
            added = merged.items.count { it.state == ItemState.NEW },
            conflicts = merged.items.filter { it.state == ItemState.CONFLICT },
            warnings = incoming.warnings,
            busy = mine.busy,
            error = mine.error,
        )
    }
}
