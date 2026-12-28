// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.exercise

import androidx.compose.runtime.Composable
import de.rholab.stoerspiel.core.editing.FormError
import de.rholab.stoerspiel.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The text for an error of the editor; a code without a text of its own is shown as it is. */
@Composable
internal fun FormError.message(): String = errorMessage(code, args)

/** The text for the code of an error (SPEC 4.11) with its arguments; shared by the editors. */
@Composable
internal fun errorMessage(code: String, args: Map<String, String>): String {
    fun arg(name: String) = args[name].orEmpty()
    return when (code) {
        "string.length" -> stringResource(Res.string.error_string_length, arg("min"), arg("max"))
        "string.blank" -> stringResource(Res.string.error_blank)
        "security.control_char" -> stringResource(Res.string.error_control_char)
        "security.bidi_char" -> stringResource(Res.string.error_bidi_char)
        "id.invalid" -> stringResource(Res.string.error_id_invalid)
        "id.taken" -> stringResource(Res.string.error_id_taken)
        "name.taken" -> stringResource(Res.string.error_name_taken)
        "name.taken" -> stringResource(Res.string.error_name_taken)
        "duration.syntax" -> stringResource(Res.string.error_duration_syntax)
        "duration.out_of_range" -> stringResource(Res.string.error_duration_range, arg("min"), arg("max"))
        "schema.missing_field" -> stringResource(Res.string.error_category_missing)
        "array.empty" -> stringResource(Res.string.error_array_empty)
        "security.too_many" -> stringResource(Res.string.error_too_many, arg("limit"))
        "security.too_large" ->
            stringResource(Res.string.error_too_large, ((arg("limit").toLongOrNull() ?: 0L) / 1024).toString())
        "uuid.invalid" -> stringResource(Res.string.error_uuid_invalid)
        "timestamp.invalid" -> stringResource(Res.string.error_timestamp_invalid)
        "history.duplicate_uuid" -> stringResource(Res.string.error_duplicate_uuid, arg("uuid"))
        else -> stringResource(Res.string.error_other, code)
    }
}
