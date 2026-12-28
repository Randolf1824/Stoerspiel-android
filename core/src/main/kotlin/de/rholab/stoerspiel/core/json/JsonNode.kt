// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

/** A parsed JSON value. [line] and [column] point at its first character. */
internal sealed interface JsonNode {
    val line: Int
    val column: Int
}

/** A key with its value; [line] and [column] point at the key. */
internal data class JsonMember(val name: String, val line: Int, val column: Int, val value: JsonNode)

internal data class JsonObject(
    val members: List<JsonMember>,
    override val line: Int,
    override val column: Int,
) : JsonNode {
    /** Searches, because a map per object would take most of the memory of a 5 MB file full of small objects. */
    operator fun get(name: String): JsonNode? = members.firstOrNull { it.name == name }?.value
}

internal data class JsonArray(val items: List<JsonNode>, override val line: Int, override val column: Int) : JsonNode

internal data class JsonString(val value: String, override val line: Int, override val column: Int) : JsonNode

internal data class JsonInt(val value: Int, override val line: Int, override val column: Int) : JsonNode

internal data class JsonBool(val value: Boolean, override val line: Int, override val column: Int) : JsonNode
