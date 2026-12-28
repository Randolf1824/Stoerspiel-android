// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.json

import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.FileEnum
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Marker
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.model.StrokeLabel
import de.rholab.stoerspiel.core.model.Weekday

/*
 * What gets written: field order of the SPEC tables, omissions and ordering (SPEC 4.1). Values are `String`, `Int`,
 * `Boolean`, `List` and `Map`; a `Map` keeps its insertion order. A `null` value is never written.
 */

private const val FORMAT = 1

internal fun Document.toTree(): Map<String, Any> {
    val (kind, fields) = when (this) {
        is Exercise -> DocumentKind.EXERCISE to fields()
        is Plan -> DocumentKind.PLAN to fields()
        is Bundle -> DocumentKind.BUNDLE to fields()
        is Schedule -> DocumentKind.SCHEDULE to fields()
        is History -> DocumentKind.HISTORY to fields()
    }
    return mapOf("format" to FORMAT, "kind" to kind.id) + fields
}

private fun tree(vararg fields: Pair<String, Any?>): Map<String, Any> =
    buildMap { for ((name, value) in fields) if (value != null) put(name, value) }

/** Each value once, in the order of SPEC 4.3; `null` if there is none. */
private fun <E> enumList(values: List<E>): List<String>? where E : Enum<E>, E : FileEnum =
    values.distinct().sorted().map { it.id }.ifEmpty { null }

private fun Exercise.fields() = tree(
    "id" to id,
    "name" to name,
    "category" to category.id,
    "play_styles" to enumList(playStyles),
    "rubbers" to enumList(rubbers),
    "duration" to duration.format(),
    "player_switch" to true.takeIf { playerSwitch },
    "language" to language?.id,
    "description" to description?.ifEmpty { null },
    "diagram" to diagram?.fields()?.ifEmpty { null },
)

private fun Diagram.fields() = tree(
    "players" to tree("a" to playerA?.coordinates(), "b" to playerB?.coordinates()).ifEmpty { null },
    "arrows" to arrows.map { it.fields() }.ifEmpty { null },
    "strokes" to strokes.map { it.fields() }.ifEmpty { null },
    "markers" to markers.map { it.fields() }.ifEmpty { null },
)

private fun Point.coordinates() = listOf(x, y)

private fun Arrow.fields() = tree(
    "from" to from.coordinates(),
    "to" to to.coordinates(),
    "n" to n,
    "hand" to hand?.id,
    "stroke" to stroke?.id,
    "spin" to enumList(spin),
    "bend" to bend.takeIf { it != 0 },
    "both" to true.takeIf { both },
    "times" to times.takeIf { it != 1 },
    "also" to also.ifEmpty { null },
)

private fun StrokeLabel.fields() = tree("pos" to pos.coordinates(), "hand" to hand?.id, "stroke" to stroke?.id)

private fun Marker.fields() = tree("pos" to pos.coordinates(), "label" to label)

private fun Plan.fields() = tree(
    "id" to id,
    "name" to name,
    "language" to language?.id,
    "description" to description?.ifEmpty { null },
    "entries" to entries.map { it.fields() },
)

/** `player_switch` is an override here and is written even if it is `false`. */
private fun PlanEntry.fields() = tree(
    "exercise" to exercise,
    "duration" to duration?.format(),
    "player_switch" to playerSwitch,
    "pause_after" to pauseAfter?.format(),
)

private fun Bundle.fields() = tree("plan" to plan.fields(), "exercises" to exercises.map { it.fields() })

private fun Schedule.fields() = tree(
    "days" to tree(*Weekday.entries.map { it.id to days[it] }.toTypedArray()).ifEmpty { null },
)

private fun History.fields() =
    tree("exported_at" to exportedAt.format(), "entries" to entries.map { it.fields() })

/** `aborted` and `skipped` have no default and are written even if they are `false` (SPEC 5.3). */
private fun HistoryEntry.fields() = tree(
    "uuid" to uuid,
    "started_at" to startedAt.format(),
    "plan_id" to planId,
    "plan_name" to planName,
    "total_duration" to totalDuration.format(),
    "aborted" to aborted,
    "partner" to partner?.ifEmpty { null },
    "note" to note?.ifEmpty { null },
    "exercises" to exercises.map { it.fields() },
)

private fun HistoryExercise.fields() =
    tree("id" to id, "name" to name, "active" to active.format(), "skipped" to skipped)
