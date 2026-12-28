// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.preview.PlanPreviewUiState
import de.rholab.stoerspiel.ui.screens.preview.PreviewRow

object PlanPreviewSamples {
    val basics = PlanPreviewUiState(
        EditorStatus.READY,
        name = "Forehand basics",
        description = "Clean forehand from warm-up to free play. For two players at one table.",
        // 3 countdowns of 5 s + 10:00 + 8:00 + 12:00 + the pause of 1:00
        total = "31:15",
        pauses = 1,
        rows = listOf(
            PreviewRow(1, "Warm-up diagonal", "10:00", switch = true, pause = "01:00"),
            PreviewRow(2, "Falkenberg", "08:00"),
            PreviewRow(3, "Push and topspin", "12:00"),
        ),
        countdownSeconds = 5,
    )

    val missing = basics.copy(
        rows = basics.rows.dropLast(1) + PreviewRow(3, "push-topspin", duration = null),
        totalComplete = false,
    )
}
