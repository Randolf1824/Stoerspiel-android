// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.DurationResult
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Ids
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.PlanEntry
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.DESCRIPTION_LENGTH
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.NAME_LENGTH
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.core.validation.textProblems

enum class PlanField { ID, NAME, DESCRIPTION, ENTRIES, FILE }

/**
 * A problem with one field; [code] and [args] as in `Issue` (SPEC 4.11), plus `id.taken`.
 *
 * @property entry index of the entry, if the problem belongs to one
 */
data class PlanFormError(
    val field: PlanField,
    val code: String,
    val args: Map<String, String> = emptyMap(),
    val entry: Int? = null,
)

sealed interface PlanFormResult {
    data class Valid(val plan: Plan) : PlanFormResult

    data class Invalid(val errors: List<PlanFormError>) : PlanFormResult
}

/**
 * What the plan editor holds (SPEC 6.4). The entries are kept as in the file: an override that equals the value of
 * the exercise is not stored ([withDuration], [withPlayerSwitch]). Indexes that do not exist change nothing.
 * [validate] reads the plan back like a file from outside, so that the editor never writes a file the app would
 * reject.
 */
data class PlanForm(
    val id: String,
    val name: String,
    val language: Language? = null,
    val description: String = "",
    val entries: List<PlanEntry> = emptyList(),
) {
    /** Index of a pause after the last entry. It is ignored when running (SPEC 4.6) but kept in the file. */
    val ignoredPause: Int?
        get() = entries.lastIndex.takeIf { it >= 0 && entries[it].pauseAfter != null }

    fun add(exerciseId: String) = copy(entries = entries + PlanEntry(exerciseId))

    fun removeAt(index: Int) =
        if (index in entries.indices) copy(entries = entries.filterIndexed { i, _ -> i != index }) else this

    /** Moves the entry at [from] so that it ends up at index [to]. */
    fun move(from: Int, to: Int): PlanForm {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val list = entries.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(entries = list)
    }

    /** @param duration per player; `null` or the value of the exercise means "from the exercise" */
    fun withDuration(index: Int, duration: Duration?, exercises: Map<String, Exercise>) = change(index) {
        it.copy(duration = duration?.takeUnless { value -> value == exercises[it.exercise]?.duration })
    }

    fun withPlayerSwitch(index: Int, playerSwitch: Boolean?, exercises: Map<String, Exercise>) = change(index) {
        it.copy(playerSwitch = playerSwitch?.takeUnless { value -> value == exercises[it.exercise]?.playerSwitch })
    }

    fun withPauseAfter(index: Int, pause: Duration?) = change(index) { it.copy(pauseAfter = pause) }

    /** The + and − buttons for the duration of an entry, starting from the value of the exercise. */
    fun stepDuration(index: Int, seconds: Int, exercises: Map<String, Exercise>): PlanForm {
        val entry = entries.getOrNull(index) ?: return this
        val current = entry.duration ?: exercises[entry.exercise]?.duration
        return withDuration(index, DurationStepper.step(current, seconds), exercises)
    }

    /** A typed time as the duration of an entry, or `null` if the text is none (SPEC 4.2). */
    fun typeDuration(index: Int, text: String, exercises: Map<String, Exercise>): PlanForm? {
        val typed = parseTypedDuration(text.trim()) as? DurationResult.Ok ?: return null
        return withDuration(index, typed.duration, exercises)
    }

    /** The + and − buttons for the pause: no pause, then the steps of the counter (SPEC 6.2). */
    fun stepPause(index: Int, seconds: Int): PlanForm {
        val entry = entries.getOrNull(index) ?: return this
        val current = entry.pauseAfter
        val next = when {
            current == null -> if (seconds > 0) Duration(DurationStepper.MIN_SECONDS) else null
            seconds < 0 && current.seconds <= DurationStepper.MIN_SECONDS -> null
            else -> DurationStepper.step(current, seconds)
        }
        return withPauseAfter(index, next)
    }

    /** A typed pause, or `null` if the text is no time; nothing or 0 means no pause. */
    fun typePause(index: Int, text: String): PlanForm? {
        if (text.isBlank() || text.trim() == "0") return withPauseAfter(index, null)
        val typed = parseTypedDuration(text.trim()) as? DurationResult.Ok ?: return null
        return withPauseAfter(index, typed.duration)
    }

    private fun change(index: Int, block: (PlanEntry) -> PlanEntry): PlanForm {
        if (index !in entries.indices) return this
        return copy(entries = entries.mapIndexed { i, entry -> if (i == index) block(entry) else entry })
    }

    /**
     * @param takenIds ids of existing plans that this one must not take; empty when a plan is edited
     * @param takenNames [Names.key] of the names of other plans; empty if the name has not changed
     */
    fun validate(takenIds: Set<String> = emptySet(), takenNames: Set<String> = emptySet()): PlanFormResult {
        val errors = mutableListOf<PlanFormError>()
        val cleanName = name.trim()
        val nameTaken = Names.key(cleanName) in takenNames
        when {
            !Ids.isValid(id) -> errors += PlanFormError(PlanField.ID, "id.invalid")
            id in takenIds && !nameTaken -> errors += PlanFormError(PlanField.ID, "id.taken")
        }
        if (nameTaken) errors += PlanFormError(PlanField.NAME, "name.taken")
        for (problem in textProblems(cleanName, NAME_LENGTH)) {
            errors += PlanFormError(PlanField.NAME, problem.code, problem.args)
        }
        val cleanDescription = description.trim()
        for (problem in textProblems(cleanDescription, DESCRIPTION_LENGTH, multiline = true)) {
            errors += PlanFormError(PlanField.DESCRIPTION, problem.code, problem.args)
        }
        if (errors.isNotEmpty()) return PlanFormResult.Invalid(errors)

        val plan = Plan(
            id = id,
            name = cleanName,
            entries = entries,
            language = language,
            description = cleanDescription.ifEmpty { null },
        )
        return fileProblems(plan)?.let { PlanFormResult.Invalid(listOf(it)) } ?: PlanFormResult.Valid(plan)
    }

    private fun fileProblems(plan: Plan): PlanFormError? {
        val bytes = JsonEmitter.write(plan, JsonStyle.FILE).encodeToByteArray()
        val limit = SafeImporter.maxBytes(DocumentKind.PLAN)
        if (bytes.size > limit) {
            return PlanFormError(PlanField.FILE, "security.too_large", mapOf("limit" to "$limit"))
        }
        val result = SafeImporter.read(bytes.inputStream(), DocumentKind.PLAN, "${plan.id}.json")
        if (result is ImportResult.Accepted) return null
        return (result as ImportResult.Rejected).issues.first { it.severity == Severity.ERROR }.toError()
    }

    private fun Issue.toError(): PlanFormError {
        val index = Regex("""entries\[(\d+)]""").find(path)?.groupValues?.get(1)?.toIntOrNull()
        val field = if (path == "entries" || path.startsWith("entries[")) PlanField.ENTRIES else PlanField.FILE
        return PlanFormError(field, code, args, index)
    }

    companion object {
        /** The most entries a plan file may have (SPEC 4.9). */
        const val MAX_ENTRIES = 100

        /** The error code of a typed time (SPEC 4.11), or `null` if it is one. */
        fun typingError(text: String): String? = when (parseTypedDuration(text.trim())) {
            is DurationResult.Ok -> null
            is DurationResult.SyntaxError -> "duration.syntax"
            is DurationResult.OutOfRange -> "duration.out_of_range"
        }

        fun of(plan: Plan) = PlanForm(
            id = plan.id,
            name = plan.name,
            language = plan.language,
            description = plan.description.orEmpty(),
            entries = plan.entries,
        )
    }
}
