// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.validation.NOTE_LENGTH
import de.rholab.stoerspiel.core.validation.PARTNER_LENGTH
import de.rholab.stoerspiel.core.validation.isWhiteSpace
import de.rholab.stoerspiel.core.validation.textProblems

enum class HistoryField { PARTNER, NOTE }

/** A problem with one field; [code] and [args] as in `Issue` (SPEC 4.11). */
data class HistoryFormError(val field: HistoryField, val code: String, val args: Map<String, String> = emptyMap())

sealed interface HistoryFormResult {
    /** The texts as they are to be saved; `null` means left out. */
    data class Valid(val partner: String?, val note: String?) : HistoryFormResult

    data class Invalid(val errors: List<HistoryFormError>) : HistoryFormResult
}

/** What the user types about a training, after it or later (SPEC 6.7). [validate] applies the rules of the files. */
data class HistoryForm(val partner: String = "", val note: String = "") {
    fun validate(): HistoryFormResult {
        val cleanPartner = clean(partner)
        val cleanNote = clean(note)
        val errors = textProblems(cleanPartner, PARTNER_LENGTH)
            .map { HistoryFormError(HistoryField.PARTNER, it.code, it.args) } +
            textProblems(cleanNote, NOTE_LENGTH, multiline = true)
                .map { HistoryFormError(HistoryField.NOTE, it.code, it.args) }
        if (errors.isNotEmpty()) return HistoryFormResult.Invalid(errors)
        return HistoryFormResult.Valid(cleanPartner.ifEmpty { null }, cleanNote.ifEmpty { null })
    }

    companion object {
        fun of(entry: HistoryEntry) = HistoryForm(entry.partner.orEmpty(), entry.note.orEmpty())
    }
}

/** Trimmed last: a removed character may have hidden space at the edge. */
private fun clean(text: String): String =
    withoutUnpairedSurrogates(text.replace("\r\n", "\n").replace('\r', '\n')).trim(::isWhiteSpace)

private fun withoutUnpairedSurrogates(text: String): String = buildString(text.length) {
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        // A pair is read as one code point above U+FFFF, so a surrogate here has no partner.
        if (codePoint !in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code) appendCodePoint(codePoint)
        index += Character.charCount(codePoint)
    }
}
