// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

/**
 * A part of a form that is scrolled into view after a refused save, so that its message is not missed.
 *
 * @param refused counts the refused saves; each new one scrolls again
 * @param wanted this part holds the first error
 */
@Composable
internal fun ShownWhenRefused(refused: Int, wanted: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(refused) {
        if (refused > 0 && wanted) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            // The message has to be laid out before it can be shown.
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    // The spacing of the form around it, for the parts of a field that do not come in a column of their own.
    Column(
        Modifier.bringIntoViewRequester(requester),
        verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        content = content,
    )
}
