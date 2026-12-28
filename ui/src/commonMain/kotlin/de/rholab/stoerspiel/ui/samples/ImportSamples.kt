// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.importing.ImportItem
import de.rholab.stoerspiel.core.importing.ImportType
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.ItemState
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.ui.screens.share.ImportOrigin
import de.rholab.stoerspiel.ui.screens.share.ImportStatus
import de.rholab.stoerspiel.ui.screens.share.ImportUiState

object ImportSamples {
    private fun conflict(type: ImportType, id: String, name: String, resolution: Resolution) = ImportItem(
        ItemKey(type, id),
        name,
        ItemState.CONFLICT,
        Resolution.entries.filter { type == ImportType.EXERCISE || it != Resolution.SKIP },
        resolution,
        id,
    )

    val conflicts = ImportUiState(
        ImportStatus.READY,
        parts = 3,
        title = "Vorhand Grundlagen",
        exercises = 6,
        added = 4,
        conflicts = listOf(
            conflict(ImportType.EXERCISE, "falkenberg", "Falkenberg", Resolution.KEEP_BOTH),
            conflict(ImportType.EXERCISE, "schupf", "Schupf – Topspin", Resolution.SKIP),
        ),
        warnings = listOf(
            Issue(
                "schema.unknown_field",
                "diagram.arrows[1].speed",
                severity = Severity.WARNING,
                args = mapOf("field" to "speed"),
            ),
        ),
    )

    val refused = ImportUiState(
        ImportStatus.REFUSED,
        origin = ImportOrigin.FILE,
        fileName = "plan-jonas.json",
        issues = listOf(Issue("ref.unresolved", "plan.entries[3].exercise", 14, 9, args = mapOf("id" to "konter-rh"))),
    )
}
