// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.security

import de.rholab.stoerspiel.core.json.JsonNode
import de.rholab.stoerspiel.core.json.JsonObject
import de.rholab.stoerspiel.core.json.JsonParser
import de.rholab.stoerspiel.core.json.JsonResult
import de.rholab.stoerspiel.core.json.JsonString
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.core.validation.Validator
import java.io.InputStream

private const val KIB = 1024

sealed interface ImportResult {
    /** Only [document] may be kept, written by `JsonEmitter`; the bytes that were read are never stored. */
    data class Accepted(val document: Document, val warnings: List<Issue>) : ImportResult

    /** Nothing may be taken over. [issues] holds at least one error. */
    data class Rejected(val issues: List<Issue>) : ImportResult
}

/**
 * The only way in for data from outside: files, shared content, QR codes, the starter set and the data folder
 * (SPEC 4.9). A document is accepted as a whole or not at all.
 */
object SafeImporter {
    fun maxBytes(kind: DocumentKind): Int = when (kind) {
        DocumentKind.EXERCISE, DocumentKind.PLAN -> 64 * KIB
        DocumentKind.SCHEDULE -> 4 * KIB
        DocumentKind.BUNDLE -> 512 * KIB
        DocumentKind.HISTORY -> 5 * KIB * KIB
    }

    /**
     * @param kind what the source of the data requires
     * @param fileName name of an exercise or plan file in the data folder, which has to match the id
     * @throws java.io.IOException if [input] cannot be read; closing it is the caller's job
     */
    fun read(input: InputStream, kind: DocumentKind, fileName: String? = null): ImportResult {
        val bytes = BoundedReader.read(input, maxBytes(kind)) ?: return tooLarge(kind)
        return when (val parsed = JsonParser.parse(bytes)) {
            is JsonResult.Ok -> validate(parsed.root, kind, fileName)
            is JsonResult.Failed -> rejected(parsed.issue)
        }
    }

    /**
     * For QR codes and shared files (SPEC 4.9): a bundle or one exercise, told apart by `kind`. Anything else is
     * judged as a bundle.
     *
     * @throws java.io.IOException if [input] cannot be read; closing it is the caller's job
     */
    fun readShared(input: InputStream): ImportResult {
        val bytes = BoundedReader.read(input, maxBytes(DocumentKind.BUNDLE)) ?: return tooLarge(DocumentKind.BUNDLE)
        val root = when (val parsed = JsonParser.parse(bytes)) {
            is JsonResult.Ok -> parsed.root
            is JsonResult.Failed -> return rejected(parsed.issue)
        }
        val named = ((root as? JsonObject)?.get("kind") as? JsonString)?.value
        val kind = if (named == "exercise") DocumentKind.EXERCISE else DocumentKind.BUNDLE
        return if (bytes.size > maxBytes(kind)) tooLarge(kind) else validate(root, kind, fileName = null)
    }

    private fun validate(root: JsonNode, kind: DocumentKind, fileName: String?): ImportResult {
        val result = Validator.validate(root, kind, fileName)
        val document = result.document ?: return ImportResult.Rejected(result.issues)
        return ImportResult.Accepted(document, result.issues.filter { it.severity == Severity.WARNING })
    }

    private fun tooLarge(kind: DocumentKind) =
        rejected(Issue("security.too_large", args = mapOf("limit" to "${maxBytes(kind)}")))

    private fun rejected(issue: Issue) = ImportResult.Rejected(listOf(issue))
}
