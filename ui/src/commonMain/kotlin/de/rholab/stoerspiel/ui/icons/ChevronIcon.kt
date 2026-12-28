// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

/** Points to the right: the row opens a choice. */
val ChevronIcon: ImageVector by lazy {
    lineIcon("Chevron") {
        moveTo(9f, 5f)
        lineTo(16f, 12f)
        lineTo(9f, 19f)
    }
}
