// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.schedule.isStartable
import de.rholab.stoerspiel.core.sequencer.phases
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.run.PendingResult
import de.rholab.stoerspiel.run.SessionSnapshotStore
import de.rholab.stoerspiel.run.Snapshot
import de.rholab.stoerspiel.run.TrainingOptions
import de.rholab.stoerspiel.run.TrainingRequest
import de.rholab.stoerspiel.run.TrainingService
import de.rholab.stoerspiel.run.TrainingSession
import de.rholab.stoerspiel.run.newUuid
import de.rholab.stoerspiel.run.remainingTime
import de.rholab.stoerspiel.run.runUiState
import de.rholab.stoerspiel.ui.screens.run.RunAction
import de.rholab.stoerspiel.ui.screens.run.RunUiState
import de.rholab.stoerspiel.ui.screens.today.TodayResume
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** What only the activity can do. */
enum class TrainingEvent {
    /** Ask for the permission to post notifications, at the first start (SPEC 7). */
    AskNotifications,

    /** The user wants them after all: ask again, or show the settings where Android does not ask any more. */
    AllowNotifications,
}

/**
 * Starts trainings and shows the running one (SPEC 6.5). The training itself belongs to the service; this sends it
 * commands.
 *
 * @param sessions the saved state of a training whose process died, and the result that waits
 * @param send sends an action to the training service
 * @param zone the time zone of the device, which can change while the app is open
 */
