// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.qr

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

private val HINTS = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")

/**
 * The content of the QR code in the brightness plane of a camera picture; `null` if there is none.
 *
 * @param rowStride the bytes from one row to the next, at least [width]
 */
fun decodeQr(luminance: ByteArray, rowStride: Int, width: Int, height: Int): String? = try {
    val source = PlanarYUVLuminanceSource(luminance, rowStride, height, 0, 0, width, height, false)
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), HINTS).text
} catch (_: ReaderException) {
    null
}
