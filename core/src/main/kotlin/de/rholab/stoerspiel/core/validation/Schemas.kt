// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.core.model.Weekday

internal val NAME_LENGTH = 1..80
internal val DESCRIPTION_LENGTH = 0..2000
private val LABEL_LENGTH = 1..3
private val BALL_NUMBER = 1..99
private val BEND = -100..100
private val TIMES = 1..10
private const val MAX_ALSO = 9
private val X_RANGE = -250..250
private val Y_RANGE = -400..400
private const val MAX_EXERCISES = 200
private const val MAX_ENTRIES = 100
private const val MAX_ARROWS = 50
private const val MAX_MARKERS = 50
private const val MAX_STROKES = 50

/*
 * One function per object of SPEC 4.4 to 4.10. Every field is read even if another one failed, so that all
 * issues are collected. The result is `null` if a required value is unusable.
 */

internal fun Fields.exercise(fileName: String? = null): Exercise? {
    val id = documentId(fileName)
    val name = required("name")?.text(NAME_LENGTH)
    val category = required("category")?.enum<Category>()
    val playStyles = optional("play_styles")?.enums<PlayStyle>().orEmpty()
    val rubbers = optional("rubbers")?.enums<Rubber>().orEmpty()
    val duration = required("duration")?.duration()
    val playerSwitch = optional("player_switch")?.boolean() ?: false
    val language = optional("language")?.enum<Language>()
    val description = description()
    val diagram = optional("diagram")?.obj()?.diagram()
    done()
    if (id == null || name == null || category == null || duration == null) return null
    return Exercise(
        id = id,
        name = name,
        category = category,
        duration = duration,
        playStyles = playStyles,
        rubbers = rubbers,
        playerSwitch = playerSwitch,
        language = language,
        description = description,
        diagram = diagram,
    )
}

private fun Fields.documentId(fileName: String?): String? {
    val value = required("id") ?: return null
    val id = value.id() ?: return null
    if (fileName != null && fileName != "$id.json") value.error("id.filename_mismatch", "id" to id)
    return id
}

private fun Fields.description(): String? =
    optional("description")?.text(DESCRIPTION_LENGTH, multiline = true)?.ifEmpty { null }

private fun Fields.diagram(): Diagram? {
    val players = optional("players")?.obj()
    val playerA = players?.optional("a")?.point()
    val playerB = players?.optional("b")?.point()
    players?.done()
    val arrows = optional("arrows")?.list(MAX_ARROWS).orEmpty().mapNotNull { it.obj()?.arrow() }
    val strokes = optional("strokes")?.list(MAX_STROKES).orEmpty().mapNotNull { it.obj()?.strokeLabel() }
    val markers = optional("markers")?.list(MAX_MARKERS).orEmpty().mapNotNull { it.obj()?.marker() }
    done()
    return Diagram(playerA, playerB, arrows, markers, strokes).takeUnless { it == Diagram() }
}

private fun Value.point(): Point? = coordinates(X_RANGE, Y_RANGE)?.let { (x, y) -> Point(x, y) }

private fun Fields.arrow(): Arrow? {
    val from = required("from")?.point()
    val to = required("to")?.point()
    val alsoValue = optional("also")
    val also = alsoValue?.list(MAX_ALSO)?.mapNotNull { it.int(BALL_NUMBER) }.orEmpty()
    val n = (if (alsoValue == null) optional("n") else required("n"))?.int(BALL_NUMBER)
    val hand = optional("hand")?.enum<Hand>()
    val stroke = optional("stroke")?.enum<Stroke>()
    val spinValue = optional("spin")
    val spin = spinValue?.enums<Spin>().orEmpty()
    if (Spin.TOP in spin && Spin.BACK in spin) spinValue?.error("spin.conflict")
    val bend = optional("bend")?.int(BEND) ?: 0
    val both = optional("both")?.boolean() ?: false
    val times = optional("times")?.int(TIMES) ?: 1
    done()
    if (from == null || to == null) return null
    return Arrow(from, to, n, hand, stroke, spin, bend, both, times, also)
}

private fun Fields.strokeLabel(): StrokeLabel? {
    val pos = required("pos")?.point()
    val handValue = optional("hand")
    val hand = handValue?.enum<Hand>()
    val strokeValue = if (handValue == null) required("stroke") else optional("stroke")
    val stroke = strokeValue?.enum<Stroke>()
    done()
    return if (pos != null && (hand != null || stroke != null)) StrokeLabel(pos, hand, stroke) else null
}

