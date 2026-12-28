// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.json.JsonArray
import de.rholab.stoerspiel.core.json.JsonBool
import de.rholab.stoerspiel.core.json.JsonInt
import de.rholab.stoerspiel.core.json.JsonMember
import de.rholab.stoerspiel.core.json.JsonNode
import de.rholab.stoerspiel.core.json.JsonObject
import de.rholab.stoerspiel.core.json.JsonString
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.DurationParser
import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.core.model.DurationResult
import de.rholab.stoerspiel.core.model.FileEnum
import de.rholab.stoerspiel.core.model.Ids
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.model.Uuids

/** Kept per severity and document (SPEC 4.8), so that a large hostile file cannot fill the memory. */
private const val MAX_ISSUES = 1000

/** Collects the issues of one document. */
internal class Issues {
    private val collected = mutableListOf<Issue>()
    private val counts = IntArray(Severity.entries.size)
    val all: List<Issue> get() = collected
    val hasErrors: Boolean get() = counts[Severity.ERROR.ordinal] > 0

    fun error(code: String, path: String, at: JsonNode, vararg args: Pair<String, String>) =
        add(code, path, at.line, at.column, Severity.ERROR, args)

    fun add(
        code: String,
        path: String,
        line: Int,
        column: Int,
        severity: Severity,
        args: Array<out Pair<String, String>>,
    ) {
        if (counts[severity.ordinal] == MAX_ISSUES) return
        counts[severity.ordinal]++
        collected += Issue(code, path, line, column, severity, args.associate { it.first to masked(it.second) })
    }
}

/** A value together with its field path. All readers report their own issues and return `null` on failure. */
internal class Value(val node: JsonNode, val path: String, val issues: Issues) {
    fun error(code: String, vararg args: Pair<String, String>) = issues.error(code, path, node, *args)

    fun warning(code: String, vararg args: Pair<String, String>) =
        issues.add(code, path, node.line, node.column, Severity.WARNING, args)

    private fun <T : JsonNode> typed(type: Class<T>, name: String): T? {
        if (type.isInstance(node)) return type.cast(node)
        error("schema.wrong_type", "expected" to name)
        return null
    }

    fun string(): String? = typed(JsonString::class.java, "string")?.value

    fun boolean(): Boolean? = typed(JsonBool::class.java, "boolean")?.value

    fun int(range: IntRange): Int? {
        val value = typed(JsonInt::class.java, "integer")?.value ?: return null
        if (value in range) return value
        error("value.out_of_range", "min" to "${range.first}", "max" to "${range.last}")
        return null
    }

    fun obj(): Fields? = typed(JsonObject::class.java, "object")?.let { Fields(it, path, issues) }

    /** The elements of an array; [max] is the count limit of SPEC 4.9. */
    fun list(max: Int = Int.MAX_VALUE): List<Value>? {
        val array = typed(JsonArray::class.java, "array") ?: return null
        if (array.items.size > max) error("security.too_many", "limit" to "$max")
        return array.items.mapIndexed { index, item -> Value(item, "$path[$index]", issues) }
    }

    /** Like [list], but a list over [max] is not looked into (SPEC 4.8, training log) and gives `null`. */
    fun listWithin(max: Int): List<Value>? {
        val size = (node as? JsonArray)?.items?.size ?: 0
        if (size <= max) return list()
        error("security.too_many", "limit" to "$max")
        return null
    }

    inline fun <reified E> enum(): E? where E : Enum<E>, E : FileEnum {
        val text = string() ?: return null
        val entry = enumValues<E>().firstOrNull { it.id == text }
        if (entry == null) error("value.unknown_enum", "value" to text)
        return entry
    }

    /** A list of distinct enum values, returned in the order of SPEC 4.3. */
    inline fun <reified E> enums(): List<E> where E : Enum<E>, E : FileEnum {
        val seen = mutableSetOf<E>()
        val repeated = mutableSetOf<E>()
        for (item in list().orEmpty()) {
            val entry = item.enum<E>() ?: continue
            // One issue per value, at its second occurrence.
            if (!seen.add(entry) && repeated.add(entry)) item.error("value.duplicate_enum", "value" to entry.id)
        }
        return seen.sorted()
    }

    fun id(): String? {
        val text = string() ?: return null
        if (Ids.isValid(text)) return text
        error("id.invalid")
        return null
    }

    /** The id if this value is a valid one, without reporting anything. */
    fun peekId(): String? = (node as? JsonString)?.value?.takeIf(Ids::isValid)

    fun uuid(): String? {
        val text = string() ?: return null
        if (Uuids.isValid(text)) return text
        error("uuid.invalid")
        return null
    }

    fun timestamp(): Timestamp? {
        val text = string() ?: return null
        val timestamp = Timestamp.parse(text)
        if (timestamp == null) error("timestamp.invalid")
        return timestamp
    }

    fun duration(range: DurationRange = DurationRange.TRAINING): Duration? {
        val text = string() ?: return null
        return when (val result = DurationParser.parse(text, range)) {
            is DurationResult.Ok -> result.duration
            DurationResult.SyntaxError -> null.also { error("duration.syntax") }
            DurationResult.OutOfRange -> null.also {
                error("duration.out_of_range", "min" to range.min.format(), "max" to range.max.format())
            }
        }
    }

    /**
     * Free text with a length in code points and the content rules of SPEC 4.9. The checks are independent.
     * [multiline] additionally allows newline and tab.
     */
    fun text(length: IntRange, multiline: Boolean = false): String? {
        val text = string() ?: return null
        for (problem in textProblems(text, length, multiline)) error(problem.code, *problem.args.toList().toTypedArray())
        return text
    }

    /** An array of exactly two integers within [x] and [y]; anything else is `point.invalid`. */
    fun coordinates(x: IntRange, y: IntRange): Pair<Int, Int>? {
        val items = (node as? JsonArray)?.items
        if (items == null || items.size != 2 || items.any { it !is JsonInt }) {
            error("point.invalid")
            return null
        }
        val px = Value(items[0], "$path[0]", issues).int(x)
        val py = Value(items[1], "$path[1]", issues).int(y)
        return if (px != null && py != null) px to py else null
    }
}

/** The members of an object. Every field that is read counts as known; [done] warns about all others. */
internal class Fields(private val node: JsonObject, private val path: String, val issues: Issues) {
    private val known = mutableSetOf<String>()

    private fun pathOf(name: String) = if (path.isEmpty()) name else "$path.$name"

    fun optional(name: String): Value? {
        known += name
        return node[name]?.let { Value(it, pathOf(name), issues) }
    }

    fun required(name: String): Value? {
        val value = optional(name)
        if (value == null) issues.error("schema.missing_field", pathOf(name), node, "field" to name)
        return value
    }

    /** Calls [report] for every member that was not read, and marks it as handled. */
    fun remaining(report: (path: String, member: JsonMember) -> Unit) {
        for (member in node.members) {
            if (known.add(member.name)) report(pathOf(member.name), member)
        }
    }

    fun done() = remaining { path, member ->
        issues.add(
            "schema.unknown_field",
            masked(path),
            member.line,
            member.column,
            Severity.WARNING,
            arrayOf("field" to member.name),
        )
    }
}
