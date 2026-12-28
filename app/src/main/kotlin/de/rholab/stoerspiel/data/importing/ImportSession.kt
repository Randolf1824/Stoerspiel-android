// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.importing

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.validation.Issue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where an import comes from, which the preview says. */
sealed interface ImportSource {
    data class Qr(val parts: Int) : ImportSource

    /** @property name as the sender calls the file; only for display */
    data class File(val name: String?) : ImportSource

    /** The starter set, which never replaces a file (SPEC 6.9). */
    data object Examples : ImportSource
}

/** Something that waits for the user to look at it. Its documents have been through the `SafeImporter`. */
sealed interface Incoming {
    val source: ImportSource

    data class Documents(
        override val source: ImportSource,
        val exercises: List<Exercise>,
        val plans: List<Plan>,
        val warnings: List<Issue> = emptyList(),
    ) : Incoming

    data class Refused(override val source: ImportSource, val issues: List<Issue>) : Incoming
}

/**
 * The bridge from where data comes in (scanner, a file another app hands over, the settings) to the preview. Only
 * results of the `SafeImporter` pass through, never the data itself.
 */
class ImportSession {
    private val mutableState = MutableStateFlow<Incoming?>(null)
    val state: StateFlow<Incoming?> = mutableState.asStateFlow()

    fun offer(source: ImportSource, result: ImportResult) {
        mutableState.value = when (result) {
            is ImportResult.Rejected -> Incoming.Refused(source, result.issues)
            is ImportResult.Accepted -> when (val document = result.document) {
                is Bundle ->
                    Incoming.Documents(source, document.exercises, listOf(document.plan), result.warnings)
                is Exercise -> Incoming.Documents(source, listOf(document), emptyList(), result.warnings)
                // Every way in asks the importer for one of the two.
                else -> Incoming.Refused(source, listOf(Issue("schema.wrong_kind")))
            }
        }
    }

    fun offer(incoming: Incoming) {
        mutableState.value = incoming
    }

    fun clear() {
        mutableState.value = null
    }
}
