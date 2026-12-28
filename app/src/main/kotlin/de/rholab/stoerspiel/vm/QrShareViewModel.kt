// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.share.QrCodec
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.share.bundleOf
import de.rholab.stoerspiel.data.importing.SharedFile
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.qr.qrMatrix
import de.rholab.stoerspiel.ui.screens.share.QrShareAction
import de.rholab.stoerspiel.ui.screens.share.QrShareStatus
import de.rholab.stoerspiel.ui.screens.share.QrShareUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The plan `id`, or with [exercise] the exercise `id`, as QR codes (SPEC 6.6). */
class QrShareViewModel(
    repository: LibraryRepository,
    private val id: String,
    encoding: CoroutineDispatcher = Dispatchers.Default,
    private val exercise: Boolean = false,
) : ViewModel() {
    private data class Pages(val index: Int = 0, val auto: Boolean = true)

    private val pages = MutableStateFlow(Pages())

    // Only a changed plan gives new codes, and then with a new set, so that old and new parts are not mixed.
    private val library = repository.state

    private val codes = library
        .map(::content)
        .distinctUntilChanged()
        .map(::encode)
        .flowOn(encoding)

    val state: StateFlow<QrShareUiState> = combine(codes, pages) { codes, pages ->
        codes.copy(index = pages.index.mod(codes.codes.size.coerceAtLeast(1)), auto = pages.auto)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QrShareUiState(QrShareStatus.LOADING))

    fun onAction(action: QrShareAction) {
        when (action) {
            QrShareAction.Previous -> pages.update { it.copy(index = state.value.index - 1) }
            QrShareAction.Next -> pages.update { it.copy(index = state.value.index + 1) }
            is QrShareAction.Auto -> pages.update { it.copy(auto = action.on) }
            // Leaving and the share menu are up to the activity.
            QrShareAction.Close, QrShareAction.ShareFile -> Unit
        }
    }

    /** As a file (SPEC 6.6); `null` if it is not there or too large to be read again. */
    fun file(): SharedFile? {
        val document = (content(library.value) as? Content.Ready)?.document ?: return null
        return file(document)
    }

    private fun file(document: Document): SharedFile? {
        val content = JsonEmitter.write(document, JsonStyle.FILE).encodeToByteArray()
        val kind = if (document is Exercise) DocumentKind.EXERCISE else DocumentKind.BUNDLE
        if (content.size > SafeImporter.maxBytes(kind)) return null
        // The id is validated, so it is a safe file name.
        return SharedFile("$id.json", content)
    }

    private sealed interface Content {
        data object Loading : Content

        data object Missing : Content

        /** A bundle or an exercise. */
        data class Ready(val document: Document) : Content
    }

    private fun content(state: LibraryState): Content {
        if (state == LibraryState.Loading) return Content.Loading
        val library = (state as? LibraryState.Loaded)?.library ?: return Content.Missing
        val exercises = library.exercises.filterIsInstance<LibraryFile.Valid<Exercise>>()
            .associate { it.document.id to it.document }
        if (exercise) return exercises[id]?.let(Content::Ready) ?: Content.Missing
        val plan = library.plans.filterIsInstance<LibraryFile.Valid<Plan>>()
            .firstOrNull { it.document.id == id }?.document ?: return Content.Missing
        return bundleOf(plan, exercises)?.let(Content::Ready) ?: Content.Missing
    }

    private fun encode(content: Content): QrShareUiState = when (content) {
        Content.Loading -> QrShareUiState(QrShareStatus.LOADING, single = exercise)
        Content.Missing -> QrShareUiState(QrShareStatus.MISSING, single = exercise)
        is Content.Ready -> {
            val document = content.document
            val bundle = document as? Bundle
            val name = bundle?.plan?.name ?: (document as Exercise).name
            val count = bundle?.exercises?.size ?: 1
            val frames = QrCodec.encode(document, QrCodec.randomSet())
            val file = file(document) != null
            if (frames == null) {
                QrShareUiState(QrShareStatus.TOO_LARGE, name, file = file, single = exercise)
            } else {
                val codes = frames.map(::qrMatrix)
                QrShareUiState(QrShareStatus.READY, name, count, codes, file = file, single = exercise)
            }
        }
    }
}
