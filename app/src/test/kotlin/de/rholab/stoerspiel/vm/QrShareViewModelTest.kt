// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.ui.screens.share.QrShareAction
import de.rholab.stoerspiel.ui.screens.share.QrShareStatus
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
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class QrShareViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun put(folder: Folder, name: String, text: String) = files.put(folder, name, text.toByteArray())

    private fun exercise(id: String, description: String = "") = put(
        Folder.EXERCISES,
        "$id.json",
        """{"format": 1, "kind": "exercise", "id": "$id", "name": "E $id", "category": "warmup",
            "duration": "5m"$description}""",
    )

    private fun plan(vararg ids: String) = put(
        Folder.PLANS,
        "p.json",
        """{"format": 1, "kind": "plan", "id": "p", "name": "Basics",
            "entries": [${ids.joinToString { """{"exercise": "$it"}""" }}]}""",
    )

    private fun model() = QrShareViewModel(repository, "p", Dispatchers.Main)

    @Test
    fun aSmallPlanIsOneCode() = runTest {
        exercise("a")
        plan("a", "a")
        repository.refresh()
        val state = model().state.value

        assertEquals(QrShareStatus.READY, state.status)
        assertEquals("Basics" to 1, state.name to state.exercises)
        assertEquals(1, state.codes.size)
        assertEquals(true, state.file)
    }

    /** What is shared as a file is accepted on the other side. */
    @Test
    fun theFileIsABundle() = runTest {
        exercise("a")
        plan("a")
        repository.refresh()
        val file = model().file()!!

        assertEquals("p.json", file.name)
        val result = SafeImporter.read(file.content.inputStream(), DocumentKind.BUNDLE)
        assertIs<ImportResult.Accepted>(result)
    }

    @Test
    fun anExerciseIsSharedOnItsOwn() = runTest {
        exercise("a")
        repository.refresh()
        val model = QrShareViewModel(repository, "a", Dispatchers.Main, exercise = true)
        val state = model.state.value

        assertEquals(QrShareStatus.READY, state.status)
        assertEquals("E a" to true, state.name to state.single)
        val file = model.file()!!
        assertEquals("a.json", file.name)
        assertIs<ImportResult.Accepted>(SafeImporter.read(file.content.inputStream(), DocumentKind.EXERCISE))
    }

    @Test
    fun turningGoesRound() = runTest {
        // Text that DEFLATE cannot shrink much, so that several codes are needed.
        val random = Random(1)
        val ids = (1..4).map { "e$it" }
        for (id in ids) {
            val text = String(CharArray(1900) { ('a' + random.nextInt(26)) })
            exercise(id, ""","description": "$text"""")
        }
        plan(*ids.toTypedArray())
        repository.refresh()
        val model = model()
        val parts = model.state.value.codes.size
        check(parts > 1)

        model.onAction(QrShareAction.Previous)
        assertEquals(parts - 1, model.state.value.index)
        model.onAction(QrShareAction.Next)
        assertEquals(0, model.state.value.index)
        model.onAction(QrShareAction.Auto(false))
        assertEquals(false, model.state.value.auto)
    }

    @Test
    fun aPlanWithoutAllExercisesOrNoPlanAtAll() = runTest {
        plan("gone")
        repository.refresh()

        assertEquals(QrShareStatus.MISSING, model().state.value.status)
    }
}
