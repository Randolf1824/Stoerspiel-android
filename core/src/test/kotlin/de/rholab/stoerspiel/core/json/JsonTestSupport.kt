// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.validation.Issue
import kotlin.test.assertIs

internal fun parse(text: String): JsonResult = JsonParser.parse(text.toByteArray(Charsets.UTF_8))

internal fun parseOk(text: String): JsonNode = assertIs<JsonResult.Ok>(parse(text), text).root

fun parseError(text: String): Issue = assertIs<JsonResult.Failed>(parse(text), text).issue

/** Builds a byte array from ASCII strings and single byte values, for invalid UTF-8. */
fun bytes(vararg parts: Any): ByteArray = parts.flatMap { part ->
    when (part) {
        is String -> part.toByteArray(Charsets.UTF_8).toList()
        is Int -> listOf(part.toByte())
        else -> error("unsupported part $part")
    }
}.toByteArray()
