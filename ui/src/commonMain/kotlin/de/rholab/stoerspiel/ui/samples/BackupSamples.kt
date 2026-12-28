// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.ui.screens.history.BackupError
import de.rholab.stoerspiel.ui.screens.history.BackupStep
import de.rholab.stoerspiel.ui.screens.history.BackupUiState
import de.rholab.stoerspiel.ui.screens.history.BackupWork
import de.rholab.stoerspiel.ui.screens.history.LogAccess

object BackupSamples {
    val menu = BackupUiState(1, "training-log-2026-12-18")

    val empty = menu.copy(log = LogAccess.EMPTY)

    val exporting = menu.copy(work = BackupWork.EXPORTING)

    val exportFailed = menu.copy(error = BackupError.EXPORT_FAILED)

    val replace = menu.copy(replace = true)

    val files = menu.copy(
        step = BackupStep.Files(List(24) { "training-log-2026-11-${(30 - it).toString().padStart(2, '0')}.json" }),
    )

    val noFiles = menu.copy(step = BackupStep.Files())

    val folderFailed = menu.copy(step = BackupStep.Files(null))

    val preview = menu.copy(step = BackupStep.Preview("training-log-2026-12-18.json", 12, 31))

    val previewWithWarnings = menu.copy(
        step = BackupStep.Preview(
            "training-log-2026-12-18.json",
            12,
            31,
            List(1000) {
                Issue(
                    "schema.unknown_field",
                    "entries[$it].mood",
                    line = 9 + it * 16,
                    column = 7,
                    severity = Severity.WARNING,
                    args = mapOf("field" to "mood"),
                )
            },
        ),
    )

    val nothingNew = menu.copy(step = BackupStep.Preview("training-log-2026-12-18.json", 0, 43))

    val refused = menu.copy(
        step = BackupStep.Refused(
            "training-log-2026-12-18.json",
            listOf(
                Issue(
                    "duration.out_of_range",
                    "entries[0].total_duration",
                    line = 11,
                    column = 25,
                    args = mapOf("min" to "0s", "max" to "1440m"),
                ),
                Issue("schema.missing_field", "entries[2]", line = 38, column = 5, args = mapOf("field" to "uuid")),
            ),
        ),
    )
}
