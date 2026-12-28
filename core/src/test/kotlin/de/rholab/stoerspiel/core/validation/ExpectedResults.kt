// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.json.JsonArray
import de.rholab.stoerspiel.core.json.JsonInt
import de.rholab.stoerspiel.core.json.JsonNode
import de.rholab.stoerspiel.core.json.JsonObject
import de.rholab.stoerspiel.core.json.JsonParser
import de.rholab.stoerspiel.core.json.JsonResult
import de.rholab.stoerspiel.core.json.JsonString
import de.rholab.stoerspiel.core.model.DocumentKind
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** Reading of the `<name>.expected.json` files and the comparison of SPEC 4.12. */
val testdata = File(checkNotNull(System.getProperty("testdata.dir")))

data class ExpectedIssue(val severity: String, val code: String, val path: String, val line: Int?, val column: Int?)

class Expectation(val source: DocumentKind, val filename: String?, val issues: List<ExpectedIssue>)

internal fun parsedFile(file: File): JsonNode =
    assertIs<JsonResult.Ok>(JsonParser.parse(file.readBytes()), file.name).root

/** All case files of a folder, without the expectations. */
fun caseFiles(folder: String): List<File> = checkNotNull(File(testdata, folder).listFiles())
    .filterNot { it.name.endsWith(".expected.json") }
    .sortedBy { it.name }

fun expectationFile(case: File) = File(case.parentFile, case.name.removeSuffix(".json") + ".expected.json")

private fun JsonObject.string(name: String): String? = (get(name) as JsonString?)?.value

private fun JsonObject.int(name: String): Int? = (get(name) as JsonInt?)?.value

fun expectation(case: File): Expectation {
    val root = assertIs<JsonObject>(parsedFile(expectationFile(case)))
    val issues = assertIs<JsonArray>(root["issues"]).items.map { item ->
        val issue = assertIs<JsonObject>(item)
        ExpectedIssue(
            severity = assertNotNull(issue.string("severity")),
            code = assertNotNull(issue.string("code")),
            path = assertNotNull(issue.string("path")),
            line = issue.int("line"),
            column = issue.int("column"),
        )
    }
    val source = DocumentKind.entries.single { it.id == root.string("source") }
    return Expectation(source, root.string("filename"), issues)
}

/** Without regard to order. Positions are only compared where the expected file states them. */
fun assertIssues(expected: Expectation, actual: List<Issue>) {
    fun key(issue: ExpectedIssue) = "${issue.code} ${issue.path} ${issue.severity}"

    val wanted = expected.issues.sortedBy(::key)
    val positioned = wanted.filter { it.line != null }.map(::key).toSet()
    val found = actual.map {
        val issue = ExpectedIssue(it.severity.name.lowercase(), it.code, it.path, it.line, it.column)
        if (key(issue) in positioned) issue else issue.copy(line = null, column = null)
    }.sortedBy(::key)
    assertEquals(wanted, found)
}

/** Every case has an expectation and the other way round. */
fun assertPaired(folder: String) {
    val names = checkNotNull(File(testdata, folder).listFiles()).map { it.name }
    val expectations = names.filter { it.endsWith(".expected.json") }.toSet()

    assertEquals(caseFiles(folder).map { expectationFile(it).name }.toSet(), expectations)
}

/** Folders of `testdata/valid/` and the kind their files have. */
internal val validFolders = mapOf(
    "exercises" to DocumentKind.EXERCISE,
    "plans" to DocumentKind.PLAN,
    "bundles" to DocumentKind.BUNDLE,
    "schedule" to DocumentKind.SCHEDULE,
    "history" to DocumentKind.HISTORY,
    "starter/exercises" to DocumentKind.EXERCISE,
    "starter/plans" to DocumentKind.PLAN,
)

/** A file of `testdata/valid/`; [fileName] is set where the data folder requires `<id>.json`. */
internal class ValidFile(val label: String, val file: File, val kind: DocumentKind) {
    val fileName = file.name.takeIf { kind == DocumentKind.EXERCISE || kind == DocumentKind.PLAN }
}

internal fun validFiles(): List<ValidFile> = validFolders.flatMap { (folder, kind) ->
    val files = File(testdata, "valid/$folder").listFiles().orEmpty().sortedBy { it.name }
    check(files.isNotEmpty()) { "no files in valid/$folder" }
    files.map { ValidFile("$folder/${it.name}", it, kind) }
}
