// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

/** A tick: the option is chosen. */
val CheckIcon: ImageVector by lazy {
    lineIcon("Check") {
        moveTo(4f, 12.5f)
        lineTo(9f, 17.5f)
        lineTo(20f, 6.5f)
    }
}
