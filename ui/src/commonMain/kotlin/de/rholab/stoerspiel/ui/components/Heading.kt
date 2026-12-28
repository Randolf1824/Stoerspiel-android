// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** A screen reader can jump from heading to heading: for the title of a page, a sheet, a dialog and its sections. */
internal fun Modifier.asHeading(): Modifier = semantics { heading() }
