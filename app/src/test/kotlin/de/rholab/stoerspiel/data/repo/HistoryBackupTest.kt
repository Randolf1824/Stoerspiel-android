// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.importing.readHistory
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val JSON = "training-log-2026-12-24.json"
private const val CSV = "training-log-2026-12-24.csv"

/** Export and import of the training log (SPEC 4.9, 5.2). */
@RunWith(AndroidJUnit4::class)
class HistoryBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = HistoryDatabase.open(context)
    private val repository = HistoryRepository(database.history())
    private val files = InMemoryDocumentTreeStore()

    /** Numbers of the writes that fail, counted from 1. */
    private var failing = emptySet<Int>()
    private var writes = 0

    /** Whether a failing write has already taken the old file away. */
    private var removesOnFailure = false
    private var beforeFind: () -> Unit = {}
    private val store = object : DocumentTreeStore by files {
        override suspend fun write(target: WriteTarget, content: ByteArray) {
            if (++writes in failing) {
                if (removesOnFailure) files.delete(target)
                throw IOException("full")
            }
            files.write(target, content)
        }

        override suspend fun find(target: WriteTarget): FileEntry? {
            beforeFind()
            return files.find(target)
        }
    }

    private val now = OffsetDateTime.parse("2026-12-24T19:30:00+01:00")
    private val old = "old".toByteArray()

    @After
    fun tearDown() = database.close()

    private fun entry(number: Int, note: String? = null) = HistoryEntry(
        "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0'),
        assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00")),
        "basics",
        "Basics",
        Duration(60),
        aborted = false,
        listOf(HistoryExercise("a", "A", Duration(60), skipped = false)),
        partner = null,
        note = note,
    )

    private suspend fun export(overwrite: Boolean = false, date: LocalDate = now.toLocalDate()) =
        repository.export(store, date, now, overwrite)

    private suspend fun content(target: WriteTarget): ByteArray? =
        files.find(target)?.let { files.read(it, InputStream::readBytes) }

    private suspend fun json() = content(WriteTarget.HistoryJson(now.toLocalDate()))

    private suspend fun csv() = content(WriteTarget.HistoryCsv(now.toLocalDate()))

    private suspend fun removeFiles() {
        files.delete(WriteTarget.HistoryJson(now.toLocalDate()))
        files.delete(WriteTarget.HistoryCsv(now.toLocalDate()))
    }

    @Test
    fun writesBothFiles() = runTest {
        repository.import(listOf(entry(1), entry(2)))

        assertEquals(ExportOutcome.DONE, export())

        val read = SafeImporter.read(assertNotNull(json()).inputStream(), DocumentKind.HISTORY)
        val history = assertIs<History>(assertIs<ImportResult.Accepted>(read).document)
        assertEquals(setOf(entry(1), entry(2)), history.entries.toSet())
        assertEquals("2026-12-24T19:30:00+01:00", history.exportedAt.format())
        assertEquals(3, assertNotNull(csv()).decodeToString().trim().lines().size)
    }

    /** One question for both files (SPEC 5.2). */
    @Test
    fun asksIfOneOfTheFilesExists() = runTest {
        repository.add(entry(1))
        for (name in listOf(JSON, CSV)) {
            removeFiles()
            files.put(Folder.HISTORY, name, old)

            assertEquals(ExportOutcome.EXISTS, export())

            assertEquals(0, writes)
            assertContentEquals(old, if (name == JSON) json() else csv())
        }

        assertEquals(ExportOutcome.DONE, export(overwrite = true))
        assertTrue(json()!!.size > old.size && csv()!!.size > old.size)
    }

    /** Syncthing can bring a file at any time. */
    @Test
    fun aFileThatAppearsMeanwhileIsNotReplaced() = runTest {
        repository.add(entry(1))
        var calls = 0
        beforeFind = { if (++calls == 3) files.put(Folder.HISTORY, JSON, old) }

        assertEquals(ExportOutcome.EXISTS, export())

        assertContentEquals(old, json())
        assertNull(csv())
    }

    /** The user agreed to a certain day, even if it is past midnight by now. */
    @Test
    fun theDayOfTheFilesIsThatOfTheQuestion() = runTest {
        repository.add(entry(1))

        assertEquals(ExportOutcome.DONE, export(date = LocalDate.of(2026, 12, 23)))

        assertTrue(files.exists(Folder.HISTORY, "training-log-2026-12-23.json"))
        assertNull(json())
    }

    @Test
    fun aFailureLeavesTheFolderAsItWas() = runTest {
        repository.add(entry(1))
        for (removes in listOf(false, true)) {
            for (at in 1..2) {
                for (existing in listOf(emptyList(), listOf(JSON), listOf(CSV), listOf(JSON, CSV))) {
                    val case = "write $at, removes $removes, $existing"
                    removeFiles()
                    existing.forEach { files.put(Folder.HISTORY, it, old) }
                    writes = 0
                    failing = setOf(at)
                    removesOnFailure = removes

                    assertEquals(ExportOutcome.FAILED, export(overwrite = true), case)

                    assertEquals(existing, listOf(JSON, CSV).filter { files.exists(Folder.HISTORY, it) }, case)
                    for (content in listOfNotNull(json(), csv())) assertContentEquals(old, content, case)
                }
            }
        }
    }

    /** On a full disk every write fails, but the old files are still there: that is not half a result. */
    @Test
    fun whatIsStillThereNeedsNoRestoring() = runTest {
        repository.add(entry(1))
        files.put(Folder.HISTORY, JSON, old)
        failing = (1..10).toSet()

        assertEquals(ExportOutcome.FAILED, export(overwrite = true))

        assertContentEquals(old, json())
    }

    @Test
    fun saysSoIfTheOldFilesCannotBeRestored() = runTest {
        repository.add(entry(1))
        files.put(Folder.HISTORY, JSON, old)
        failing = (2..10).toSet()

        assertEquals(ExportOutcome.FAILED_PARTLY, export(overwrite = true))
    }

    @Test
    fun anUnusableFolderChangesNothing() = runTest {
        repository.add(entry(1))
        beforeFind = { throw IOException("gone") }

        assertEquals(ExportOutcome.FAILED, export())
        assertEquals(0, writes)
    }

    /** Such a file is none of the app's (SPEC 5.2). Not every provider says how large a file is. */
    @Test
    fun aHugeFileInTheWayIsLeftAlone() = runTest {
        repository.add(entry(1))
        val huge = ByteArray(16 * 1024 * 1024 + 1)
        files.put(Folder.HISTORY, CSV, huge)
        val silent = object : DocumentTreeStore by store {
            override suspend fun find(target: WriteTarget) = store.find(target)?.copy(size = 0)
        }

        for (provider in listOf(store, silent)) {
            val outcome = repository.export(provider, now.toLocalDate(), now, overwrite = true)

            assertEquals(ExportOutcome.FAILED, outcome)
            assertEquals(0, writes)
            assertNull(json())
        }

        // The limit itself is still allowed.
        files.put(Folder.HISTORY, CSV, ByteArray(16 * 1024 * 1024))
        assertEquals(ExportOutcome.DONE, repository.export(silent, now.toLocalDate(), now, overwrite = true))
    }

    @Test
    fun nothingIsWrittenWithoutTrainings() = runTest {
        assertEquals(ExportOutcome.EMPTY, export())
        assertEquals(0, writes)
    }

    @Test
    fun nothingIsWrittenIfTheLogCannotBeRead() = runTest {
        repository.add(entry(1))
        database.openHelper.writableDatabase.execSQL("DROP TABLE training_log")

        assertEquals(ExportOutcome.LOG_FAILED, export())
        assertEquals(0, writes)
    }

    @Test
    fun saysWhyTheLogCannotBeExported() = runTest {
        repository.import(List(1400) { entry(it, note = "ü".repeat(2000)) })
        assertEquals(ExportOutcome.TOO_LARGE, export())

        repository.import(listOf(entry(2000, note = Char(1).toString())))
        database.openHelper.writableDatabase.execSQL("DELETE FROM training_log WHERE uuid NOT LIKE '%2000'")
        assertEquals(ExportOutcome.REFUSED, export())

        // A clock that is far off.
        assertEquals(
            ExportOutcome.REFUSED,
            repository.export(store, LocalDate.of(12_000, 1, 1), now.withYear(12_000), overwrite = false),
        )
        assertEquals(0, writes)
    }

    @Test
    fun listsWhatCanBeImportedNewestFirst() = runTest {
        for (name in listOf("training-log-2026-01-02.json", JSON, CSV, "x.json", "training-log-2026-12-24 (1).json")) {
            files.put(Folder.HISTORY, name, old)
        }

        assertEquals(listOf(JSON, "training-log-2026-01-02.json"), importableFiles(store).map { it.name })
    }

    @Test
    fun knowsWhichTrainingsAreThere() = runTest {
        assertEquals(emptySet(), repository.uuids.first())

        repository.import(listOf(entry(1), entry(2)))
        assertEquals(setOf(entry(1).uuid, entry(2).uuid), repository.uuids.first())

        database.openHelper.writableDatabase.execSQL("DROP TABLE training_log")
        assertNull(repository.uuids.first())
    }

    private suspend fun open(bytes: ByteArray, uri: String = "content://other/log.json"): ImportResult? {
        val target = Uri.parse(uri)
        shadowOf(context.contentResolver).registerInputStream(target, bytes.inputStream())
        return readHistory(context.contentResolver, target, Dispatchers.Unconfined).result
    }

    /** The other way in, for example for a conflict copy of Syncthing. It takes nothing but a training log. */
    @Test
    fun readsAChosenFile() = runTest {
        repository.add(entry(1))
        export()
        val bytes = assertNotNull(json())

        assertIs<History>(assertIs<ImportResult.Accepted>(open(bytes)).document)
        val plan = """{"format": 1, "kind": "plan"}""".toByteArray()
        assertEquals("schema.wrong_kind", assertIs<ImportResult.Rejected>(open(plan)).issues.single().code)
        assertNull(open(bytes, "file:///data/data/x/files/a.json"))
    }
}
