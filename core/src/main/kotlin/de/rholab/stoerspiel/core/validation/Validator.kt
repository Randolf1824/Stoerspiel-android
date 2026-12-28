// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.json.JsonInt
import de.rholab.stoerspiel.core.json.JsonNode
import de.rholab.stoerspiel.core.json.JsonObject
import de.rholab.stoerspiel.core.json.JsonString
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind

private const val FORMAT = 1

/** [document] is `null` exactly if [issues] contains an error. */
internal data class ValidationResult(val document: Document?, val issues: List<Issue>)

/** Checks a parsed document against SPEC 4 and 5.3 and builds the model. */
internal object Validator {
    /**
     * @param expected the kind that the source of the data requires (SPEC 4.9)
     * @param fileName name of an exercise or plan file in the data folder, which has to match the id
     */
    fun validate(root: JsonNode, expected: DocumentKind, fileName: String? = null): ValidationResult {
        val issues = Issues()
        val document = document(root, expected, fileName, issues)
        return ValidationResult(document.takeUnless { issues.hasErrors }, issues.all)
    }

    private fun document(root: JsonNode, expected: DocumentKind, fileName: String?, issues: Issues): Document? {
        if (root !is JsonObject) {
            issues.error("json.root_not_object", "", root)
            return null
        }
        val fields = Fields(root, "", issues)
        if (!fields.header(expected)) return null
        return when (expected) {
            DocumentKind.EXERCISE -> fields.exercise(fileName)
            DocumentKind.PLAN -> fields.plan(fileName).plan
            DocumentKind.BUNDLE -> fields.bundle()
            DocumentKind.SCHEDULE -> fields.schedule()
            DocumentKind.HISTORY -> fields.history()
        }
    }

    /** `format` and `kind` decide which schema applies, so the first problem here ends the validation. */
    private fun Fields.header(expected: DocumentKind): Boolean {
        val format = required("format") ?: return false
        val version = format.node as? JsonInt
        if (version == null) {
            format.error("schema.wrong_type", "expected" to "integer")
            return false
        }
        if (version.value != FORMAT) {
            format.error("schema.unsupported_format", "found" to "${version.value}")
            return false
        }
        val kind = required("kind") ?: return false
        val name = kind.node as? JsonString
        if (name == null) {
            kind.error("schema.wrong_type", "expected" to "string")
            return false
        }
        if (name.value != expected.id) {
            kind.error("schema.wrong_kind", "expected" to expected.id, "found" to name.value)
            return false
        }
        return true
    }
}