private fun Fields.marker(): Marker? {
    val pos = required("pos")?.point()
    val label = required("label")?.text(LABEL_LENGTH)
    done()
    return if (pos != null && label != null) Marker(pos, label) else null
}

/** A plan entry with the values that later rules refer to. */
private class ReadEntry(val entry: PlanEntry?, val exercise: Value?, val exerciseId: String?)

/** A plan together with its references, which only a bundle resolves. */
internal class ReadPlan(val plan: Plan?, val references: List<Pair<Value, String>>)

internal fun Fields.plan(fileName: String? = null): ReadPlan {
    val id = documentId(fileName)
    val name = required("name")?.text(NAME_LENGTH)
    val language = optional("language")?.enum<Language>()
    val description = description()
    val entriesValue = required("entries")
    val items = entriesValue?.list(MAX_ENTRIES)
    if (items != null && items.isEmpty()) entriesValue.error("array.empty")
    val entries = items.orEmpty().mapIndexed { index, item ->
        item.obj()?.entry(isLast = index == items.orEmpty().lastIndex)
    }
    done()

    val references = entries.mapNotNull { read ->
        val value = read?.exercise
        val exercise = read?.exerciseId
        if (value != null && exercise != null) value to exercise else null
    }
    val complete = entries.mapNotNull { it?.entry }
    val plan = if (id != null && name != null && complete.isNotEmpty()) {
        Plan(id, name, complete, language, description)
    } else {
        null
    }
    return ReadPlan(plan, references)
}

private fun Fields.entry(isLast: Boolean): ReadEntry {
    val exerciseValue = required("exercise")
    val exercise = exerciseValue?.id()
    val duration = optional("duration")?.duration()
    val playerSwitch = optional("player_switch")?.boolean()
    val pauseValue = optional("pause_after")
    val pauseAfter = pauseValue?.duration()
    if (isLast && pauseAfter != null) pauseValue.warning("plan.pause_after_last")
    done()
    val entry = exercise?.let { PlanEntry(it, duration, playerSwitch, pauseAfter) }
    return ReadEntry(entry, exerciseValue, exercise)
}

internal fun Fields.bundle(): Bundle? {
    val read = required("plan")?.obj()?.plan()
    val items = required("exercises")?.list(MAX_EXERCISES)
    val ids = mutableSetOf<String>()
    val exercises = mutableListOf<Exercise>()
    val unique = mutableListOf<Pair<Value, String>>()
    for (item in items.orEmpty()) {
        val fields = item.obj() ?: continue
        val exercise = fields.exercise()
        exercise?.let { exercises += it }
        // The id counts for references even if other fields of this exercise are broken.
        val idValue = fields.optional("id") ?: continue
        val id = exercise?.id ?: idValue.peekId() ?: continue
        if (ids.add(id)) unique += item to id else idValue.error("bundle.duplicate_id", "id" to id)
    }

    if (items != null && read != null) checkReferences(read.references, ids, unique)
    done()
    val plan = read?.plan
    return if (plan != null && items != null) Bundle(plan, exercises) else null
}

private fun checkReferences(
    references: List<Pair<Value, String>>,
    ids: Set<String>,
    exercises: List<Pair<Value, String>>,
) {
    for ((value, id) in references) {
        if (id !in ids) value.error("ref.unresolved", "id" to id)
    }
    if (references.isEmpty()) return
    val used = references.mapTo(mutableSetOf()) { it.second }
    for ((value, id) in exercises) {
        if (id !in used) value.warning("bundle.unused_exercise", "id" to id)
    }
}

/** Keys that are not a weekday are errors, not merely unknown fields (SPEC 4.10). */
private fun Fields.unknownDays() = remaining { path, member ->
    issues.add(
        "schedule.unknown_day",
        masked(path),
        member.line,
        member.column,
        Severity.ERROR,
        arrayOf("day" to member.name),
    )
}

internal fun Fields.schedule(): Schedule {
    val days = optional("days")?.obj()
    // Reading in weekday order keeps the map in that order.
    val plans = Weekday.entries.mapNotNull { day -> days?.optional(day.id)?.id()?.let { day to it } }.toMap()
    days?.unknownDays()
    done()
    return Schedule(plans)
}
