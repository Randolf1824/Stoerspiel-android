// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.qr

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A camera frame as CameraX delivers it: only the brightness, with rows that may be longer than the picture. */
class QrDecoderTest {
    private val text = "TT1/1/1/0A9F/HELLO WORLD"

    private fun frame(stride: Int, width: Int, height: Int): ByteArray {
        val code = qrMatrix(text)
        val scale = 6
        val left = (width - code.size * scale) / 2
        val top = (height - code.size * scale) / 2
        return ByteArray(stride * height) { i ->
            val x = i % stride - left
            val y = i / stride - top
            val inside = x >= 0 && y >= 0 && x < code.size * scale && y < code.size * scale
            when {
                i % stride >= width -> 0
                inside && code[x / scale, y / scale] -> 20
                else -> -30
            }
        }
    }

    @Test
    fun readsACodeFromAFrameWithPaddedRows() {
        assertEquals(text, decodeQr(frame(stride = 352, width = 320, height = 240), 352, 320, 240))
    }

    @Test
    fun aFrameWithoutACodeGivesNothing() {
        assertNull(decodeQr(ByteArray(320 * 240) { -1 }, 320, 320, 240))
    }
}
