// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.json.JsonParser
import de.rholab.stoerspiel.core.json.JsonResult
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import kotlin.test.assertEquals
import kotlin.test.assertIs

internal fun validate(json: String, kind: DocumentKind, fileName: String? = null): ValidationResult {
    val parsed = assertIs<JsonResult.Ok>(JsonParser.parse(json.toByteArray()), json)
    return Validator.validate(parsed.root, kind, fileName)
}

/** Issues as `code path`, sorted, for compact comparisons. */
internal fun ValidationResult.codes(): List<String> = issues.map { "${it.code} ${it.path}".trim() }.sorted()

/** Validates without any issue and returns the model. */
internal inline fun <reified T : Document> model(json: String, kind: DocumentKind): T {
    val result = validate(json, kind)
    assertEquals(emptyList(), result.issues, json)
    return assertIs<T>(result.document)
}

/** A JSON object from raw JSON values; a `null` value drops the field. */
fun obj(vararg fields: Pair<String, String?>): String =
    fields.toMap().entries.filter { it.value != null }.joinToString(", ", "{", "}") { "\"${it.key}\": ${it.value}" }

fun str(value: String) = "\"$value\""

fun exercise(vararg changes: Pair<String, String?>): String = obj(
    "format" to "1",
    "kind" to str("exercise"),
    "id" to str("x"),
    "name" to str("X"),
    "category" to str("warmup"),
    "duration" to str("1m"),
    *changes,
)

fun plan(entries: String, vararg changes: Pair<String, String?>): String = obj(
    "format" to "1",
    "kind" to str("plan"),
    "id" to str("p"),
    "name" to str("P"),
    "entries" to entries,
    *changes,
)
