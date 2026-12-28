// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import android.content.ContentResolver
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The real store against a folder on disk. */
@RunWith(AndroidJUnit4::class)
class SafDocumentTreeStoreTest : DocumentTreeStoreContract() {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var provider: FakeDocumentsProvider
    private lateinit var root: File
    override lateinit var store: DocumentTreeStore

    private val resolver: ContentResolver
        get() = ApplicationProvider.getApplicationContext<Context>().contentResolver

    @Before
    fun setUp() {
        root = temporary.newFolder("data")
        provider = FakeDocumentsProvider.install(root)
        store = SafDocumentTreeStore(resolver, FakeDocumentsProvider.treeUri, Dispatchers.Unconfined)
    }

    override fun put(folder: Folder?, name: String, content: ByteArray) {
        val directory = if (folder == null) root else File(root, folder.directory)
        directory.mkdirs()
        File(directory, name).writeBytes(content)
    }

    override fun exists(folder: Folder?, name: String) =
        File(if (folder == null) root else File(root, folder.directory), name).exists()

    private fun tree() = root.walk().filter { it != root }.map { it.relativeTo(root).path }.sorted().toList()

    @Test
    fun createsTheFoldersOnce() = runTest {
        store.ensureFolders()
        store.ensureFolders()

        assertEquals(listOf("exercises", "history", "plans"), tree())
    }

    @Test
    fun leavesNoTemporaryFile() = runTest {
        store.write(WriteTarget.Exercise("x"), "1".toByteArray())
        store.write(WriteTarget.Exercise("x"), "2".toByteArray())

        assertEquals(listOf("exercises", "exercises/x.json"), tree())
    }

    @Test
    fun replacesWhatAnInterruptedWriteLeft() = runTest {
        put(Folder.EXERCISES, "x.json.tmp", "half a fi".toByteArray())

        store.write(WriteTarget.Exercise("x"), "new".toByteArray())

        assertEquals(listOf("exercises", "exercises/x.json"), tree())
        assertContentEquals("new".toByteArray(), File(root, "exercises/x.json").readBytes())
    }

    @Test
    fun overwritesInPlaceIfTheProviderCannotRename() = runTest {
        provider.supportsRename = false
        store.write(WriteTarget.Exercise("x"), "a long first version".toByteArray())
        store.write(WriteTarget.Exercise("x"), "short".toByteArray())

        assertEquals(listOf("exercises", "exercises/x.json"), tree())
        assertContentEquals("short".toByteArray(), File(root, "exercises/x.json").readBytes())
    }

    /**
     * Such a provider is overwritten in place, so an interruption damages the file itself and the temporary file
     * holds the only complete copy.
     */
    @Test
    fun keepsLeftOversIfTheProviderCannotRename() = runTest {
        provider.supportsRename = false
        put(Folder.EXERCISES, "x.json", "half".toByteArray())
        put(Folder.EXERCISES, "x.json.tmp", "complete".toByteArray())
        put(Folder.EXERCISES, "y.json.tmp", "complete".toByteArray())

        store.recoverInterruptedWrites()

        assertEquals(
            listOf("exercises", "exercises/x.json", "exercises/x.json.tmp", "exercises/y.json.tmp"),
            tree(),
        )
    }

    @Test
    fun anExportLeavesNothingElseBehind() = runTest {
        val day = LocalDate.of(2026, 12, 24)
        for (rename in listOf(true, false)) {
            provider.supportsRename = rename
            store.write(WriteTarget.HistoryJson(day), "1".toByteArray())
            store.write(WriteTarget.HistoryCsv(day), "2".toByteArray())

            assertEquals(
                listOf("history", "history/training-log-2026-12-24.csv", "history/training-log-2026-12-24.json"),
                tree(),
            )
        }
    }

    /**
     * The library recovers whenever it likes, while the log is exported through the same store. A file that is still
     * being written must not be taken for a left over one.
     */
    @Test
    fun recoveringWaitsForAWrite() {
        val writing = CountDownLatch(1)
        val goOn = CountDownLatch(1)
        store = SafDocumentTreeStore(resolver, FakeDocumentsProvider.treeUri, Dispatchers.IO)
        provider.beforeWrite = {
            writing.countDown()
            goOn.await(5, TimeUnit.SECONDS)
        }
        runBlocking {
            val write = launch(Dispatchers.IO) {
                store.write(WriteTarget.HistoryCsv(LocalDate.of(2026, 12, 24)), "all of it".toByteArray())
            }
            assertTrue(writing.await(5, TimeUnit.SECONDS))
            val recover = launch(Dispatchers.IO) { store.recoverInterruptedWrites() }
            delay(200)
            assertFalse(recover.isCompleted)
            goOn.countDown()
            write.join()
            recover.join()
        }

        assertEquals("all of it", File(root, "history/training-log-2026-12-24.csv").readText())
        assertEquals(listOf("history", "history/training-log-2026-12-24.csv"), tree())
    }

    /** It runs before the library is read for the first time (SPEC §7). */
    @Test
    fun recoveringListsEveryFolderOnce() = runTest {
        store.ensureFolders()
        provider.childQueries = 0

        store.recoverInterruptedWrites()

        assertEquals(1 + Folder.entries.size, provider.childQueries)
    }

    @Test
    fun doesNotListFolders() = runTest {
        File(root, "exercises/sub.json").mkdirs()

        assertEquals(emptyList(), store.list(Folder.EXERCISES))
    }

    /** SPEC §7 asks for 500 exercises in under a second, so reading must not search the folder again. */
    @Test
    fun readingListedFilesNeedsNoFurtherListing() = runTest {
        repeat(50) { put(Folder.EXERCISES, "e$it.json", "$it".toByteArray()) }

        for (entry in store.list(Folder.EXERCISES)) store.read(entry) { it.readBytes() }

        assertTrue(provider.childQueries <= 3, "${provider.childQueries} folder listings")
    }

    @Test
    fun aFileWhereAFolderBelongsIsAnError() = runTest {
        put(null, "exercises", "not a folder".toByteArray())

        assertFailsWith<IOException> { store.ensureFolders() }
        assertFailsWith<IOException> { store.write(WriteTarget.Exercise("x"), "x".toByteArray()) }

        assertEquals(listOf("exercises"), tree().filter { it.startsWith("exercises") })
    }

    @Test
    fun aVanishedDataFolderIsAnError() = runTest {
        store.ensureFolders()
        assertTrue(root.deleteRecursively())

        assertFailsWith<IOException> { store.list(Folder.EXERCISES) }
        assertFailsWith<IOException> { store.write(WriteTarget.Schedule, "x".toByteArray()) }
        assertFailsWith<IOException> { store.recoverInterruptedWrites() }
    }
}
