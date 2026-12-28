// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.settings.SettingsRepository
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferAction
import de.rholab.stoerspiel.ui.screens.onboarding.StarterOfferUiState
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class WritableStore(
    val files: InMemoryDocumentTreeStore = InMemoryDocumentTreeStore(),
) : DocumentTreeStore by files {
    var gone = false
    var failingWrites = false
    var writes = 0
    var writeGate: CompletableDeferred<Unit>? = null

    override suspend fun list(folder: Folder) = if (gone) throw IOException("gone") else files.list(folder)

    override suspend fun write(target: WriteTarget, content: ByteArray) {
        writeGate?.also { writeGate = null }?.await()
        if (failingWrites) throw IOException("disk full")
        writes++
        files.write(target, content)
    }
}

/** "Insert the example exercises?" after the first choice of a folder, SPEC 6.9. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class StarterViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val settings by lazy {
        SettingsRepository(
            PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "settings.preferences_pb") },
        )
    }
    private val folder = Uri.parse("content://provider/tree/first")
    private val store = WritableStore()
    private val repository = LibraryRepository(store)
    private val starter = listOf(Exercise("example", "Example", Category.TECHNIQUE, Duration(60)))

    private fun viewModel() = StarterViewModel(settings, { repository }) { starter }

    private val question = StarterOfferUiState()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private suspend fun offered() = settings.starterOffered.first()

    private suspend fun names() = store.files.list(Folder.EXERCISES).map { it.name }

    @Test
    fun asksWhenTheFolderIsEmpty() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertNull(viewModel.state.value)

        viewModel.open(folder)

        assertEquals(question, viewModel.state.value)
        assertFalse(offered())
        assertEquals(0, store.writes)
    }

    @Test
    fun doesNotAskForAFolderWithFilesAndNeverLater() = runTest(dispatcher) {
        store.files.put(Folder.PLANS, "broken.json", "{".toByteArray())
        val viewModel = viewModel()

        viewModel.open(folder)

        assertNull(viewModel.state.value)
        assertTrue(offered())
    }

    @Test
    fun insertsTheExamples() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.open(folder)

        viewModel.onAction(StarterOfferAction.Insert)

        assertEquals(listOf("example.json"), names())
        assertNull(viewModel.state.value)
        assertTrue(offered())
    }

    @Test
    fun aRefusalIsRemembered() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.open(folder)

        viewModel.onAction(StarterOfferAction.Skip)

        assertNull(viewModel.state.value)
        assertTrue(offered())
        val later = viewModel()
        later.open(folder)
        assertNull(later.state.value)
        assertEquals(emptyList(), names())
    }

    @Test
    fun showsThatItIsWorkingAndInsertsOnlyOnce() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.open(folder)
        val gate = CompletableDeferred<Unit>()
        store.writeGate = gate

        viewModel.onAction(StarterOfferAction.Insert)
        viewModel.onAction(StarterOfferAction.Insert)
        viewModel.open(folder)

        assertEquals(StarterOfferUiState(busy = true), viewModel.state.value)
        gate.complete(Unit)
        assertNull(viewModel.state.value)
        assertEquals(1, store.writes)
    }

    @Test
    fun aFailedInsertCanBeRepeated() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.open(folder)
        store.failingWrites = true

        viewModel.onAction(StarterOfferAction.Insert)

        assertEquals(StarterOfferUiState(failed = true), viewModel.state.value)
        assertFalse(offered())

        store.failingWrites = false
        viewModel.onAction(StarterOfferAction.Insert)

        assertNull(viewModel.state.value)
        assertEquals(listOf("example.json"), names())
    }

    @Test
    fun waitsForAFolderThatCanBeRead() = runTest(dispatcher) {
        store.gone = true
        val viewModel = viewModel()
        viewModel.open(folder)
        assertNull(viewModel.state.value)
        assertFalse(offered())

        store.gone = false
        viewModel.open(folder)

        assertEquals(question, viewModel.state.value)
    }
}
