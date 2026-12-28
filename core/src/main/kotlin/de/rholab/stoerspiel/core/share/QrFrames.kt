// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

/** Version 1 of the format (SPEC 6.6): `TT1/<index>/<total>/<set>/<data>`. */
internal const val PREFIX = "TT1/"
const val MAX_PARTS = 16

// No QR code holds more alphanumeric characters.
private const val MAX_FRAME = 4296

private val NUMBER = Regex("[1-9][0-9]?")
private val SET = Regex("[0-9A-F]{4}")

/** One part of a transfer; [index] counts from 1. */
data class QrPart(val index: Int, val total: Int, val set: String, val data: String)

sealed interface Frame {
    /** A link, a WLAN, anything else; it is never opened or acted upon (SPEC 4.9). */
    data object NotATrainingCode : Frame

    /** Looks like one of ours but is broken; the part is thrown away. */
    data object Invalid : Frame

    data class Part(val part: QrPart) : Frame
}

/** What the content of one scanned code is. */
fun readFrame(text: String): Frame {
    if (!text.startsWith(PREFIX)) return Frame.NotATrainingCode
    if (text.length > MAX_FRAME) return Frame.Invalid
    // The data may hold slashes itself.
    val fields = text.removePrefix(PREFIX).split('/', limit = 4)
    if (fields.size != 4) return Frame.Invalid
    val (index, total, set, data) = fields
    if (!NUMBER.matches(index) || !NUMBER.matches(total) || !SET.matches(set)) return Frame.Invalid
    if (total.toInt() > MAX_PARTS || index.toInt() > total.toInt()) return Frame.Invalid
    // A part on its own need not be whole Base45: the split does not care about its groups.
    if (data.isEmpty() || data.any { it !in Base45.ALPHABET }) return Frame.Invalid
    return Frame.Part(QrPart(index.toInt(), total.toInt(), set, data))
}
