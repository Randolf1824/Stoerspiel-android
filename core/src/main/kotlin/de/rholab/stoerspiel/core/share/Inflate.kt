// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

private const val CHUNK = 8 * 1024

internal sealed interface Inflated {
    class Data(val bytes: ByteArray) : Inflated

    data object TooLarge : Inflated

    data object Corrupt : Inflated
}

/** Raw DEFLATE (RFC 1951) that stops at once when more than [maxBytes] come out (SPEC 4.9, "zip bombs"). */
internal fun inflate(data: ByteArray, maxBytes: Int): Inflated {
    val inflater = Inflater(true)
    try {
        // Without a zlib header the inflater may ask for one byte more than the stream has.
        inflater.setInput(data + 0)
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK)
        while (!inflater.finished()) {
            val count = inflater.inflate(buffer)
            // Nothing comes out and the stream is not at its end: it is cut off.
            if (count == 0 && !inflater.finished()) return Inflated.Corrupt
            if (result.size() + count > maxBytes) return Inflated.TooLarge
            result.write(buffer, 0, count)
        }
        // Only the added byte may be left.
        return if (inflater.remaining > 1) Inflated.Corrupt else Inflated.Data(result.toByteArray())
    } catch (e: DataFormatException) {
        return Inflated.Corrupt
    } finally {
        inflater.end()
    }
}

/** Raw DEFLATE at the highest level. */
internal fun deflate(data: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
    try {
        deflater.setInput(data)
        deflater.finish()
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK)
        while (!deflater.finished()) result.write(buffer, 0, deflater.deflate(buffer))
        return result.toByteArray()
    } finally {
        deflater.end()
    }
}
