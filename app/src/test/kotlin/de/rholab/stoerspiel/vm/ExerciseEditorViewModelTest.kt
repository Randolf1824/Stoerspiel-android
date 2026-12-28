// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.Vec
import de.rholab.stoerspiel.core.editing.ExerciseField
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.nav.SLIDE_MILLIS
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The exercise editor (SPEC 6.2) for a new and for an existing exercise. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ExerciseEditorViewModelTest {
    private val files = InMemoryDocumentTreeStore()
    private val repository = LibraryRepository(files)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun put(id: String, name: String = "Name", more: String = "", fileName: String = "$id.json") {
        val json = """{"format": 1, "kind": "exercise", "id": "$id", "name": "$name", "category": "technique",
            "duration": "3m"$more}"""
        files.put(Folder.EXERCISES, fileName, json.toByteArray())
    }

    private suspend fun editor(id: String? = null): ExerciseEditorViewModel {
        repository.refresh()
        return ExerciseEditorViewModel(repository, id)
    }

    private val ExerciseEditorViewModel.current get() = state.value

    private fun fill(vm: ExerciseEditorViewModel, name: String = "Falkenberg") {
        vm.onAction(ExerciseEditorAction.NameChanged(name))
        vm.onAction(ExerciseEditorAction.CategoryChosen(Category.FOOTWORK))
        vm.onAction(ExerciseEditorAction.DurationChanged("5m"))
    }

    private suspend fun stored(id: String): Exercise {
        val entry = files.list(Folder.EXERCISES).single { it.name == "$id.json" }
        val result = files.read(entry) { SafeImporter.read(it, DocumentKind.EXERCISE, entry.name) }
        return assertIs<ImportResult.Accepted>(result).document as Exercise
    }

    // A new exercise

    @Test
    fun startsEmptyAndClean() = runTest {
        val vm = editor()

        assertEquals(EditorStatus.READY, vm.current.status)
        assertTrue(vm.current.isNew)
        assertFalse(vm.current.dirty)
        assertEquals("", vm.current.form.name)
        assertNull(vm.current.form.category)
    }

    @Test
    fun theIdFollowsTheNameUntilItIsEdited() = runTest {
        val vm = editor()

        vm.onAction(ExerciseEditorAction.NameChanged("Rückhand Block"))
        assertEquals("rueckhand-block", vm.current.form.id)
        assertTrue(vm.current.dirty)

        vm.onAction(ExerciseEditorAction.IdChanged("mein-block"))
        vm.onAction(ExerciseEditorAction.NameChanged("Anderer Name"))
        assertEquals("mein-block", vm.current.form.id)
    }

    /** Files that the app cannot use are counted, or the suggestion would be refused at saving. */
    @Test
    fun theSuggestedIdAvoidsEveryFileInTheFolder() = runTest {
        put("falkenberg")
        files.put(Folder.EXERCISES, "Aufschlag.json", "not json".toByteArray())
        val vm = editor()

        vm.onAction(ExerciseEditorAction.NameChanged("Falkenberg"))
        assertEquals("falkenberg-2", vm.current.form.id)

        vm.onAction(ExerciseEditorAction.NameChanged("Aufschlag"))
        assertEquals("aufschlag-2", vm.current.form.id)
    }

    @Test
    fun anInvalidFormShowsItsErrorsAndWritesNothing() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.NameChanged("Falkenberg"))

        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(
            setOf(ExerciseField.CATEGORY to "schema.missing_field", ExerciseField.DURATION to "duration.syntax"),
            vm.current.errors.map { it.field to it.code }.toSet(),
        )
        assertEquals(emptyList(), files.list(Folder.EXERCISES))
    }

    @Test
    fun changingAFieldClearsItsError() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.Save)

        vm.onAction(ExerciseEditorAction.CategoryChosen(Category.WARMUP))

        assertTrue(vm.current.errors.none { it.field == ExerciseField.CATEGORY })
        assertTrue(vm.current.errors.any { it.field == ExerciseField.NAME })
    }

    @Test
    fun savesANewExerciseAndCloses() = runTest {
        val vm = editor()
        fill(vm)
        vm.onAction(ExerciseEditorAction.TogglePlayStyle(PlayStyle.DEFENDER))

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Save)
            assertEquals(EditorEvent.Close, awaitItem())
        }

        val saved = stored("falkenberg")
        assertEquals("Falkenberg", saved.name)
        assertEquals(listOf(PlayStyle.DEFENDER), saved.playStyles)
    }

    @Test
    fun anIdThatIsTakenIsRefusedAtTheField() = runTest {
        put("falkenberg", "mine")
        val vm = editor()
        fill(vm)
        vm.onAction(ExerciseEditorAction.IdChanged("falkenberg"))

        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf(ExerciseField.ID to "id.taken"), vm.current.errors.map { it.field to it.code })
        assertEquals("mine", stored("falkenberg").name)
    }

    @Test
    fun aNameThatIsTakenIsRefusedAtTheName() = runTest {
        put("falkenberg", "Falkenberg")
        val vm = editor()
        fill(vm, "falkenberg ")

        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf(ExerciseField.NAME to "name.taken"), vm.current.errors.map { it.field to it.code })
        assertEquals(1, files.list(Folder.EXERCISES).size)
    }

    @Test
    fun renamingToTheNameOfAnotherIsRefused() = runTest {
        put("a", "Block")
        put("b", "Konter")
        val vm = editor("b")

        vm.onAction(ExerciseEditorAction.NameChanged("BLOCK"))
        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf("name.taken"), vm.current.errors.map { it.code })
        assertEquals("Konter", stored("b").name)
    }

    /** Files with the same name from elsewhere can still be edited. */
    @Test
    fun aNameThatWasAlreadyDoubleDoesNotBlockOtherChanges() = runTest {
        put("a", "Block")
        put("b", "Block")
        val vm = editor("b")

        vm.onAction(ExerciseEditorAction.DurationChanged("4m"))
        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(emptyList(), vm.current.errors)
        assertEquals(Duration(240), stored("b").duration)
    }

    @Test
    fun aNewNameAlsoRenamesTheFile() = runTest {
        put("alt", "Alt")
        val vm = editor("alt")

        vm.onAction(ExerciseEditorAction.NameChanged("Vorhand Kontern"))
        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf("vorhand-kontern.json"), files.list(Folder.EXERCISES).map { it.name })
        assertEquals("Vorhand Kontern", stored("vorhand-kontern").name)
    }

    @Test
    fun withoutANewNameTheFileKeepsItsOwn() = runTest {
        put("eigene-id", "Alt")
        val vm = editor("eigene-id")

        vm.onAction(ExerciseEditorAction.DurationChanged("4m"))
        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf("eigene-id.json"), files.list(Folder.EXERCISES).map { it.name })
    }

    private val line = Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100), n = 1)))

    @Test
    fun theBuilderOpensWithTheDrawingAndGivesItBackToTheForm() = runTest {
        val vm = editor()

        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val opened = checkNotNull(vm.current.builder)
        assertEquals(Diagram(), opened.diagram)

        vm.onAction(ExerciseEditorAction.DiagramEdited(opened.addArrow(Vec(0.0, -100.0), Vec(0.0, 100.0))))
        vm.onAction(ExerciseEditorAction.CloseDiagram)

        assertNull(vm.current.builder)
        assertEquals(line, vm.current.form.diagram)
        assertTrue(vm.current.dirty)
    }

    /** "Back" in the builder returns to the form and keeps the drawing; the editor asks before it is lost. */
    @Test
    fun backLeavesTheBuilderFirst() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.OpenDiagram)
        vm.onAction(ExerciseEditorAction.DiagramEdited(vm.current.builder!!.addArrow(Vec(0.0, -100.0), Vec(0.0, 100.0))))

        vm.onAction(ExerciseEditorAction.Back)

        assertNull(vm.current.builder)
        assertFalse(vm.current.discardAsked)
        assertEquals(line, vm.current.form.diagram)
    }

    /** A tap on the drawing counts late and may arrive after "Done". */
    @Test
    fun aLateChangeDoesNotOpenTheBuilderAgain() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val late = checkNotNull(vm.current.builder).addArrow(Vec(0.0, -100.0), Vec(0.0, 100.0))
        vm.onAction(ExerciseEditorAction.CloseDiagram)

        vm.onAction(ExerciseEditorAction.DiagramEdited(late))

        assertNull(vm.current.builder)
        assertNull(vm.current.form.diagram)
    }

    /** SPEC 6.3: words of older arrows become loose strokes, but opening alone changes nothing. */
    @Test
    fun openingAnOlderDrawingAloneLeavesItAsItIs() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val old = Diagram(arrows = listOf(Arrow(Point(0, -100), Point(0, 100), hand = Hand.FH)))
        vm.onAction(ExerciseEditorAction.DiagramEdited(DiagramEdit(old)))
        vm.onAction(ExerciseEditorAction.CloseDiagram)
        val before = vm.current.form

        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val opened = checkNotNull(vm.current.builder)
        assertEquals(1, opened.diagram.strokes.size)
        vm.onAction(ExerciseEditorAction.CloseDiagram)
        assertEquals(before, vm.current.form)

        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val changed = opened.addArrow(Vec(20.0, -100.0), Vec(20.0, 100.0))
        vm.onAction(ExerciseEditorAction.DiagramEdited(changed.undo()))
        vm.onAction(ExerciseEditorAction.CloseDiagram)
        assertEquals(before, vm.current.form)
    }

    @Test
    fun aDrawingThatIsUndoneLeavesNothingBehind() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.OpenDiagram)
        val drawn = vm.current.builder!!.addArrow(Vec(0.0, -100.0), Vec(0.0, 100.0))
        vm.onAction(ExerciseEditorAction.DiagramEdited(drawn.undo()))

        vm.onAction(ExerciseEditorAction.CloseDiagram)

        assertNull(vm.current.form.diagram)
        assertFalse(vm.current.dirty)
    }

    /** The screen scrolls to the first error each time a save is refused, also with the same error again. */
    @Test
    fun everyRefusedSaveIsCounted() = runTest {
        val vm = editor()

        vm.onAction(ExerciseEditorAction.Save)
        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(2, vm.current.refused)
    }

    /** The file arrives after the form was checked: the repository must still refuse to replace it. */
    @Test
    fun aFileThatArrivesWhileEditingIsNotReplaced() = runTest {
        val vm = editor()
        fill(vm)
        put("falkenberg", "arrived meanwhile")

        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(listOf(ExerciseField.ID to "id.taken"), vm.current.errors.map { it.field to it.code })
        assertEquals("arrived meanwhile", stored("falkenberg").name)
    }

    @Test
    fun backWithoutChangesClosesAtOnce() = runTest {
        val vm = editor()

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Back)
            assertEquals(EditorEvent.Close, awaitItem())
        }
    }

    @Test
    fun backWithChangesAsksBeforeDiscarding() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.NameChanged("x"))

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Back)
            expectNoEvents()
            assertTrue(vm.current.discardAsked)

            vm.onAction(ExerciseEditorAction.DismissDialog)
            assertFalse(vm.current.discardAsked)

            vm.onAction(ExerciseEditorAction.Back)
            vm.onAction(ExerciseEditorAction.ConfirmDiscard)
            assertEquals(EditorEvent.Close, awaitItem())
            // The dialog fades out while the editor slides away.
            assertFalse(vm.current.discardAsked)
        }
        assertEquals(emptyList(), files.list(Folder.EXERCISES))
    }

    // An existing exercise

    @Test
    fun loadsAnExistingExerciseWithItsFixedId() = runTest {
        put("falkenberg", "Falkenberg")
        val vm = editor("falkenberg")

        assertEquals(EditorStatus.READY, vm.current.status)
        assertFalse(vm.current.isNew)
        assertEquals("Falkenberg", vm.current.form.name)
        assertEquals("3m", vm.current.form.duration)
        assertFalse(vm.current.dirty)

        // The id does not change, whatever is tried.
        vm.onAction(ExerciseEditorAction.IdChanged("other"))
        vm.onAction(ExerciseEditorAction.NameChanged("Neuer Name"))
        assertEquals("falkenberg", vm.current.form.id)
    }

    @Test
    fun savesChangesUnderTheNewName() = runTest {
        put("falkenberg", "Falkenberg")
        val vm = editor("falkenberg")
        vm.onAction(ExerciseEditorAction.NameChanged("Falkenberg neu"))

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Save)
            assertEquals(EditorEvent.Close, awaitItem())
        }

        assertEquals("Falkenberg neu", stored("falkenberg-neu").name)
        assertEquals(listOf("falkenberg-neu.json"), files.list(Folder.EXERCISES).map { it.name })
    }

    @Test
    fun anExerciseThatIsNotThereIsMissing() = runTest {
        assertEquals(EditorStatus.MISSING, editor("gone").current.status)
    }

    @Test
    fun aFaultyFileCannotBeEdited() = runTest {
        files.put(Folder.EXERCISES, "broken.json", "not json".toByteArray())

        assertEquals(EditorStatus.MISSING, editor("broken").current.status)
    }

    /** SPEC 4.1: saving drops fields the app does not know; the user is told before. */
    @Test
    fun namesTheUnknownFieldsThatSavingDrops() = runTest {
        put("x", more = """, "color": "red", "weird_\u0007": 1""")
        val vm = editor("x")

        assertEquals(listOf("color", "weird_\\u0007"), vm.current.droppedFields)
    }

    @Test
    fun keepsTheDiagramWhenSaving() = runTest {
        put("x", more = """, "diagram": {"arrows": [{"from": [-40, -150], "to": [50, 90], "n": 1}]}""")
        val vm = editor("x")
        vm.onAction(ExerciseEditorAction.NameChanged("Neu"))

        vm.onAction(ExerciseEditorAction.Save)

        assertEquals(1, stored("neu").diagram?.arrows?.size)
    }

    @Test
    fun reportsAFileThatCannotBeWritten() = runTest {
        put("x")
        val vm = editor("x")
        vm.onAction(ExerciseEditorAction.NameChanged("Neu"))
        files.put(Folder.EXERCISES, "x.json", "not json".toByteArray())
        repository.refresh()

        vm.onAction(ExerciseEditorAction.Save)

        assertTrue(vm.current.saveFailed)
        assertFalse(vm.current.saving)
    }

    @Test
    fun theButtonsStepTheDurationAndClearItsError() = runTest {
        val vm = editor()
        vm.onAction(ExerciseEditorAction.DurationChanged("abc"))
        vm.onAction(ExerciseEditorAction.Save)
        assertTrue(vm.current.errors.any { it.field == ExerciseField.DURATION })

        vm.onAction(ExerciseEditorAction.StepDuration(30))

        assertEquals("5m30s", vm.current.form.duration)
        assertTrue(vm.current.errors.none { it.field == ExerciseField.DURATION })
        assertTrue(vm.current.dirty)
    }

    // The player switch is not in the editor any more (SPEC 6.2)

    @Test
    fun savingKeepsThePlayerSwitchOfTheFile() = runTest {
        put("falkenberg", "Falkenberg", more = """, "player_switch": true""")
        val vm = editor("falkenberg")
        vm.onAction(ExerciseEditorAction.NameChanged("Falkenberg neu"))

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Save)
            assertEquals(EditorEvent.Close, awaitItem())
        }
        assertTrue(stored("falkenberg-neu").playerSwitch)
    }

    // Leaving must not wait for the folder to be read again

    private fun slowRepository(slowAfter: () -> Boolean, gate: CompletableDeferred<Unit>): LibraryRepository {
        val slow = object : DocumentTreeStore by files {
            override suspend fun list(folder: Folder): List<FileEntry> {
                if (slowAfter()) gate.await()
                return files.list(folder)
            }
        }
        return LibraryRepository(slow)
    }

    @Test
    fun savingClosesBeforeTheFolderIsReadAgainAndTheLibraryCatchesUp() = runTest {
        val gate = CompletableDeferred<Unit>()
        val slow = slowRepository({ files.exists(Folder.EXERCISES, "falkenberg.json") }, gate)
        slow.refresh()
        val vm = ExerciseEditorViewModel(slow, null)
        fill(vm)

        vm.events.test {
            vm.onAction(ExerciseEditorAction.Save)
            assertEquals(EditorEvent.Close, awaitItem())
        }
        gate.complete(Unit)
        // The list behind the editor stays as it is while the editor slides out; a changing list made that stutter.
        advanceTimeBy(SLIDE_MILLIS / 2L)
        assertEquals(0, ((slow.state.value as LibraryState.Loaded).library.exercises).size)
        // Afterwards the folder is read again, also if the editor is gone by then.
        advanceUntilIdle()
        assertEquals(1, ((slow.state.value as LibraryState.Loaded).library.exercises).size)
    }

}
