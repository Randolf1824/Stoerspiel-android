// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.Issue

/** What scanning one more part did. */
sealed interface Addition {
    val collector: QrCollector

    data class Added(override val collector: QrCollector) : Addition

    data class Duplicate(override val collector: QrCollector) : Addition

    /** Belongs to another export and is ignored. */
    data class OtherSet(override val collector: QrCollector) : Addition
}

/**
 * The parts of one export, in any order (SPEC 6.6). Immutable; the first part decides which export it is.
 */
data class QrCollector(
    val set: String? = null,
    val total: Int = 0,
    private val parts: Map<Int, String> = emptyMap(),
) {
    val count: Int get() = parts.size
    val complete: Boolean get() = total > 0 && parts.size == total

    fun add(part: QrPart): Addition = when {
        set != null && (part.set != set || part.total != total) -> Addition.OtherSet(this)
        part.index in parts -> Addition.Duplicate(this)
        else -> Addition.Added(QrCollector(part.set, part.total, parts + (part.index to part.data)))
    }

    /**
     * The bundle or exercise of the complete transfer. It takes the same way in as every other data from outside.
     *
     * @throws IllegalStateException if parts are missing
     */
    fun read(): ImportResult {
        check(complete) { "parts are missing" }
        val data = Base45.decode((1..total).joinToString("") { parts.getValue(it) }) ?: return corrupt()
        val limit = SafeImporter.maxBytes(DocumentKind.BUNDLE)
        return when (val inflated = inflate(data, limit)) {
            Inflated.Corrupt -> corrupt()
            Inflated.TooLarge -> rejected(Issue("security.too_large", args = mapOf("limit" to "$limit")))
            is Inflated.Data -> SafeImporter.readShared(inflated.bytes.inputStream())
        }
    }

    private fun corrupt() = rejected(Issue("share.corrupt"))

    private fun rejected(issue: Issue) = ImportResult.Rejected(listOf(issue))
}
