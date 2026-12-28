// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Base45Test {
    /** The examples of RFC 9285. */
    @Test
    fun theExamplesOfTheRfc() {
        for ((plain, coded) in listOf(
            "AB" to "BB8",
            "Hello!!" to "%69 VD92EX0",
            "base-45" to "UJCLQE7W581",
            "ietf!" to "QED8WEX0",
            "" to "",
        )) {
            assertEquals(coded, Base45.encode(plain.toByteArray()))
            assertContentEquals(plain.toByteArray(), Base45.decode(coded))
        }
    }

    @Test
    fun everyByteComesBack() {
        val bytes = ByteArray(513) { it.toByte() }
        assertContentEquals(bytes, Base45.decode(Base45.encode(bytes)))
    }

    /** A wrong length, a foreign character, or a value that does not fit into the bytes. */
    @Test
    fun whatIsNoBase45IsRefused() {
        for (text in listOf("A", "AAAA", "bb8", "BB8_", ":::", "::")) assertNull(Base45.decode(text), text)
    }
}
