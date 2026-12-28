// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively

/** github.com/nst/JSONTestSuite against the value parser, SPEC 4.12. */
class JsonTestSuiteTest {
    private val directory = File(checkNotNull(System.getProperty("testdata.dir")), "json-suite")

    private val exceptions: Map<String, String> by lazy {
        val result = JsonParser.parse(File(directory, "exceptions.json").readBytes())
        val root = assertIs<JsonObject>(assertIs<JsonResult.Ok>(result).root)
        assertIs<JsonArray>(root["cases"]).items.associate { item ->
            val case = assertIs<JsonObject>(item)
            assertIs<JsonString>(case["file"]).value to assertIs<JsonString>(case["code"]).value
        }
    }

    private fun files(prefix: String): List<File> {
        val files = directory.listFiles { file -> file.name.startsWith(prefix) && file.name.endsWith(".json") }
        return checkNotNull(files).sortedBy { it.name }
    }

    private fun cases(prefix: String, check: (File, JsonResult) -> Unit): List<DynamicTest> =
        files(prefix).map { file ->
            dynamicTest(file.name) {
                val input = file.readBytes()
                check(file, assertTimeoutPreemptively<JsonResult>(Duration.ofSeconds(2)) { JsonParser.parse(input) })
            }
        }

    @Test
    fun `the suite is complete`() {
        assertEquals(95, files("y_").size)
        assertEquals(188, files("n_").size)
        assertEquals(35, files("i_").size)
    }

    @Test
    fun `every exception names an existing file`() {
        val names = files("y_").map { it.name }.toSet()

        assertTrue(names.containsAll(exceptions.keys), "unknown: ${exceptions.keys - names}")
    }

    @TestFactory
    fun `accepts y cases unless SPEC is stricter`(): List<DynamicTest> = cases("y_") { file, result ->
        val expected = exceptions[file.name]
        if (expected == null) {
            assertIs<JsonResult.Ok>(result)
        } else {
            assertEquals(expected, assertIs<JsonResult.Failed>(result).issue.code)
        }
    }

    @TestFactory
    fun `rejects n cases`(): List<DynamicTest> = cases("n_") { _, result ->
        val code = assertIs<JsonResult.Failed>(result).issue.code
        assertTrue(code.startsWith("json.") || code.startsWith("security."), code)
    }

    @TestFactory
    fun `survives i cases`(): List<DynamicTest> = cases("i_") { _, _ -> }
}
