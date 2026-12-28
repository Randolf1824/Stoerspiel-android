// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.history

import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity

sealed interface HistoryExport {
    /** The content of both files. */
    class Ready(val json: ByteArray, val csv: ByteArray) : HistoryExport

    /** The log does not fit into one file (SPEC 4.9). Nothing may be written. */
    data object TooLarge : HistoryExport

    /**
     * An entry breaks a rule of SPEC 5.3, which the app never lets happen. Nothing may be written.
     *
     * @property issues empty if a text cannot be written at all
     */
    data class Refused(val issues: List<Issue>) : HistoryExport
}

/** The whole log as files (SPEC 5.2). The JSON file is read again to be sure that an import would accept it. */
fun exportHistory(entries: List<HistoryEntry>, exportedAt: Timestamp): HistoryExport {
    val sorted = entries.sortedWith(HISTORY_ORDER)
    val json = try {
        JsonEmitter.write(History(exportedAt, sorted), JsonStyle.FILE).encodeToByteArray()
    } catch (_: IllegalArgumentException) {
        // A control character or half a surrogate pair.
        return HistoryExport.Refused(emptyList())
    }
    return when (val result = SafeImporter.read(json.inputStream(), DocumentKind.HISTORY)) {
        is ImportResult.Accepted -> HistoryExport.Ready(json, historyCsv(sorted).encodeToByteArray())
        is ImportResult.Rejected -> {
            val errors = result.issues.filter { it.severity == Severity.ERROR }
            if (errors.any(::isTooLarge)) HistoryExport.TooLarge else HistoryExport.Refused(errors)
        }
    }
}

/** Too many exercises within one training are not a matter of the size of the log. */
private fun isTooLarge(issue: Issue) =
    issue.code == "security.too_large" || issue.code == "security.too_many" && issue.path == "entries"
