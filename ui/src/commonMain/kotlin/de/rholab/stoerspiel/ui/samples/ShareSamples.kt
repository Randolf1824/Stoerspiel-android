// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.ui.screens.share.QrMatrix
import de.rholab.stoerspiel.ui.screens.share.QrShareStatus
import de.rholab.stoerspiel.ui.screens.share.QrShareUiState

object ShareSamples {
    // Only the look of a code; it cannot be read.
    private fun pattern(seed: Int) = QrMatrix(45, BooleanArray(45 * 45) { (it * 31 + it / 45 * seed) % 7 < 3 })

    val parts = QrShareUiState(
        QrShareStatus.READY,
        name = "Vorhand Grundlagen",
        exercises = 6,
        codes = listOf(pattern(3), pattern(5), pattern(11)),
        index = 1,
        file = true,
    )
    val tooLarge = QrShareUiState(QrShareStatus.TOO_LARGE, name = "Vorhand Grundlagen", file = true)
}
