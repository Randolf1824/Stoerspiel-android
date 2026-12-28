// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.security.SafeImporter
import kotlin.random.Random

/** Characters of data per code. TODO(spec): to be calibrated with real devices (SPEC 6.6). */
const val QR_CHUNK_CHARS = 1000

/** The content of the codes of a plan or an exercise (SPEC 6.6); reading them is [QrCollector]. */
object QrCodec {
    /** Ties the parts of one export together. */
    fun randomSet(random: Random = Random): String =
        random.nextInt(0x10000).toString(16).uppercase().padStart(4, '0')

    /**
     * [document] is a bundle or an exercise. `null` if it is too large to be received: over the limit of its kind or
     * in too many codes.
     */
    fun encode(document: Document, set: String, chunkChars: Int = QR_CHUNK_CHARS): List<String>? {
        val json = JsonEmitter.write(document, JsonStyle.COMPACT).toByteArray()
        val kind = if (document is Exercise) DocumentKind.EXERCISE else DocumentKind.BUNDLE
        if (json.size > SafeImporter.maxBytes(kind)) return null
        val chunks = Base45.encode(deflate(json)).chunked(chunkChars)
        if (chunks.size > MAX_PARTS) return null
        return chunks.mapIndexed { index, data -> "$PREFIX${index + 1}/${chunks.size}/$set/$data" }
    }
}
