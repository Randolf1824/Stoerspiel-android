// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.editing

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.DurationParser
import de.rholab.stoerspiel.core.model.DurationRange
import de.rholab.stoerspiel.core.model.DurationResult
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Ids
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.slug.Names
import de.rholab.stoerspiel.core.slug.Slug
import de.rholab.stoerspiel.core.validation.DESCRIPTION_LENGTH
import de.rholab.stoerspiel.core.validation.NAME_LENGTH
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.core.validation.textProblems

enum class ExerciseField { ID, NAME, CATEGORY, DURATION, DESCRIPTION, FILE }

/** A problem with one field; [code] and [args] as in `Issue` (SPEC 4.11), plus `id.taken` and `name.taken`. */
data class FormError(val field: ExerciseField, val code: String, val args: Map<String, String> = emptyMap())

sealed interface FormResult {
    data class Valid(val exercise: Exercise) : FormResult

    data class Invalid(val errors: List<FormError>) : FormResult
}

/**
 * What the exercise editor holds while the user types (SPEC 6.2): texts as typed, choices that may still be missing.
 * [validate] applies the rules of the files before anything is written, so that the editor never writes a file that
 * the app itself would reject.
 *
 * @property duration as typed: `1m30s`, `90s` or `1:30`
 * @property diagram drawn in the diagram builder; `null` if there is none
 */
data class ExerciseForm(
    val id: String,
    val name: String,
    val category: Category?,
    val duration: String,
    val playStyles: Set<PlayStyle> = emptySet(),
    val rubbers: Set<Rubber> = emptySet(),
    val playerSwitch: Boolean = false,
    val language: Language? = null,
    val description: String = "",
    val diagram: Diagram? = null,
) {
    /**
     * @param takenIds ids of existing exercises that this one must not take; empty when an exercise is edited
     * @param takenNames [Names.key] of the names of other exercises; empty if the name has not changed
     */
    fun validate(takenIds: Set<String> = emptySet(), takenNames: Set<String> = emptySet()): FormResult {
        val errors = mutableListOf<FormError>()
        fun add(field: ExerciseField, code: String, args: Map<String, String> = emptyMap()) {
            errors += FormError(field, code, args)
        }

        val cleanName = name.trim()
        val nameTaken = Names.key(cleanName) in takenNames
        when {
            !Ids.isValid(id) -> add(ExerciseField.ID, "id.invalid")
            // A taken name says it already; the id only follows from the name.
            id in takenIds && !nameTaken -> add(ExerciseField.ID, "id.taken")
        }
        if (nameTaken) add(ExerciseField.NAME, "name.taken")
        for (problem in textProblems(cleanName, NAME_LENGTH)) add(ExerciseField.NAME, problem.code, problem.args)
        val cleanDescription = description.trim()
        for (problem in textProblems(cleanDescription, DESCRIPTION_LENGTH, multiline = true)) {
            add(ExerciseField.DESCRIPTION, problem.code, problem.args)
        }
        if (category == null) add(ExerciseField.CATEGORY, "schema.missing_field")
        val parsed = parseTypedDuration(duration.trim())
        if (parsed is DurationResult.SyntaxError) add(ExerciseField.DURATION, "duration.syntax")
        if (parsed is DurationResult.OutOfRange) {
            val range = DurationRange.TRAINING
            add(ExerciseField.DURATION, "duration.out_of_range", mapOf("min" to range.min.format(), "max" to range.max.format()))
        }
        if (errors.isNotEmpty() || category == null || parsed !is DurationResult.Ok) return FormResult.Invalid(errors)

        val exercise = Exercise(
            id = id,
            name = cleanName,
            category = category,
            duration = parsed.duration,
            // In the order of the tables (SPEC 4.3).
            playStyles = PlayStyle.entries.filter { it in playStyles },
            rubbers = Rubber.entries.filter { it in rubbers },
            playerSwitch = playerSwitch,
            language = language,
            description = cleanDescription.ifEmpty { null },
            diagram = diagram,
        )
        return fileProblems(exercise)?.let { FormResult.Invalid(listOf(it)) } ?: FormResult.Valid(exercise)
    }

    /**
     * The form of a copy: the name gets [suffix] (for example "(Kopie)") and the id is the first free one for that
     * name (SPEC 6.2). If that name is in use, the suffix is numbered: "(Kopie 2)". A name that would become too
     * long is shortened, never the suffix. Everything else, also the diagram, stays as it is.
     *
     * @param taken ids that the copy must not take
     * @param takenNames [Names.key] of the names that it must not take
     */
    fun asCopy(suffix: String, taken: Set<String>, takenNames: Set<String> = emptySet()): ExerciseForm {
        var newName = Names.withTail(name, " $suffix")
        var number = 2
        while (Names.key(newName) in takenNames) {
            newName = Names.withTail(name, " " + suffix.removeSuffix(")") + " ${number++})")
        }
        return copy(name = newName, id = Slug.unique(newName, taken))
    }

    /** The duration as typed, if it is a valid one. */
    fun parsedDuration(): Duration? = (parseTypedDuration(duration.trim()) as? DurationResult.Ok)?.duration

    /**
     * The form with the duration changed by [seconds] (the + and − buttons of the editor), kept within the allowed
     * of the counter (see [DurationStepper]). A text that is not a duration counts as the default.
     */
    fun stepDuration(seconds: Int): ExerciseForm =
        copy(duration = DurationStepper.step(parsedDuration(), seconds).format())

    // The exercise is written in file style and read again exactly like a file from outside. This keeps the limits
    // (size, number of arrows and so on) and the rules of the diagram in one place.
    private fun fileProblems(exercise: Exercise): FormError? {
        val bytes = JsonEmitter.write(exercise, JsonStyle.FILE).encodeToByteArray()
        val limit = SafeImporter.maxBytes(DocumentKind.EXERCISE)
        if (bytes.size > limit) return FormError(ExerciseField.FILE, "security.too_large", mapOf("limit" to "$limit"))
        val result = SafeImporter.read(bytes.inputStream(), DocumentKind.EXERCISE, "${exercise.id}.json")
        if (result is ImportResult.Accepted) return null
        val first = (result as ImportResult.Rejected).issues.first { it.severity == Severity.ERROR }
        return FormError(ExerciseField.FILE, first.code, first.args)
    }

    companion object {
        fun of(exercise: Exercise) = ExerciseForm(
            id = exercise.id,
            name = exercise.name,
            category = exercise.category,
            duration = exercise.duration.format(),
            playStyles = exercise.playStyles.toSet(),
            rubbers = exercise.rubbers.toSet(),
            playerSwitch = exercise.playerSwitch,
            language = exercise.language,
            description = exercise.description.orEmpty(),
            diagram = exercise.diagram,
        )
    }
}

/** A time as typed into an editor: `1:30`, `90s` or `1m30s` (SPEC 6.2). */
internal fun parseTypedDuration(text: String): DurationResult {
    // The notation of the clock, as shown in lists, is accepted as well.
    val clock = Regex("([0-9]+):([0-5][0-9])").matchEntire(text)
    val canonical = if (clock != null) {
        val total = (clock.groupValues[1].toLongOrNull() ?: return DurationResult.OutOfRange) * 60 +
            clock.groupValues[2].toLong()
        "${total}s"
    } else {
        text
    }
    return DurationParser.parse(canonical, DurationRange.TRAINING)
}
