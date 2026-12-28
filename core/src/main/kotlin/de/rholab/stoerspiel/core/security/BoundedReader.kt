// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads a source without ever taking more than one byte beyond the limit (SPEC 4.9, step 1). */
internal object BoundedReader {
    private const val CHUNK = 8 * 1024

    /** The whole content, or `null` if it is larger than [maxBytes]. */
    fun read(input: InputStream, maxBytes: Int): ByteArray? {
        val content = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK)
        while (content.size() <= maxBytes) {
            // InputStream.readNBytes does not exist on Android 8.
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes + 1 - content.size()))
            if (count < 0) return content.toByteArray()
            content.write(buffer, 0, count)
        }
        return null
    }
}
