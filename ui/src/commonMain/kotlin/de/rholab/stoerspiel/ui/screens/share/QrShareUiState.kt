// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

/** The modules of one QR code, without the quiet zone. */
class QrMatrix(val size: Int, private val dark: BooleanArray) {
    init {
        require(dark.size == size * size)
    }

    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]
}

enum class QrShareStatus { LOADING, READY, TOO_LARGE, MISSING }

/** @property index of the code that is shown, from 0 */
data class QrShareUiState(
    val status: QrShareStatus,
    val name: String = "",
    val exercises: Int = 0,
    val codes: List<QrMatrix> = emptyList(),
    val index: Int = 0,
    val auto: Boolean = true,
    /** The plan can be sent as a file: it is within the limit of a bundle. */
    val file: Boolean = false,
    /** One exercise is shared, not a plan. */
    val single: Boolean = false,
)

sealed interface QrShareAction {
    data object Close : QrShareAction

    data object Previous : QrShareAction

    data object Next : QrShareAction

    data class Auto(val on: Boolean) : QrShareAction

    data object ShareFile : QrShareAction
}
