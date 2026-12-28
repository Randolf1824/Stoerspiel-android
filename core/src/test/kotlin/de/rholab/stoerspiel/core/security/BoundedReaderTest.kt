// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Never ends and counts what was taken from it. */
internal class EndlessStream : InputStream() {
    var taken = 0
        private set

    override fun read(): Int = ' '.code.also { taken++ }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        buffer.fill(' '.code.toByte(), offset, offset + length)
        taken += length
        return length
    }
}

/** Delivers one byte per call, as slow sources may. */
internal class TrickleStream(content: ByteArray) : InputStream() {
    private val source = ByteArrayInputStream(content)

    override fun read(): Int = source.read()

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.read(buffer, offset, minOf(length, 1))
}

class BoundedReaderTest {
    private val content = ByteArray(100) { it.toByte() }

    @Test
    fun `returns content up to the limit`() {
        assertContentEquals(content, BoundedReader.read(ByteArrayInputStream(content), 100))
        assertContentEquals(content, BoundedReader.read(ByteArrayInputStream(content), 1000))
        assertContentEquals(ByteArray(0), BoundedReader.read(ByteArrayInputStream(ByteArray(0)), 100))
    }

    @Test
    fun `returns null above the limit`() {
        assertNull(BoundedReader.read(ByteArrayInputStream(content), 99))
    }

    @Test
    fun `stops reading right after the limit`() {
        val stream = EndlessStream()

        assertNull(BoundedReader.read(stream, 100_000))
        assertEquals(100_001, stream.taken)
    }

    @Test
    fun `copes with short reads`() {
        assertContentEquals(content, BoundedReader.read(TrickleStream(content), 100))
        assertNull(BoundedReader.read(TrickleStream(content), 99))
    }
}
