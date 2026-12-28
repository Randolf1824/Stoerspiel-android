// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.undo

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC 6.1: only the last deletion can be taken back, and once. */
@OptIn(ExperimentalCoroutinesApi::class)
class UndoSessionTest {
    private val session = UndoSession(TestScope(UnconfinedTestDispatcher()))
    private var restored = 0

    private fun deleted(name: String, succeeds: Boolean = true) = Undo(name) {
        restored++
        succeeds
    }

    @Test
    fun aLaterDeletionReplacesTheOffer() {
        val first = deleted("first")
        val second = deleted("second")
        session.offer(first)
        session.offer(second)

        session.take(first)
        session.expired(first)

        assertEquals(second, session.offer.value)
        assertEquals(0, restored)
    }

    @Test
    fun itCanBeTakenOnce() {
        val undo = deleted("a")
        session.offer(undo)

        session.take(undo)
        session.take(undo)

        assertEquals(1, restored)
        assertNull(session.offer.value)
        assertNull(session.failed.value)
    }

    @Test
    fun whatCannotBeRestoredIsSaid() {
        val undo = deleted("a", succeeds = false)
        session.offer(undo)

        session.take(undo)

        assertEquals("a", session.failed.value)
        session.failureSeen()
        assertNull(session.failed.value)
    }
}
