// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FolderAccess
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingReason
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingReason.FIRST_START
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingReason.FOLDER_UNAVAILABLE
import de.rholab.stoerspiel.ui.screens.onboarding.OnboardingUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
import java.io.File
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeFolderAccess : FolderAccess {
    val kept = mutableSetOf<Uri>()
    val gone = mutableSetOf<Uri>()
    var keepError: Exception? = null
    var releaseError: Exception? = null

    /** Holds back the next check, to let something else happen in the meantime. */
    var checkGate: CompletableDeferred<Unit>? = null

    override suspend fun keep(tree: Uri) {
        keepError?.let { throw it }
        kept += tree
    }

    override suspend fun release(tree: Uri) {
        releaseError?.let { throw it }
        kept -= tree
    }

    override suspend fun isAccessible(tree: Uri): Boolean {
        val accessible = tree in kept && tree !in gone
        checkGate?.also { checkGate = null }?.await()
        return accessible
    }
}

private class FakeStore : DocumentTreeStore by InMemoryDocumentTreeStore() {
    var broken = false
    var foldersCreated = false

    override suspend fun ensureFolders() {
        if (broken) throw IOException("broken")
        foldersCreated = true
    }
}

/** Choosing and watching the data folder, SPEC 5.1. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DataFolderViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val settings by lazy {
        SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "settings.preferences_pb") },
        )
    }
    private val access = FakeFolderAccess()
    private val stores = mutableMapOf<Uri, FakeStore>()

    private val first = Uri.parse("content://provider/tree/first")
    private val second = Uri.parse("content://provider/tree/second")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun store(tree: Uri) = stores.getOrPut(tree) { FakeStore() }

    private fun viewModel() = DataFolderViewModel(settings, access, ::store)

    /** The state after an earlier start of the app, in which [first] was chosen. */
    private suspend fun chosenEarlier() {
        settings.setDataFolder(first.toString())
        access.kept += first
    }

    private fun setup(reason: OnboardingReason, failed: Boolean = false) =
        DataFolderState.Setup(OnboardingUiState(reason, choiceFailed = failed))

    private suspend fun storedFolder() = settings.dataFolder.first()

    @Test
    fun asksForAFolderOnTheFirstStart() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(DataFolderState.Loading, awaitItem())
            viewModel.refresh()
            assertEquals(setup(FIRST_START), awaitItem())
        }
    }

    @Test
    fun neverShowsTheSetupWhenAFolderWasChosenEarlier() = runTest(dispatcher) {
        chosenEarlier()
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(DataFolderState.Loading, awaitItem())
            viewModel.refresh()
            assertEquals(DataFolderState.Ready(first), awaitItem())
            expectNoEvents()
        }
        assertTrue(store(first).foldersCreated)
    }

    @Test
    fun reportsAnUnavailableFolderAndRemembersIt() = runTest(dispatcher) {
        chosenEarlier()
        access.gone += first
        val viewModel = viewModel()

        viewModel.refresh()

        assertEquals(setup(FOLDER_UNAVAILABLE), viewModel.state.value)
        assertEquals(first.toString(), storedFolder())
    }

    @Test
    fun checksTheFolderAgainOnEveryRefresh() = runTest(dispatcher) {
        chosenEarlier()
        val viewModel = viewModel()
        viewModel.refresh()

        access.gone += first
        viewModel.refresh()
        assertEquals(setup(FOLDER_UNAVAILABLE), viewModel.state.value)

        access.gone -= first
        viewModel.refresh()
        assertEquals(DataFolderState.Ready(first), viewModel.state.value)
    }

    @Test
    fun aFolderWithoutUsableSubfoldersIsUnavailable() = runTest(dispatcher) {
        chosenEarlier()
        store(first).broken = true
        val viewModel = viewModel()

        viewModel.refresh()

        assertEquals(setup(FOLDER_UNAVAILABLE), viewModel.state.value)
    }

    @Test
    fun theChosenFolderIsKeptPreparedAndRemembered() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(first)

        assertEquals(DataFolderState.Ready(first), viewModel.state.value)
        assertEquals(setOf(first), access.kept)
        assertTrue(store(first).foldersCreated)
        assertEquals(first.toString(), storedFolder())
    }

    @Test
    fun cancellingThePickerChangesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(null)

        assertEquals(setup(FIRST_START), viewModel.state.value)
        assertEquals(emptySet(), access.kept)
        assertNull(storedFolder())
    }

    @Test
    fun aNewFolderGivesTheOldPermissionBack() = runTest(dispatcher) {
        chosenEarlier()
        access.gone += first
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(second)

        assertEquals(DataFolderState.Ready(second), viewModel.state.value)
        assertEquals(setOf(second), access.kept)
        assertEquals(second.toString(), storedFolder())
    }

    @Test
    fun choosingTheSameFolderAgainKeepsItsPermission() = runTest(dispatcher) {
        chosenEarlier()
        val viewModel = viewModel()

        viewModel.folderChosen(first)

        assertEquals(DataFolderState.Ready(first), viewModel.state.value)
        assertEquals(setOf(first), access.kept)
    }

    @Test
    fun anOldPermissionThatCannotBeReleasedDoesNotStopTheChange() = runTest(dispatcher) {
        chosenEarlier()
        access.releaseError = SecurityException("already gone")
        val viewModel = viewModel()

        viewModel.folderChosen(second)

        assertEquals(DataFolderState.Ready(second), viewModel.state.value)
        assertEquals(second.toString(), storedFolder())
    }

    @Test
    fun aFolderThatCannotBeUsedIsRejected() = runTest(dispatcher) {
        store(first).broken = true
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(first)

        assertEquals(setup(FIRST_START, failed = true), viewModel.state.value)
        assertEquals(emptySet(), access.kept)
        assertNull(storedFolder())
    }

    @Test
    fun aRefusedPermissionIsReported() = runTest(dispatcher) {
        access.keepError = SecurityException("not granted")
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(first)

        assertEquals(setup(FIRST_START, failed = true), viewModel.state.value)
        assertNull(storedFolder())
    }

    @Test
    fun aRejectedChoiceOfTheSameFolderKeepsItsPermission() = runTest(dispatcher) {
        chosenEarlier()
        store(first).broken = true
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(first)

        assertEquals(setup(FOLDER_UNAVAILABLE, failed = true), viewModel.state.value)
        assertEquals(setOf(first), access.kept)
    }

    @Test
    fun aRejectedChangeKeepsThePreviousFolder() = runTest(dispatcher) {
        chosenEarlier()
        store(second).broken = true
        val viewModel = viewModel()
        viewModel.refresh()

        viewModel.folderChosen(second)

        assertEquals(DataFolderState.Ready(first), viewModel.state.value)
        assertEquals(setOf(first), access.kept)
        assertEquals(first.toString(), storedFolder())
    }

    @Test
    fun theRejectionStaysVisibleAfterARefresh() = runTest(dispatcher) {
        store(first).broken = true
        val viewModel = viewModel()
        viewModel.folderChosen(first)

        viewModel.refresh()

        assertEquals(setup(FIRST_START, failed = true), viewModel.state.value)
    }

    @Test
    fun aSlowCheckDoesNotOverwriteANewChoice() = runTest(dispatcher) {
        chosenEarlier()
        access.gone += first
        val gate = CompletableDeferred<Unit>()
        access.checkGate = gate
        val viewModel = viewModel()

        viewModel.refresh()
        viewModel.folderChosen(second)
        gate.complete(Unit)

        assertEquals(DataFolderState.Ready(second), viewModel.state.value)
    }
}
