// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferAction
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Offers the example exercises once, after the first choice of a data folder and only if that folder holds no
 * exercises and plans (SPEC 6.9).
 */
class StarterViewModel(
    private val settings: SettingsRepository,
    private val repositoryFor: (Uri) -> LibraryRepository,
    private val examples: suspend () -> List<Document>,
) : ViewModel() {
    private val mutableState = MutableStateFlow<StarterOfferUiState?>(null)

    /** `null` while there is nothing to ask. */
    val state: StateFlow<StarterOfferUiState?> = mutableState.asStateFlow()

    private var folder: Uri? = null
    private var repository: LibraryRepository? = null
    private val mutex = Mutex()

    fun open(tree: Uri) {
        if (tree != folder) {
            folder = tree
            repository = repositoryFor(tree)
            mutableState.value = null
        }
        val current = repository ?: return
        viewModelScope.launch { mutex.withLock { ask(current) } }
    }

    fun onAction(action: StarterOfferAction) {
        val offer = mutableState.value ?: return
        val current = repository ?: return
        if (offer.busy) return
        when (action) {
            StarterOfferAction.Skip -> {
                mutableState.value = null
                viewModelScope.launch { mutex.withLock { settle() } }
            }
            StarterOfferAction.Insert -> {
                mutableState.value = StarterOfferUiState(busy = true)
                viewModelScope.launch { mutex.withLock { insert(current) } }
            }
        }
    }

    private suspend fun ask(repository: LibraryRepository) {
        if (mutableState.value != null || settings.starterOffered.first()) return
        repository.refresh()
        // A folder that cannot be read is asked about the next time.
        val library = (repository.state.value as? LibraryState.Loaded)?.library ?: return
        if (library.exercises.isEmpty() && library.plans.isEmpty()) {
            mutableState.value = StarterOfferUiState()
        } else {
            settle()
        }
    }

    private suspend fun insert(repository: LibraryRepository) {
        val complete = try {
            repository.add(examples())
        } catch (_: IOException) {
            false
        }
        if (complete) {
            settle()
            mutableState.value = null
        } else {
            mutableState.value = StarterOfferUiState(failed = true)
        }
    }

    private suspend fun settle() {
        try {
            settings.setStarterOffered()
        } catch (_: IOException) {
            // Then the question comes up again.
        }
    }
}
