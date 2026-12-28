// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.scan

/** `ASK`: the permission is not there and can be asked for; `DENIED`: the user has refused it; `NONE`: no camera. */
enum class CameraAccess { GRANTED, ASK, DENIED, NONE }

enum class ScanNotice { NOT_A_CODE, BROKEN, OTHER_PLAN }

/**
 * @property total parts of the export, 0 as long as none was seen
 * @property received the indices of the parts that were seen, from 0
 */
data class ScanUiState(
    val total: Int = 0,
    val received: Set<Int> = emptySet(),
    val notice: ScanNotice? = null,
    val done: Boolean = false,
    val access: CameraAccess = CameraAccess.GRANTED,
)

sealed interface ScanAction {
    data object Cancel : ScanAction

    /** Forgets the parts, to scan another plan. */
    data object Restart : ScanAction

    data object Allow : ScanAction

    data object OpenSettings : ScanAction

    data object OpenFile : ScanAction
}
