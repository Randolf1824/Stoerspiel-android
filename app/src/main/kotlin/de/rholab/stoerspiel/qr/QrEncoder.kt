// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.qr

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import de.rholab.stoerspiel.ui.screens.share.QrMatrix

/** The code for one frame, with error correction M; the alphabet of a frame gives the alphanumeric mode. */
fun qrMatrix(frame: String): QrMatrix {
    val modules = Encoder.encode(frame, ErrorCorrectionLevel.M).matrix
    val size = modules.width
    return QrMatrix(size, BooleanArray(size * size) { modules.get(it % size, it / size).toInt() == 1 })
}
