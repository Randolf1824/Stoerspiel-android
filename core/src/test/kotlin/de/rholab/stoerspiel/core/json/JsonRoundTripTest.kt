// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.validation.Validator
import de.rholab.stoerspiel.core.validation.validFiles
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** Every file in `testdata/valid/` is written back byte for byte. */
class JsonRoundTripTest {
    private fun read(bytes: ByteArray, kind: DocumentKind): Document {
        val root = assertIs<JsonResult.Ok>(JsonParser.parse(bytes)).root
        return assertNotNull(Validator.validate(root, kind).document)
    }

    private fun files(check: (File, DocumentKind) -> Unit): List<DynamicTest> = validFiles().map { valid ->
        dynamicTest(valid.label) { check(valid.file, valid.kind) }
    }

    @TestFactory
    fun `file style reproduces the file`(): List<DynamicTest> = files { file, kind ->
        val bytes = file.readBytes()

        val written = JsonEmitter.write(read(bytes, kind), JsonStyle.FILE)

        assertEquals(String(bytes), written)
        assertContentEquals(bytes, written.toByteArray())
    }

    @TestFactory
    fun `compact style keeps the content`(): List<DynamicTest> = files { file, kind ->
        val document = read(file.readBytes(), kind)

        val written = JsonEmitter.write(document, JsonStyle.COMPACT)

        assertEquals(document, read(written.toByteArray(), kind))
    }

    @Test
    fun `rewrites a hand edited file in the canonical form`() {
        val edited = "﻿{\r\n\t\"duration\": \"90s\", \"kind\": \"exercise\",\r\n" +
            "\"name\": \"X\", \"format\": 1, \"id\": \"x\", \"category\": \"warmup\", \"player_switch\": false,\r\n" +
            "\"diagram\": {\"markers\": [], \"arrows\": [{\"bend\": 0, \"spin\": [\"side\", \"top\"], " +
            "\"to\": [1, 1], \"from\": [0, 0]}]}}"
        val canonical = """
            {
              "format": 1,
              "kind": "exercise",
              "id": "x",
              "name": "X",
              "category": "warmup",
              "duration": "1m30s",
              "diagram": {
                "arrows": [
                  {
                    "from": [0, 0],
                    "to": [1, 1],
                    "spin": ["top", "side"]
                  }
                ]
              }
            }
        """.trimIndent() + "\n"

        assertEquals(canonical, JsonEmitter.write(read(edited.toByteArray(), DocumentKind.EXERCISE), JsonStyle.FILE))
    }
}
