// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.library

import androidx.compose.runtime.Composable
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.errorMessage
import org.jetbrains.compose.resources.stringResource

/**
 * The text for an error in a file (SPEC 4.9, 4.11). The arguments are masked already (SPEC 4.8). What the editors
 * report with the same words comes from their texts.
 */
@Composable
internal fun fileMessage(code: String, args: Map<String, String>): String {
    fun arg(name: String) = args[name].orEmpty()
    return when (code) {
        "duration.syntax" -> stringResource(Res.string.file_duration_syntax)
        "security.too_large" ->
            stringResource(Res.string.file_too_large, ((arg("limit").toLongOrNull() ?: 0L) / 1024).toString())
        "json.syntax" -> stringResource(Res.string.file_json_syntax)
        "json.encoding" -> stringResource(Res.string.file_json_encoding)
        "json.root_not_object" -> stringResource(Res.string.file_root_not_object)
        "json.null_forbidden" -> stringResource(Res.string.file_null)
        "json.not_integer" -> stringResource(Res.string.file_not_integer)
        "json.int_out_of_range" -> stringResource(Res.string.file_int_range)
        "security.duplicate_key" -> stringResource(Res.string.file_duplicate_key)
        "security.depth_exceeded" -> stringResource(Res.string.file_depth)
        "security.too_many" -> stringResource(Res.string.error_too_many, arg("limit"))
        "schema.missing_field" -> stringResource(Res.string.file_missing_field, arg("field"))
        "schema.wrong_type" -> stringResource(Res.string.file_wrong_type, word(arg("expected")))
        "schema.unknown_field" -> stringResource(Res.string.file_unknown_field, arg("field"))
        "schema.unsupported_format" -> stringResource(Res.string.file_format, arg("found"))
        "schema.wrong_kind" -> stringResource(Res.string.file_kind, word(arg("expected")), word(arg("found")))
        "value.unknown_enum" -> stringResource(Res.string.file_unknown_value, arg("value"))
        "value.duplicate_enum" -> stringResource(Res.string.file_duplicate_value, arg("value"))
        "value.out_of_range" -> stringResource(Res.string.file_value_range, arg("min"), arg("max"))
        "array.empty" -> stringResource(Res.string.file_array_empty)
        "id.filename_mismatch" -> stringResource(Res.string.file_name_mismatch, arg("id"))
        "point.invalid" -> stringResource(Res.string.file_point)
        "spin.conflict" -> stringResource(Res.string.file_spin)
        "ref.unresolved" -> stringResource(Res.string.file_unresolved, arg("id"))
        "bundle.duplicate_id" -> stringResource(Res.string.file_duplicate_id, arg("id"))
        "bundle.unused_exercise" -> stringResource(Res.string.file_unused_exercise, arg("id"))
        "plan.pause_after_last" -> stringResource(Res.string.plan_pause_ignored)
        "share.corrupt" -> stringResource(Res.string.file_share_corrupt)
        "file.unreadable" -> stringResource(Res.string.file_unreadable)
        "schedule.unknown_day" -> stringResource(Res.string.file_unknown_day, arg("day"))
        // The rest reads the same in an editor; a code nobody knows is shown as it is.
        else -> errorMessage(code, args)
    }
}

/** The word for a JSON type or a `kind` (SPEC 4.11); anything else, such as an unknown `kind`, stays as it is. */
@Composable
private fun word(value: String): String {
    val resource = when (value) {
        "object" -> Res.string.word_object
        "array" -> Res.string.word_array
        "string" -> Res.string.word_string
        "integer" -> Res.string.word_integer
        "boolean" -> Res.string.word_boolean
        "exercise" -> Res.string.word_exercise
        "plan" -> Res.string.word_plan
        "bundle" -> Res.string.word_bundle
        "history" -> Res.string.word_history
        "schedule" -> Res.string.schedule_title
        else -> return value
    }
    return stringResource(resource)
}
