// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.sequencer.SequencerState
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.HeldBackStore
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.run.PendingResult
import de.rholab.stoerspiel.run.RunningTraining
import de.rholab.stoerspiel.run.SAMPLE_BUNDLE
import de.rholab.stoerspiel.run.SessionSnapshotStore
import de.rholab.stoerspiel.run.Snapshot
import de.rholab.stoerspiel.run.TrainingController
import de.rholab.stoerspiel.run.TrainingOptions
import de.rholab.stoerspiel.run.TrainingRequest
import de.rholab.stoerspiel.run.TrainingService
import de.rholab.stoerspiel.run.TrainingSession
import de.rholab.stoerspiel.ui.screens.run.RunAction
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TrainingViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)
    private val session = TrainingSession()
    private val sent = mutableListOf<String>()
    private var now = 1000L
    private var zone = ZoneId.of("Europe/Berlin")
    private val folder = Uri.parse("content://a/tree/1")
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private val settings by lazy {
        SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "s.preferences_pb") })
    }

    private val sessions by lazy {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "r.preferences_pb") }
        SessionSnapshotStore(store, scope)
    }

    private fun waiting() = (sessions.result.value as? PendingResult.Waiting)?.entry

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun plan() {
        files.put(
            Folder.EXERCISES,
            "a.json",
            """{"format": 1, "kind": "exercise", "id": "a", "name": "Warm up", "category": "warmup",
                "duration": "5m"}""".toByteArray(),
        )
        files.put(
            Folder.PLANS,
            "p.json",
            """{"format": 1, "kind": "plan", "id": "p", "name": "Basics",
                "entries": [{"exercise": "a"}]}""".toByteArray(),
        )
        repository.refresh()
    }

    private suspend fun viewModel(snapshot: Snapshot? = null): TrainingViewModel {
        snapshot?.let { sessions.save(it).join() }
        return TrainingViewModel(session, sessions, settings, { repository }, sent::add, { now }, { zone })
    }

    private val snapshot = Snapshot(
        SAMPLE_BUNDLE,
        TrainingOptions(),
        startedAt = 5,
        offset = ZoneOffset.ofHours(9),
        state = SequencerState(1, 0, 20_000, paused = true, finished = false, activeMs = listOf(0, 0), skipped = setOf()),
    )

    /** SPEC 6.5: before the first training once the hint about the battery optimisation. */
    @Test
    fun theFirstStartShowsTheHintAndThenBegins() = runTest {
        plan()
        val vm = viewModel()

        vm.start(folder, "p")
        vm.hintOpen.first { it }
        assertEquals(emptyList(), sent)

        vm.continueStart()
        vm.events.first()
        assertEquals(listOf(TrainingService.ACTION_START), sent)
        val request = assertNotNull(session.pending)
        assertEquals("p", request.bundle.plan.id)
        assertEquals(listOf("a"), request.bundle.exercises.map { it.id })
        assertEquals(TrainingOptions(Duration(5), warning = true, alarmSounds = false), request.options)
    }

    /** SPEC §7: "start training" works as soon as the start page offers it. */
    @Test
    fun aTrainingStartsBeforeExercisesNoPlanUsesAreRead() = runTest {
        plan()
        files.put(
            Folder.EXERCISES,
            "unused.json",
            """{"format": 1, "kind": "exercise", "id": "unused", "name": "Unused", "category": "warmup",
                "duration": "5m"}""".toByteArray(),
        )
        val store = HeldBackStore(files, "unused.json")
        val large = LibraryRepository(store)
        val refresh = launch(Dispatchers.Unconfined) { large.refresh() }
        val vm = TrainingViewModel(session, sessions, settings, { large }, sent::add, { now }, { zone })

        vm.start(folder, "p")
        vm.hintOpen.first { it }

        store.release.complete(Unit)
        refresh.join()
    }

    @Test
    fun aDismissedHintStartsNothing() = runTest {
        plan()
        val vm = viewModel()
        vm.start(folder, "p")
        vm.hintOpen.first { it }

        vm.dismissHint()

        assertEquals(emptyList(), sent)
    }

    @Test
    fun laterStartsBeginAtOnceWithTheSettings() = runTest {
        plan()
        settings.setBackgroundHintShown()
        settings.updateTraining { it.copy(countdownOn = false) }
        val vm = viewModel()

        vm.start(folder, "p")
        vm.events.first()

        assertEquals(listOf(TrainingService.ACTION_START), sent)
        assertNull(session.pending!!.options.countdown)
    }

    /** SPEC 5.3: the zone at the start, also if the user travels while the app is open. */
    @Test
    fun aTrainingKnowsTheOffsetAtItsStart() = runTest {
        plan()
        settings.setBackgroundHintShown()
        val vm = viewModel()
        now = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli()

        vm.start(folder, "p")
        vm.events.first()
        assertEquals(now to ZoneOffset.ofHours(2), session.pending!!.let { it.startedAt to it.offset })

        zone = ZoneId.of("Asia/Kolkata")
        session.pending = null
        vm.start(folder, "p")
        assertEquals(ZoneOffset.ofHoursMinutes(5, 30), session.pending!!.offset)
    }

    @Test
    fun theInterruptedTrainingIsOfferedAndCanGoOn() = runTest {
        val vm = viewModel(snapshot)
        val offered = vm.resume.first { it != null }!!
        assertEquals("Plan", offered.plan)
        // In the time of the place it began at.
        assertEquals("Jan 1, 09:00", offered.started)

        vm.resumeInterrupted()

        assertEquals(listOf(TrainingService.ACTION_START), sent)
        assertEquals(snapshot.state, session.pending!!.restore)
        assertEquals(ZoneOffset.ofHours(9), session.pending!!.offset)
    }

    /** SPEC 6.0, 6.7 */
    @Test
    fun theInterruptedTrainingCanBeEndedAndLeavesItsResult() = runTest {
        val vm = viewModel(snapshot.copy(state = snapshot.state.copy(activeMs = listOf(12_000, 0))))
        vm.resume.first { it != null }

        vm.endInterrupted()
        vm.endInterrupted()

        assertNull(vm.resume.first { it == null })
        val result = assertNotNull(waiting())
        assertEquals(true, result.aborted)
        assertEquals("1970-01-01T09:00:00+09:00", result.startedAt.format())
        assertEquals(12, result.exercises.first().active.seconds)
        assertNull(sessions.snapshot.first { it == null })
        assertEquals(emptyList(), sent)
    }

    /** SPEC 6.5: also when it was interrupted while the app was open. */
    @Test
    fun startingAnotherTrainingEndsTheInterruptedOneFirst() = runTest {
        plan()
        settings.setBackgroundHintShown()
        val vm = viewModel()
        sessions.save(snapshot).join()

        vm.start(folder, "p")

        val result = sessions.result.first { it is PendingResult.Waiting }
        vm.start(folder, "p")
        assertEquals(result, sessions.result.value)
        assertEquals(emptyList(), sent)

        sessions.settle(assertNotNull(waiting()).uuid).join()
        vm.start(folder, "p")
        vm.events.first()
        assertEquals(listOf(TrainingService.ACTION_START), sent)
    }

    /** Two quick taps: the state read for the second one is that of the training the first one has just begun. */
    @Test
    fun aTrainingThatHasJustBegunIsNotTakenForAnInterruptedOne() = runTest {
        plan()
        val stored = PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "h.preferences_pb") }
        val open = MutableStateFlow(true)
        val held = object : DataStore<Preferences> by stored {
            override val data = flow {
                open.first { it }
                emitAll(stored.data)
            }
        }
        val slow = SessionSnapshotStore(held, scope)
        val vm = TrainingViewModel(session, slow, settings, { repository }, sent::add, { now }, { zone })
        slow.result.first { it != PendingResult.Loading }
        vm.resume.first { it == null }

        open.value = false
        vm.start(folder, "p")
        slow.save(snapshot).join()
        session.running.value = running()
        open.value = true
        slow.snapshot.first { it != null }

        assertEquals(PendingResult.None, slow.result.value)
        assertEquals(emptyList(), sent)
    }

    /** SPEC 7: pointed out in one training only, however that ends. */
    @Test
    fun theHintIsOverWithTheTraining() = runTest {
        settings.setNotificationsAsked()
        val vm = viewModel()
        vm.notifications(false)
        session.running.value = running()
        vm.screen.first { it?.notificationHint == true }
        assertEquals(false, settings.notificationHintShown.first())

        session.running.value = null

        assertEquals(true, settings.notificationHintShown.first { it })
    }

    /** SPEC 7: asked at the first start; only afterwards the timer says what is missing. */
    @Test
    fun theFirstStartAsksForNotificationsAndTheHintComesAfterwards() = runTest {
        plan()
        settings.setBackgroundHintShown()
        val vm = viewModel()
        vm.notifications(false)

        vm.start(folder, "p")

        assertEquals(TrainingEvent.AskNotifications, vm.events.first())
        assertEquals(true, settings.notificationsAsked.first())
    }

    @Test
    fun theHintWaitsUntilTheSystemWasAsked() = runTest {
        val vm = viewModel()
        vm.notifications(false)
        session.running.value = running()

        assertEquals(false, vm.screen.first { it != null }!!.notificationHint)

        settings.setNotificationsAsked()
        vm.screen.first { it!!.notificationHint }
        vm.onAction(RunAction.AllowNotifications)
        assertEquals(TrainingEvent.AllowNotifications, vm.events.first())
    }

    private fun running(): RunningTraining {
        var training: RunningTraining? = null
        val request = TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 0, ZoneOffset.UTC)
        TrainingController(request, { 0 }, {}, {}, { training = it }, {}, {}).start()
        return training!!
    }

    @Test
    fun aChangeDuringTheTrainingIsRememberedForThePlan() = runTest {
        val vm = viewModel()
        session.running.value = running()

        vm.onAction(RunAction.LeftHanded("a", Handedness(leftB = true)))

        val plan = SAMPLE_BUNDLE.plan.id
        assertEquals(mapOf("a" to Handedness(leftB = true)), settings.leftHanded(plan).first { it.isNotEmpty() })
        vm.screen.first { it!!.leftHanded == Handedness(leftB = true) }
    }

    @Test
    fun passesTheCommandsOn() = runTest {
        val vm = viewModel()

        listOf(RunAction.Pause, RunAction.Resume, RunAction.Skip, RunAction.Restart, RunAction.Stop)
            .forEach(vm::onAction)

        assertEquals(
            listOf(
                TrainingService.ACTION_PAUSE,
                TrainingService.ACTION_RESUME,
                TrainingService.ACTION_SKIP,
                TrainingService.ACTION_RESTART,
                TrainingService.ACTION_STOP,
            ),
            sent,
        )
    }
}
