// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import java.io.ByteArrayOutputStream

/** RFC 9285: the alphabet of the alphanumeric mode of QR codes. */
object Base45 {
    const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"
    private const val BASE = 45

    fun encode(bytes: ByteArray): String = buildString {
        for (start in bytes.indices step 2) {
            val pair = start + 1 < bytes.size
            var value = bytes[start].toInt() and 0xFF
            if (pair) value = value * 256 + (bytes[start + 1].toInt() and 0xFF)
            repeat(if (pair) 3 else 2) {
                append(ALPHABET[value % BASE])
                value /= BASE
            }
        }
    }

    /** `null` if [text] is not Base45. */
    fun decode(text: String): ByteArray? {
        if (text.length % 3 == 1) return null
        val bytes = ByteArrayOutputStream()
        for (group in text.chunked(3)) {
            var value = 0
            for (char in group.reversed()) {
                val digit = ALPHABET.indexOf(char)
                if (digit < 0) return null
                value = value * BASE + digit
            }
            if (value > (if (group.length == 3) 0xFFFF else 0xFF)) return null
            if (group.length == 3) bytes.write(value / 256)
            bytes.write(value % 256)
        }
        return bytes.toByteArray()
    }
}
