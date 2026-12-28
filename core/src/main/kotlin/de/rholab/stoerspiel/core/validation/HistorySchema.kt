// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise

internal val PARTNER_LENGTH = 0..80
internal val NOTE_LENGTH = 0..2000
private const val MAX_TRAININGS = 10_000
private const val MAX_TRAINING_EXERCISES = 100

/* The training log of SPEC 5.3, read in the same way as the documents in Schemas.kt. */

internal fun Fields.history(): History? {
    val exportedAt = required("exported_at")?.timestamp()
    val items = required("entries")?.listWithin(MAX_TRAININGS)
    val uuids = mutableSetOf<String>()
    val entries = items.orEmpty().mapNotNull { it.obj()?.training(uuids) }
    done()
    return if (exportedAt != null && items != null) History(exportedAt, entries) else null
}

/** [uuids] holds those of the entries before this one. */
private fun Fields.training(uuids: MutableSet<String>): HistoryEntry? {
    val uuidValue = required("uuid")
    val uuid = uuidValue?.uuid()
    if (uuid != null && !uuids.add(uuid)) uuidValue.error("history.duplicate_uuid", "uuid" to uuid)
    val startedAt = required("started_at")?.timestamp()
    val planId = required("plan_id")?.id()
    val planName = required("plan_name")?.text(NAME_LENGTH)
    val totalDuration = required("total_duration")?.duration(DurationRange.HISTORY)
    val aborted = required("aborted")?.boolean()
    val partner = optional("partner")?.text(PARTNER_LENGTH)?.ifEmpty { null }
    val note = optional("note")?.text(NOTE_LENGTH, multiline = true)?.ifEmpty { null }
    val exercisesValue = required("exercises")
    val items = exercisesValue?.listWithin(MAX_TRAINING_EXERCISES)
    if (items != null && items.isEmpty()) exercisesValue.error("array.empty")
    val exercises = items.orEmpty().mapNotNull { it.obj()?.trainedExercise() }
    done()
    if (uuid == null || startedAt == null || planId == null || planName == null) return null
    if (totalDuration == null || aborted == null || exercises.isEmpty()) return null
    return HistoryEntry(uuid, startedAt, planId, planName, totalDuration, aborted, exercises, partner, note)
}

private fun Fields.trainedExercise(): HistoryExercise? {
    val id = required("id")?.id()
    val name = required("name")?.text(NAME_LENGTH)
    val active = required("active")?.duration(DurationRange.HISTORY)
    val skipped = required("skipped")?.boolean()
    done()
    if (id == null || name == null || active == null || skipped == null) return null
    return HistoryExercise(id, name, active, skipped)
}
