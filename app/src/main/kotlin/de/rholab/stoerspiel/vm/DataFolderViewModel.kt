// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FolderAccess
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingReason
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

sealed interface DataFolderState {
    /** The folder has not been checked yet; nothing is shown, so that the setup does not flash up. */
    data object Loading : DataFolderState

    data class Setup(val screen: OnboardingUiState) : DataFolderState

    data class Ready(val folder: Uri) : DataFolderState
}

/** Whether there is a data folder the app can work with (SPEC 5.1). */
class DataFolderViewModel(
    private val settings: SettingsRepository,
    private val access: FolderAccess,
    private val openStore: (Uri) -> DocumentTreeStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow<DataFolderState>(DataFolderState.Loading)
    val state: StateFlow<DataFolderState> = mutableState.asStateFlow()

    // The picker returns at about the same time as the app becomes visible again, so both must not interleave.
    private val mutex = Mutex()

    /** To be called whenever the app becomes visible. */
    fun refresh() = oneAtATime { check() }

    /** @param tree the result of the folder picker, `null` if the user cancelled it */
    fun folderChosen(tree: Uri?) {
        if (tree != null) oneAtATime { adopt(tree) }
    }

    private fun oneAtATime(block: suspend () -> Unit) {
        viewModelScope.launch { mutex.withLock { block() } }
    }

    private suspend fun check() {
        val folder = storedFolder()
        mutableState.value = when {
            folder == null -> setup(OnboardingReason.FIRST_START)
            isUsable(folder) -> DataFolderState.Ready(folder)
            else -> setup(OnboardingReason.FOLDER_UNAVAILABLE)
        }
    }

    private suspend fun adopt(tree: Uri) {
        val previous = storedFolder()
        if (keep(tree) && prepare(tree) && remember(tree)) {
            if (previous != null && previous != tree) release(previous)
            mutableState.value = DataFolderState.Ready(tree)
            return
        }
        if (tree != previous) release(tree)
        mutableState.value = when {
            previous == null -> setup(OnboardingReason.FIRST_START, choiceFailed = true)
            isUsable(previous) -> DataFolderState.Ready(previous)
            else -> setup(OnboardingReason.FOLDER_UNAVAILABLE, choiceFailed = true)
        }
    }

    // Without a new choice the message about a rejected one stays, as long as the reason is the same.
    private fun setup(
        reason: OnboardingReason,
        choiceFailed: Boolean = (state.value as? DataFolderState.Setup)?.screen
            .let { it?.reason == reason && it.choiceFailed },
    ) = DataFolderState.Setup(OnboardingUiState(reason, choiceFailed))

    private suspend fun storedFolder(): Uri? = settings.dataFolder.first()?.let(Uri::parse)

    private suspend fun isUsable(tree: Uri): Boolean = access.isAccessible(tree) && prepare(tree)

    private suspend fun prepare(tree: Uri): Boolean = try {
        openStore(tree).ensureFolders()
        true
    } catch (_: IOException) {
        false
    }

    private suspend fun keep(tree: Uri): Boolean = try {
        access.keep(tree)
        true
    } catch (_: SecurityException) {
        false
    }

    private suspend fun remember(tree: Uri): Boolean = try {
        settings.setDataFolder(tree.toString())
        true
    } catch (_: IOException) {
        false
    }

    private suspend fun release(tree: Uri) {
        try {
            access.release(tree)
        } catch (_: SecurityException) {
            // The permission is gone already.
        }
    }
}
