// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import de.rholab.stoerspiel.core.share.QR_CHUNK_CHARS
import de.rholab.stoerspiel.ui.screens.share.QrMatrix
import org.junit.Test
import kotlin.test.assertEquals

/** What is drawn is read back by the library that scans it (SPEC 6.6). */
class QrEncoderTest {
    private fun read(code: QrMatrix): com.google.zxing.Result {
        val scale = 4
        val side = (code.size + 8) * scale
        val pixels = IntArray(side * side) { i ->
            val x = i % side / scale - 4
            val y = i / side / scale - 4
            val dark = x in 0 until code.size && y in 0 until code.size && code[x, y]
            if (dark) 0xFF000000.toInt() else -1
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))
        return QRCodeReader().decode(bitmap, mapOf(DecodeHintType.PURE_BARCODE to true))
    }

    @Test
    fun aFullFrameCanBeReadBack() {
        val frame = "TT1/16/16/0A9F/" + "AB $%*+-./:42".repeat(100).take(QR_CHUNK_CHARS)
        val result = read(qrMatrix(frame))

        assertEquals(frame, result.text)
        assertEquals(BarcodeFormat.QR_CODE, result.barcodeFormat)
        assertEquals("M", result.resultMetadata[com.google.zxing.ResultMetadataType.ERROR_CORRECTION_LEVEL])
    }
}