class TrainingViewModel(
    private val session: TrainingSession,
    private val sessions: SessionSnapshotStore,
    private val settings: SettingsRepository,
    private val repositoryFor: (Uri) -> LibraryRepository,
    private val send: (String) -> Unit,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    private val notificationsAllowed = MutableStateFlow(true)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val leftHanded = session.running.map { it?.bundle?.plan?.id }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyMap()) else settings.leftHanded(id) }

    val screen: StateFlow<RunUiState?> = combine(
        session.running,
        leftHanded,
        notificationsAllowed,
        settings.notificationsAsked,
        settings.notificationHintShown,
    ) { training, hands, allowed, asked, told ->
        training?.let { runUiState(it, notificationHint = !allowed && asked && !told, hands) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val keepScreenOn: StateFlow<Boolean> = combine(settings.training, session.running) { options, training ->
        options.keepScreenOn && training != null && !training.state.finished
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // The one from before this start; the service saves its own all the time.
    private val saved = MutableStateFlow<Snapshot?>(null)

    val resume: StateFlow<TodayResume?> = combine(saved, session.running) { snapshot, training ->
        snapshot?.takeIf { training == null }?.let(::resumeOf)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val hint = MutableStateFlow(false)

    /** The hint about the battery optimisation, before the first training. */
    val hintOpen: StateFlow<Boolean> = hint.asStateFlow()

    private var waiting: TrainingRequest? = null
    private var starting = false

    private val channel = Channel<TrainingEvent>(Channel.UNLIMITED)
    val events: Flow<TrainingEvent> = channel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val snapshot = sessions.snapshot.first()
            if (session.running.value == null) saved.value = snapshot
        }
        // The missing notifications are pointed out in one training only (SPEC 7), however it ends.
        viewModelScope.launch {
            var told = false
            screen.collect { state ->
                if (state == null && told) settings.setNotificationHintShown()
                told = state != null && (told || state.notificationHint)
            }
        }
    }

    /**
     * One tap to the training (SPEC 6.0). A running one is never replaced; an interrupted one is ended first, and its
     * result has to be dealt with before another training can start (SPEC 6.5).
     */
    fun start(folder: Uri, planId: String) {
        if (session.running.value != null || starting) return
        starting = true
        viewModelScope.launch {
            val result = sessions.result.first { it != PendingResult.Loading }
            // Read again: the system may have ended the service since the app was opened.
            val interrupted = sessions.snapshot.first()
            // Another tap was faster: what was read is the training that has just begun.
            if (session.running.value != null) {
                starting = false
                return@launch
            }
            if (interrupted != null) end(interrupted)
            val request = if (interrupted != null || result is PendingResult.Waiting) null else request(folder, planId)
            if (request == null) {
                starting = false
            } else if (settings.backgroundHintShown.first()) {
                launchTraining(request)
            } else {
                waiting = request
                hint.value = true
            }
        }
    }

    fun continueStart() {
        val request = waiting ?: return
        dismissHint()
        viewModelScope.launch {
            settings.setBackgroundHintShown()
            launchTraining(request)
        }
    }

    fun dismissHint() {
        waiting = null
        starting = false
        hint.value = false
    }

    fun resumeInterrupted() {
        val snapshot = saved.value ?: return
        saved.value = null
        viewModelScope.launch { launchTraining(snapshot.toRequest()) }
    }

    /** SPEC 6.7: what was played until the interruption becomes the result of an aborted training. */
    fun endInterrupted() {
        saved.value?.let(::end)
    }

    private fun end(snapshot: Snapshot) {
        saved.value = null
        sessions.finish(snapshot.finish(aborted = true, newUuid(), wallClock()))
    }

    /** Called when the app comes to the front and after the permission was answered. */
    fun notifications(allowed: Boolean) {
        notificationsAllowed.value = allowed
        // Shows the notification that could not be posted before.
        if (allowed && session.running.value?.state?.finished == false) send(TrainingService.ACTION_REFRESH)
    }

    fun onAction(action: RunAction) {
        when (action) {
            RunAction.Pause -> send(TrainingService.ACTION_PAUSE)
            RunAction.Resume -> send(TrainingService.ACTION_RESUME)
            RunAction.Skip -> send(TrainingService.ACTION_SKIP)
            RunAction.Restart -> send(TrainingService.ACTION_RESTART)
            RunAction.Stop -> send(TrainingService.ACTION_STOP)
            RunAction.AllowNotifications -> channel.trySend(TrainingEvent.AllowNotifications)
            is RunAction.LeftHanded -> {
                val plan = session.running.value?.bundle?.plan?.id ?: return
                viewModelScope.launch { settings.setLeftHanded(plan, action.exerciseId, action.hands) }
            }
        }
    }

    private suspend fun launchTraining(request: TrainingRequest) {
        saved.value = null
        session.running.value = null
        session.pending = request
        send(TrainingService.ACTION_START)
        starting = false
        if (!settings.notificationsAsked.first()) {
            settings.setNotificationsAsked()
            channel.send(TrainingEvent.AskNotifications)
        }
    }

    /** The plan with its exercises as they are now; `null` if it cannot be started. */
    private suspend fun request(folder: Uri, planId: String): TrainingRequest? {
        val state = repositoryFor(folder).start.first { it !is LibraryState.Loading }
        val library = (state as? LibraryState.Loaded)?.library ?: return null
        val plan = library.plans.filterIsInstance<LibraryFile.Valid<Plan>>()
            .firstOrNull { it.document.id == planId }?.document ?: return null
        val exercises = library.exercises.filterIsInstance<LibraryFile.Valid<Exercise>>()
            .associate { it.document.id to it.document }
        if (!plan.isStartable(exercises)) return null
        val options = settings.training.first()
        val now = wallClock()
        return TrainingRequest(
            Bundle(plan, plan.entries.map { it.exercise }.distinct().map(exercises::getValue)),
            TrainingOptions(options.countdown, options.warning, options.alarmSounds, options.sounds),
            now,
            zone().rules.getOffset(Instant.ofEpochMilli(now)),
        )
    }

    private fun resumeOf(snapshot: Snapshot): TodayResume? {
        val plan = snapshot.bundle.plan
        val phases = phases(
            plan.entries,
            snapshot.bundle.exercises.associateBy { it.id },
            snapshot.options.countdown,
        )
        val phase = phases.getOrNull(snapshot.state.index) ?: return null
        val exercise = snapshot.bundle.exercises.firstOrNull { it.id == plan.entries[phase.entry].exercise }
        return TodayResume(
            plan.name,
            phase.entry + 1,
            plan.entries.size,
            exercise?.name.orEmpty(),
            remainingTime(snapshot.state.remainingMs),
            localTime(Instant.ofEpochMilli(snapshot.startedAt).atOffset(snapshot.offset), "dMMMHHmm"),
        )
    }
}
