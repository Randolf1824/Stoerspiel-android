// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import de.rholab.stoerspiel.core.importing.ImportMerge
import de.rholab.stoerspiel.core.importing.Merge
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.ImportType
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.InMemoryDocumentTreeStore
import de.rholab.stoerspiel.data.storage.WriteTarget
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SPEC 4.9, step 6: a bundle is taken over as a whole or not at all. */
class LibraryImportTest {
    private val files = InMemoryDocumentTreeStore()

    /** Fails on the write with this number, counted from 1. */
    private var failAt = 0
    private var writes = 0
    private val store = object : DocumentTreeStore by files {
        override suspend fun write(target: WriteTarget, content: ByteArray) {
            if (++writes == failAt) throw IOException("full")
            files.write(target, content)
        }
    }
    private val repository = LibraryRepository(store)

    private fun exercise(id: String, name: String = id) = Exercise(id, name, Category.WARMUP, Duration(60))

    private val plan = Plan("p", "P", listOf(PlanEntry("a"), PlanEntry("b")))
    private val incoming = listOf(exercise("a"), exercise("b"))

    // Not the way the app writes it, so that restoring can be told from writing anew.
    private val old = """{"format":1,"kind":"exercise","id":"a","name":"Old","category":"warmup","duration":"2m"}"""
        .toByteArray()

    private suspend fun preview(choices: Map<ItemKey, Resolution> = emptyMap()): Merge {
        repository.refresh()
        val library = (repository.state.value as LibraryState.Loaded).library
        return ImportMerge.of(incoming, listOf(plan), library.localFiles(), choices)
    }

    private val overwrite = mapOf(ItemKey(ImportType.EXERCISE, "a") to Resolution.OVERWRITE)

    private suspend fun import(expected: Merge, choices: Map<ItemKey, Resolution> = emptyMap()) =
        repository.import(incoming, listOf(plan), choices, true, expected)

    private suspend fun content(folder: Folder, name: String): ByteArray? =
        files.list(folder).firstOrNull { it.name == name }?.let { files.read(it) { s -> s.readBytes() } }

    @Test
    fun writesEverything() = runTest {
        assertEquals(ImportOutcome.DONE, import(preview()))

        assertTrue(files.exists(Folder.EXERCISES, "a.json"))
        assertTrue(files.exists(Folder.EXERCISES, "b.json"))
        assertTrue(files.exists(Folder.PLANS, "p.json"))
    }

    @Test
    fun aFailureLeavesTheFolderAsItWas() = runTest {
        files.put(Folder.EXERCISES, "a.json", old)
        // The exercise that is overwritten, the new one, then the plan.
        for (step in 1..3) {
            writes = 0
            failAt = step
            val expected = preview(overwrite)

            assertEquals(ImportOutcome.FAILED, import(expected, overwrite), "write $step")
            assertContentEquals(old, content(Folder.EXERCISES, "a.json"), "write $step")
            assertFalse(files.exists(Folder.EXERCISES, "b.json"), "write $step")
            assertFalse(files.exists(Folder.PLANS, "p.json"), "write $step")
        }
    }

    /** What the user agreed to must still be what happens. */
    @Test
    fun aFolderThatChangedSinceThePreviewIsAskedAboutAgain() = runTest {
        val expected = preview()
        files.put(Folder.EXERCISES, "a.json", old)

        assertEquals(ImportOutcome.CHANGED, import(expected))
        assertContentEquals(old, content(Folder.EXERCISES, "a.json"))
        assertEquals(0, writes)
    }

    @Test
    fun aFileTheAppCannotReadStaysAsItIs() = runTest {
        files.put(Folder.EXERCISES, "A.json", "broken".toByteArray())
        val expected = preview(overwrite)

        assertEquals(ImportOutcome.DONE, import(expected, overwrite))
        assertContentEquals("broken".toByteArray(), content(Folder.EXERCISES, "A.json"))
        assertTrue(files.exists(Folder.EXERCISES, "a-2.json"))
    }
}
