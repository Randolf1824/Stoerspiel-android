// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.data.importing.ImportSession
import de.rholab.stoerspiel.data.importing.ImportSource
import de.rholab.stoerspiel.data.importing.Incoming
import de.rholab.stoerspiel.ui.screens.scan.ScanNotice
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SPEC 6.6, "Multi-QR-Scan". */
@RunWith(AndroidJUnit4::class)
class ScanViewModelTest {
    private val session = ImportSession()
    private val model = ScanViewModel(session)
    private val qr = File(System.getProperty("testdata.dir"), "qr")

    private fun frames(name: String) = File(qr, name).readLines()

    @Test
    fun collectsThePartsAndHandsTheBundleOver() {
        val frames = frames("several-parts.qr")

        model.onCode(frames[1])
        assertEquals(setOf(1), model.state.value.received)
        assertEquals(frames.size, model.state.value.total)
        model.onCode(frames[1])
        assertEquals(setOf(1), model.state.value.received)
        assertNull(session.state.value)

        frames.forEach(model::onCode)

        val incoming = assertIs<Incoming.Documents>(session.state.value)
        assertEquals(ImportSource.Qr(frames.size), incoming.source)
        assertEquals("abend", incoming.plans.single().id)
        assertTrue(model.state.value.done)
    }

    @Test
    fun saysWhatIsNotOneOfOurParts() {
        model.onCode("https://example.org")
        assertEquals(ScanNotice.NOT_A_CODE, model.state.value.notice)

        model.onCode("TT1/1/17/AAAA/BB8")
        assertEquals(ScanNotice.BROKEN, model.state.value.notice)

        model.onCode("TT1/1/2/AAAA/BB8")
        assertNull(model.state.value.notice)
        model.onCode("TT1/2/2/BBBB/BB8")
        assertEquals(ScanNotice.OTHER_PLAN, model.state.value.notice)

        model.onAction(de.rholab.stoerspiel.ui.screens.scan.ScanAction.Restart)
        assertEquals(0, model.state.value.total)
    }

    @Test
    fun aBrokenTransferIsReportedByThePreview() {
        model.onCode(frames("malicious/not-deflate.qr").single())

        val incoming = assertIs<Incoming.Refused>(session.state.value)
        assertEquals(listOf("share.corrupt"), incoming.issues.map { it.code })
    }

    /** Once complete, more sightings of the same code change nothing. */
    @Test
    fun onlyOneImportPerScan() {
        val frame = frames("single-part.qr").single()
        model.onCode(frame)
        session.clear()
        model.onCode(frame)

        assertNull(session.state.value)
    }
}
