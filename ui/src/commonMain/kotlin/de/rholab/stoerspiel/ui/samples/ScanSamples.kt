// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.ui.screens.scan.CameraAccess
import de.rholab.stoerspiel.ui.screens.scan.ScanNotice
import de.rholab.stoerspiel.ui.screens.scan.ScanUiState

object ScanSamples {
    val parts = ScanUiState(total = 3, received = setOf(0, 1), notice = ScanNotice.OTHER_PLAN)
    val denied = ScanUiState(access = CameraAccess.DENIED)
}
