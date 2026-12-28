// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.importing

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** SPEC 4.9 and 6.6, a plan as a file. */
@RunWith(AndroidJUnit4::class)
class FileImportTest {
    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private val session = ImportSession()

    private suspend fun open(bytes: ByteArray, uri: String = "content://other/plan.json"): Incoming {
        val target = Uri.parse(uri)
        shadowOf(resolver).registerInputStream(target, bytes.inputStream())
        session.offerFile(resolver, target, Dispatchers.Unconfined)
        return session.state.value!!
    }

    private fun codes(incoming: Incoming) = assertIs<Incoming.Refused>(incoming).issues.map { it.code }

    @Test
    fun aBundleIsOffered() = runTest {
        val bundle = File(System.getProperty("testdata.dir"), "qr/single-part.json").readBytes()
        val incoming = assertIs<Incoming.Documents>(open(bundle))

        assertEquals("abend", incoming.plans.single().id)
    }

    @Test
    fun aSingleExerciseIsOffered() = runTest {
        val exercise = File(System.getProperty("testdata.dir"), "qr/exercise.json").readBytes()
        val incoming = assertIs<Incoming.Documents>(open(exercise))

        assertEquals("vorhand-konter", incoming.exercises.single().id)
        assertEquals(0, incoming.plans.size)
    }

    @Test
    fun anythingElseIsRefused() = runTest {
        assertEquals(listOf("json.syntax"), codes(open("hello".toByteArray())))
        assertEquals(listOf("security.too_large"), codes(open(ByteArray(512 * 1024 + 1) { ' '.code.toByte() })))
    }

    /** The log has its own way in (SPEC 5.2). */
    @Test
    fun aTrainingLogIsRefused() = runTest {
        val log = """{"format": 1, "kind": "history", "exported_at": "2026-10-22T19:30:00+02:00", "entries": []}"""

        assertEquals(listOf("schema.wrong_kind"), codes(open(log.toByteArray())))
    }

    /** Such a URI could name a file of the app itself. */
    @Test
    fun onlyContentUrisAreRead() = runTest {
        assertEquals(listOf(UNREADABLE), codes(open("{}".toByteArray(), "file:///data/data/x/files/a.json")))
    }
}
