// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.importing.ImportType
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.data.importing.ImportSession
import de.rholab.stoerspiel.data.importing.ImportSource
import de.rholab.stoerspiel.data.importing.Incoming
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.ui.screens.share.ImportAction
import de.rholab.stoerspiel.ui.screens.share.ImportOrigin
import de.rholab.stoerspiel.ui.screens.share.ImportStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ImportViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)
    private val session = ImportSession()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val documents = Incoming.Documents(
        ImportSource.Qr(2),
        listOf(Exercise("a", "Warm up", Category.WARMUP, Duration(60))),
        listOf(Plan("p", "Basics", listOf(PlanEntry("a")))),
    )

    private fun local() = files.put(
        Folder.EXERCISES,
        "a.json",
        """{"format": 1, "kind": "exercise", "id": "a", "name": "Mine", "category": "warmup", "duration": "1m"}"""
            .toByteArray(),
    )

    private val examples = listOf(
        Exercise("a", "Example", Category.WARMUP, Duration(60)),
        Plan("start", "Start", listOf(PlanEntry("a"))),
    )

    private fun model() = ImportViewModel(session, { examples }) { repository }.apply { open(android.net.Uri.EMPTY) }

    @Test
    fun showsWhatIsNewAndWhatConflicts() = runTest {
        local()
        val model = model()
        assertNull(model.state.value)
        session.offer(documents)
        val state = model.state.value!!

        assertEquals(ImportStatus.READY, state.status)
        assertEquals("Basics", state.title)
        assertEquals(Triple(1, 1, 1), Triple(state.exercises, state.added, state.conflicts.size))
        assertEquals(Resolution.KEEP_BOTH, state.conflicts.single().resolution)
    }

    @Test
    fun takesOverWithTheChoicesAndSaysSo() = runTest {
        local()
        val model = model()
        session.offer(documents)

        model.onAction(ImportAction.Choose(ItemKey(ImportType.EXERCISE, "a"), Resolution.SKIP))
        assertEquals(Resolution.SKIP, model.state.value!!.conflicts.single().resolution)
        model.onAction(ImportAction.Confirm)

        assertNull(model.state.value)
        assertNull(session.state.value)
        assertTrue(model.imported.value)
        assertTrue(files.exists(Folder.PLANS, "p.json"))
        assertTrue(!files.exists(Folder.EXERCISES, "a-2.json"))
    }

    @Test
    fun whatIsAlreadyThereCanOnlyBeClosed() = runTest {
        val model = model()
        session.offer(documents)
        model.onAction(ImportAction.Confirm)
        session.offer(documents)

        val state = model.state.value!!
        assertEquals(ImportStatus.NOTHING_NEW, state.status)
        model.onAction(ImportAction.Close)
        assertNull(model.state.value)
    }

    /** SPEC 6.6: one exercise on its own is named in the preview and written without a plan. */
    @Test
    fun aSingleExerciseCanBeTakenOver() = runTest {
        local()
        val model = model()
        session.offer(Incoming.Documents(ImportSource.Qr(1), documents.exercises, emptyList()))
        val state = model.state.value!!

        assertEquals("Warm up", state.title)
        assertEquals(
            listOf(Resolution.KEEP_BOTH, Resolution.OVERWRITE, Resolution.SKIP),
            state.conflicts.single().options,
        )
        model.onAction(ImportAction.Confirm)
        assertTrue(files.exists(Folder.EXERCISES, "a-2.json"))
    }

    /** SPEC 6.9: existing files are never overwritten; the rest is as for any import. */
    @Test
    fun theExamplesCanBeAddedAgain() = runTest {
        local()
        val model = model()
        model.addExamples()
        val state = model.state.value!!

        assertEquals(ImportOrigin.EXAMPLES, state.origin)
        assertNull(state.title)
        assertEquals(listOf(Resolution.KEEP_BOTH, Resolution.SKIP), state.conflicts.single().options)
        model.onAction(ImportAction.Confirm)
        assertTrue(files.exists(Folder.EXERCISES, "a-2.json"))
        assertTrue(files.exists(Folder.PLANS, "start.json"))
    }

    @Test
    fun aRefusedImportShowsItsErrors() = runTest {
        val model = model()
        session.offer(Incoming.Refused(ImportSource.File("x.json"), listOf(Issue("json.syntax", line = 1))))

        val state = model.state.value!!
        assertEquals(ImportStatus.REFUSED, state.status)
        assertEquals("x.json", state.fileName)
        assertEquals("json.syntax", state.issues.single().code)
    }
}
