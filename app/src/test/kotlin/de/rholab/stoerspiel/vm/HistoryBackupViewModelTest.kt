// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.importing.ForeignFile
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import de.rholab.stoerspiel.ui.screens.history.BackupAction
import de.rholab.stoerspiel.ui.screens.history.BackupError
import de.rholab.stoerspiel.ui.screens.history.BackupMessage
import de.rholab.stoerspiel.ui.screens.history.BackupStep
import de.rholab.stoerspiel.ui.screens.history.BackupUiState
import de.rholab.stoerspiel.ui.screens.history.BackupWork
import de.rholab.stoerspiel.ui.screens.history.LogAccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.io.InputStream
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NAME = "training-log-2026-12-24"

/** The sheet for export and import of the training log (SPEC 5.2, 6.7). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class HistoryBackupViewModelTest {
    private val database = HistoryDatabase.open(ApplicationProvider.getApplicationContext<StoerspielApp>())
    private val history = HistoryRepository(database.history())
    private val files = InMemoryDocumentTreeStore()
    private val folder = Uri.parse("content://tree/a")
    private var now = OffsetDateTime.parse("2026-12-24T19:30:00+01:00")

    private var gone = false
    private var failingWrites = false
    private var writes = 0

    /** Hold back a write, a listing and a read until they are completed. */
    private var writeGate = CompletableDeferred(Unit)
    private var listGate = CompletableDeferred(Unit)
    private var readGate = CompletableDeferred(Unit)
    private val store = object : DocumentTreeStore by files {
        override suspend fun list(folder: Folder): List<FileEntry> {
            listGate.await()
            if (gone) throw IOException("gone")
            return files.list(folder)
        }

        override suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T {
            readGate.await()
            return files.read(entry, block)
        }

        override suspend fun write(target: WriteTarget, content: ByteArray) {
            writes++
            writeGate.await()
            if (failingWrites) throw IOException("full")
            files.write(target, content)
        }
    }
    private var foreign: ByteArray? = null

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private fun entry(number: Int) = HistoryEntry(
        "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0'),
        assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00")),
        "basics",
        "Basics",
        Duration(60),
        aborted = false,
        listOf(HistoryExercise("a", "A", Duration(60), skipped = false)),
    )

    private fun viewModel(open: Boolean = true) = HistoryBackupViewModel(
        history,
        { store },
        { ForeignFile("copy.json", foreign?.let { SafeImporter.read(it.inputStream(), DocumentKind.HISTORY) }) },
        { now },
    ).also { if (open) it.open(folder) }

    /** The database works on threads of its own, so this waits in real time. */
    private suspend fun HistoryBackupViewModel.shown(condition: (BackupUiState) -> Boolean): BackupUiState =
        withContext(Dispatchers.Default) { withTimeout(5000) { state.first { it != null && condition(it) } } }!!

    private suspend fun HistoryBackupViewModel.message(): BackupMessage =
        withContext(Dispatchers.Default) { withTimeout(5000) { message.first { it != null } } }!!

    private suspend fun HistoryBackupViewModel.closed() =
        withContext(Dispatchers.Default) { withTimeout(5000) { state.first { it == null } } }

    private suspend fun HistoryBackupViewModel.ready(): BackupUiState {
        show()
        return shown { it.log == LogAccess.READY || it.log == LogAccess.EMPTY }
    }

    private suspend inline fun <reified T : BackupStep> HistoryBackupViewModel.step(): T =
        shown { it.step is T && it.work == null }.step as T

    /** The preview once the numbers are there. */
    private suspend fun HistoryBackupViewModel.preview(): BackupStep.Preview =
        shown { (it.step as? BackupStep.Preview)?.new != null && it.work == null }.step as BackupStep.Preview

    private suspend fun stored() = (history.state.first() as HistoryState.Loaded).entries.size

    /** An export with the trainings 1 to [count]. */
    private fun log(count: Int, more: String = "") = """{"format": 1, "kind": "history",
        "exported_at": "2026-10-22T19:30:00+02:00"$more, "entries": [${
        (1..count).joinToString { number ->
            """{"uuid": "${entry(number).uuid}", "started_at": "2026-10-21T18:05:00+02:00", "plan_id": "basics",
                "plan_name": "Basics", "total_duration": "1m", "aborted": false,
                "exercises": [{"id": "a", "name": "A", "active": "1m", "skipped": false}]}"""
        }
    }]}""".toByteArray()

    @Test
    fun exportsAndSaysSo() = runTest {
        history.add(entry(1))
        val vm = viewModel()
        assertNull(vm.state.value)
        assertEquals(NAME, vm.ready().exportName)

        vm.onAction(BackupAction.Export)

        assertEquals(BackupMessage.Exported, vm.message())
        vm.closed()
        assertTrue(files.exists(Folder.HISTORY, "$NAME.json") && files.exists(Folder.HISTORY, "$NAME.csv"))
        vm.seen()
        assertNull(vm.message.value)
    }

    @Test
    fun aSecondTapDoesNotExportAgain() = runTest {
        history.add(entry(1))
        writeGate = CompletableDeferred()
        val vm = viewModel()
        vm.ready()

        repeat(3) { vm.onAction(BackupAction.Export) }
        assertEquals(BackupWork.EXPORTING, vm.state.value?.work)
        vm.onAction(BackupAction.ChooseFile)
        writeGate.complete(Unit)

        vm.message()
        assertEquals(2, writes)
    }

    @Test
    fun anEmptyLogIsNotExported() = runTest {
        val vm = viewModel()
        assertEquals(LogAccess.EMPTY, vm.ready().log)

        vm.onAction(BackupAction.Export)

        assertNull(vm.state.value?.work)
        assertEquals(0, writes)
    }

    @Test
    fun aLogThatCannotBeReadIsNotExportedAndTriedAgainNextTime() = runTest {
        val sql = database.openHelper.writableDatabase
        sql.execSQL("ALTER TABLE training_log RENAME TO away")
        val vm = viewModel()
        vm.show()
        vm.shown { it.log == LogAccess.FAILED }
        vm.onAction(BackupAction.Export)
        assertNull(vm.state.value?.work)

        sql.execSQL("ALTER TABLE away RENAME TO training_log")
        vm.onAction(BackupAction.Close)
        assertEquals(LogAccess.EMPTY, vm.ready().log)
    }

    /** SPEC 5.2: one question; the day is the one asked about, even after midnight. */
    @Test
    fun asksBeforeReplacing() = runTest {
        history.add(entry(1))
        files.put(Folder.HISTORY, "$NAME.csv", "old".toByteArray())
        val vm = viewModel()
        vm.ready()

        vm.onAction(BackupAction.Export)
        vm.shown { it.replace && it.work == null }
        vm.onAction(BackupAction.Keep)
        assertEquals(false, vm.state.value?.replace)
        assertEquals(0, writes)

        vm.onAction(BackupAction.Export)
        vm.shown { it.replace }
        now = now.plusDays(1)
        repeat(2) { vm.onAction(BackupAction.Replace) }

        assertEquals(BackupMessage.Exported, vm.message())
        assertEquals(2, writes)
        assertTrue(files.exists(Folder.HISTORY, "$NAME.json"))
    }

    @Test
    fun aFailedExportIsReported() = runTest {
        history.add(entry(1))
        failingWrites = true
        val vm = viewModel()
        vm.ready()

        vm.onAction(BackupAction.Export)

        assertEquals(BackupError.EXPORT_FAILED, vm.shown { it.error != null }.error)
        vm.onAction(BackupAction.ChooseFile)
        assertNull(vm.shown { it.step is BackupStep.Files }.error)
        assertNull(vm.message.value)
    }

    /** The export goes on when the sheet is wiped away, and a failure must not be lost. */
    @Test
    fun aFailureOfAHiddenExportOpensTheSheetAgain() = runTest {
        history.add(entry(1))
        failingWrites = true
        writeGate = CompletableDeferred()
        val vm = viewModel()
        val visit = vm.ready().visit
        vm.onAction(BackupAction.Export)
        vm.onAction(BackupAction.Close)
        assertNull(vm.state.value)

        writeGate.complete(Unit)

        val state = vm.shown { it.error != null }
        assertEquals(BackupError.EXPORT_FAILED, state.error)
        assertTrue(state.visit != visit)
    }

    @Test
    fun importsWhatIsNew() = runTest {
        history.add(entry(1))
        files.put(Folder.HISTORY, "$NAME.json", log(3, more = """, "mood": 1"""))
        files.put(Folder.HISTORY, "training-log-2026-12-01.json", log(1))
        files.put(Folder.HISTORY, "other.json", log(1))
        val vm = viewModel()
        vm.ready()

        vm.onAction(BackupAction.ChooseFile)
        val names = vm.step<BackupStep.Files>().names
        assertEquals(listOf("$NAME.json", "training-log-2026-12-01.json"), names)
        vm.onAction(BackupAction.OpenFile("$NAME.json"))
        val preview = vm.preview()
        assertEquals(listOf<Any?>("$NAME.json", 2, 1), listOf(preview.fileName, preview.new, preview.known))
        assertEquals(listOf("schema.unknown_field"), preview.warnings.map { it.code })
        assertEquals(1, stored())

        repeat(2) { vm.onAction(BackupAction.TakeOver) }

        assertEquals(BackupMessage.Imported(2), vm.message())
        vm.closed()
        assertEquals(3, stored())
    }

    /** The log changes before the sheet closes; the numbers must not jump to "0 new" in between. */
    @Test
    fun theNumbersFollowTheLogButNotTheOwnImport() = runTest {
        foreign = log(3)
        val vm = viewModel()
        vm.ready()
        vm.picked(Uri.parse("content://other/copy.json"))
        assertEquals(3, vm.preview().new)

        history.add(entry(1))
        vm.shown { (it.step as BackupStep.Preview).new == 2 }

        val seen = mutableListOf<Int?>()
        val watching = CoroutineScope(Dispatchers.Unconfined).launch {
            vm.state.collect { state -> seen += (state?.step as? BackupStep.Preview)?.new }
        }
        vm.onAction(BackupAction.TakeOver)
        vm.message()
        watching.cancel()
        assertTrue(0 !in seen, "$seen")
    }

    @Test
    fun nothingNewCannotBeTakenOver() = runTest {
        history.add(entry(1))
        foreign = log(1)
        val vm = viewModel()
        vm.picked(Uri.parse("content://other/copy.json"))
        assertEquals(0, vm.preview().new)

        vm.onAction(BackupAction.TakeOver)

        assertNull(vm.state.value?.work)
        assertNull(vm.message.value)
    }

    @Test
    fun aFailedImportIsReported() = runTest {
        foreign = log(2)
        val vm = viewModel()
        vm.picked(Uri.parse("content://other/copy.json"))
        vm.preview()
        database.openHelper.writableDatabase.execSQL("DROP TABLE logged_exercise")

        vm.onAction(BackupAction.TakeOver)

        assertEquals(BackupError.IMPORT_FAILED, vm.shown { it.error != null }.error)
        assertEquals(2, vm.preview().new)
        assertNull(vm.message.value)
    }

    /** A thousand warnings must not hide the one error. */
    @Test
    fun saysWhyAFileIsRefused() = runTest {
        val unknown = List(1100) { "\"x$it\": 1" }.joinToString()
        foreign = """{"format": 1, "kind": "history", "exported_at": "2026-10-22T19:30:00+02:00", $unknown}"""
            .toByteArray()
        val vm = viewModel()
        vm.picked(Uri.parse("content://other/copy.json"))

        val refused = vm.step<BackupStep.Refused>()
        assertEquals("copy.json", refused.fileName)
        assertEquals(listOf("schema.missing_field"), refused.issues.map { it.code })
        assertTrue(refused.issues.all { it.severity == Severity.ERROR })
    }

    @Test
    fun aFileThatCannotBeReadIsReported() = runTest {
        files.put(Folder.HISTORY, "$NAME.json", log(1))
        val vm = viewModel()
        vm.ready()
        vm.onAction(BackupAction.ChooseFile)
        vm.step<BackupStep.Files>()
        files.delete(WriteTarget.HistoryJson(now.toLocalDate()))

        vm.onAction(BackupAction.OpenFile("$NAME.json"))
        assertEquals("file.unreadable", vm.step<BackupStep.Refused>().issues.single().code)

        vm.picked(Uri.parse("content://other/copy.json"))
        assertEquals("copy.json", vm.shown { (it.step as? BackupStep.Refused)?.fileName == "copy.json" }
            .let { (it.step as BackupStep.Refused).fileName })
    }

    @Test
    fun withoutTheFolderAFileCanStillBeChosen() = runTest {
        gone = true
        foreign = log(1)
        val vm = viewModel()
        vm.ready()

        vm.onAction(BackupAction.ChooseFile)
        assertNull(vm.step<BackupStep.Files>().names)

        vm.picked(Uri.parse("content://other/copy.json"))
        assertEquals(1, vm.preview().new)
    }

    /** The system may end the app while its file dialog is open; the answer then comes to a new one. */
    @Test
    fun anAnswerOfTheFileDialogOpensTheSheet() = runTest {
        foreign = log(1)
        val vm = viewModel(open = false)

        vm.picked(Uri.parse("content://other/copy.json"))

        assertEquals(1, vm.preview().new)
        vm.onAction(BackupAction.TakeOver)
        assertEquals(BackupMessage.Imported(1), vm.message())
    }

    /** What is read or listed after the sheet was closed must not open it again. */
    @Test
    fun closingEndsReading() = runTest {
        files.put(Folder.HISTORY, "$NAME.json", log(1))
        val vm = viewModel()
        vm.ready()
        listGate = CompletableDeferred()
        vm.onAction(BackupAction.ChooseFile)
        assertEquals(BackupWork.LISTING, vm.state.value?.work)
        vm.onAction(BackupAction.Close)
        listGate.complete(Unit)
        assertNull(vm.state.value)

        val state = vm.ready()
        assertIs<BackupStep.Menu>(state.step)
        vm.onAction(BackupAction.ChooseFile)
        vm.step<BackupStep.Files>()
        readGate = CompletableDeferred()
        vm.onAction(BackupAction.OpenFile("$NAME.json"))
        assertEquals(BackupWork.READING, vm.state.value?.work)
        vm.onAction(BackupAction.Close)
        readGate.complete(Unit)
        assertNull(vm.state.value)
    }

    @Test
    fun anotherFolderClosesTheSheet() = runTest {
        val vm = viewModel()
        vm.ready()
        vm.open(folder)
        assertNotNull(vm.state.value)

        vm.open(Uri.parse("content://tree/b"))

        assertNull(vm.state.value)
    }
}
