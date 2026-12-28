// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

import de.rholab.stoerspiel.core.importing.ImportItem
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.validation.Issue

enum class ImportOrigin { QR, FILE, EXAMPLES }

enum class ImportStatus {
    LOADING,
    READY,

    /** Everything is there already, so there is nothing to do. */
    NOTHING_NEW,

    /** The data was not accepted (SPEC 4.9). */
    REFUSED,
}

enum class ImportError { CHANGED, FAILED, FAILED_PARTLY }

/**
 * The preview before an import (SPEC 4.9).
 *
 * @property title the name of the plan; `null` for the examples
 * @property parts the number of QR codes the plan came in
 * @property added objects that are written as new ones, without asking
 * @property warnings what the import drops or ignores
 */
data class ImportUiState(
    val status: ImportStatus,
    val origin: ImportOrigin = ImportOrigin.QR,
    val parts: Int = 1,
    val fileName: String? = null,
    val title: String? = null,
    val exercises: Int = 0,
    val added: Int = 0,
    val conflicts: List<ImportItem> = emptyList(),
    val warnings: List<Issue> = emptyList(),
    val issues: List<Issue> = emptyList(),
    val busy: Boolean = false,
    val error: ImportError? = null,
)

sealed interface ImportAction {
    data class Choose(val key: ItemKey, val resolution: Resolution) : ImportAction

    data object Confirm : ImportAction

    /** Leaves without taking anything over. */
    data object Close : ImportAction
}
