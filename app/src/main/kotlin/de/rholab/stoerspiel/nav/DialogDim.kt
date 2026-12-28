// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/** Lets the dim of the dialog window follow the movement of the dialog, instead of the window's own animation. */
@Composable
internal fun DialogDim(amount: () -> Float) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    LaunchedEffect(window) {
        window.setWindowAnimations(0)
        snapshotFlow(amount).collect(window::setDimAmount)
    }
}
