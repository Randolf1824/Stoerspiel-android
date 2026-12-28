// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * For a page that stays built while it cannot be seen: beside the screen or under another one. While [hidden], a screen
 * reader reaches nothing on it. While [gone] says that nothing of it shows, it is measured but not placed, so that the
 * focus of a keyboard passes over it. Refusing the focus at its edge instead would end the search for the next element.
 *
 * @param gone read while placing; not yet true while the page is still sliding out of sight
 */
fun Modifier.outOfReach(hidden: Boolean, gone: () -> Boolean = { hidden }): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            if (!gone()) placeable.place(0, 0)
        }
    }.then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
