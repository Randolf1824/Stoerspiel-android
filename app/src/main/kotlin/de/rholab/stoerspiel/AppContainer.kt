// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import de.rholab.stoerspiel.data.undo.UndoSession
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.importing.ImportSession
import de.rholab.stoerspiel.data.importing.readHistory
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.starter.StarterSet
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.SafDocumentTreeStore
import de.rholab.stoerspiel.data.storage.SafFolderAccess
import de.rholab.stoerspiel.run.SessionSnapshotStore
import de.rholab.stoerspiel.run.TonePreview
import de.rholab.stoerspiel.run.TrainingService
import de.rholab.stoerspiel.run.TrainingSession
import de.rholab.stoerspiel.vm.DataFolderViewModel
import de.rholab.stoerspiel.vm.ExerciseEditorViewModel
import de.rholab.stoerspiel.vm.HistoryBackupViewModel
import de.rholab.stoerspiel.vm.HistoryViewModel
import de.rholab.stoerspiel.vm.ImportViewModel
import de.rholab.stoerspiel.vm.LibraryViewModel
import de.rholab.stoerspiel.vm.LogEntryViewModel
import de.rholab.stoerspiel.vm.PlanEditorViewModel
import de.rholab.stoerspiel.vm.PlanPreviewViewModel
import de.rholab.stoerspiel.vm.QrShareViewModel
import de.rholab.stoerspiel.vm.ResultViewModel
import de.rholab.stoerspiel.vm.ScanViewModel
import de.rholab.stoerspiel.vm.ScheduleViewModel
import de.rholab.stoerspiel.vm.SettingsViewModel
import de.rholab.stoerspiel.vm.StarterViewModel
import de.rholab.stoerspiel.vm.TodayViewModel
import de.rholab.stoerspiel.vm.TrainingViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

/** The dependencies that live as long as the process (ADR 0006: no DI framework). */
class AppContainer(context: Context) {
    private val resolver = context.contentResolver
    private val starterSet = StarterSet(context.assets)

    // There must be only one instance per file in the process. A damaged file means choosing the folder again.
    /** The activity needs the appearance before there is a screen. */
    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("settings") },
    )

    /** The training log. It does not depend on the data folder. */
    val history by lazy { HistoryRepository(HistoryDatabase.open(context).history()) }

    private var library: Pair<Uri, LibraryRepository>? = null

    private val preview by lazy { TonePreview(context.getSystemService(AudioManager::class.java)) }

    /** The countdown of the settings, which the total time of a plan includes. */
    private val countdown = settings.training.map { it.countdown }

    /** The bridge to the training service. */
    val training = TrainingSession()

    /** The running training for after a death of the process, or its result until the user has dealt with it. */
    val sessions = SessionSnapshotStore(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("session") },
        // One thread, so that the states are written in the order they come in.
        CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
        isSaved = { history.exists(it) },
    )

    // One store per folder for everything: the library and the export of the log must not get in each other's way.
    private val stores = ConcurrentHashMap<Uri, DocumentTreeStore>()

    internal fun storeFor(folder: Uri): DocumentTreeStore =
        stores.computeIfAbsent(folder) { SafDocumentTreeStore(resolver, it) }

    // One repository per folder, so that all access to it goes through the same lock.
    private fun repositoryFor(folder: Uri): LibraryRepository {
        library?.let { (tree, repository) -> if (tree == folder) return repository }
        return LibraryRepository(storeFor(folder)).also { library = folder to it }
    }

    /** A fresh editor for each visit; [id] is `null` for a new exercise. */
    fun exerciseEditorFactory(folder: Uri, id: String?) = viewModelFactory {
        initializer { ExerciseEditorViewModel(repositoryFor(folder), id, settings) }
    }

    /** A fresh editor for each visit; [id] is `null` for a new plan. */
    fun planEditorFactory(folder: Uri, id: String?) = viewModelFactory {
        initializer { PlanEditorViewModel(repositoryFor(folder), id, countdown, settings) }
    }

    /** A fresh editor of the week schedule for each visit. */
    fun scheduleFactory(folder: Uri) = viewModelFactory {
        initializer { ScheduleViewModel(repositoryFor(folder)) }
    }

    /** The preview of one plan. */
    fun planPreviewFactory(folder: Uri, id: String) = viewModelFactory {
        initializer { PlanPreviewViewModel(repositoryFor(folder), id, countdown) }
    }

    /** A plan as QR codes. */
    fun qrShareFactory(folder: Uri, id: String, exercise: Boolean = false) = viewModelFactory {
        initializer { QrShareViewModel(repositoryFor(folder), id, exercise = exercise) }
    }

    /** One training of the log, which [tab] has read. */
    fun logEntryFactory(uuid: String, tab: HistoryViewModel) = viewModelFactory {
        initializer {
            LogEntryViewModel(uuid, tab.log, tab.locale, history, tab.drafts, undo::offer, tab::retry)
        }
    }

    /** The last deletion, as long as it can be taken back. */
    val undo = UndoSession(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    /** What waits to be looked at before it is imported. */
    val imports = ImportSession()

    fun scanFactory() = viewModelFactory {
        initializer { ScanViewModel(imports) }
    }

    val viewModels = viewModelFactory {
        initializer { ImportViewModel(imports, starterSet::load, ::repositoryFor) }
        initializer { LibraryViewModel(settings, undo::offer, ::repositoryFor) }
        initializer { TodayViewModel(::repositoryFor, countdown) }
        initializer {
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            SettingsViewModel(settings, version, preview::play)
        }
        initializer {
            TrainingViewModel(
                training,
                sessions,
                settings,
                ::repositoryFor,
                send = { TrainingService.send(context.applicationContext, it) },
            )
        }
        initializer { ResultViewModel(sessions, history, createSavedStateHandle()) }
        initializer { HistoryViewModel(history, createSavedStateHandle()) }
        initializer { HistoryBackupViewModel(history, ::storeFor, { readHistory(resolver, it) }) }
        initializer { StarterViewModel(settings, ::repositoryFor, starterSet::load) }
        initializer {
            DataFolderViewModel(settings, SafFolderAccess(resolver), ::storeFor)
        }
    }
}
