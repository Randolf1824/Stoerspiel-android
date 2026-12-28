// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.diagram

import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.ui.resources.*
import org.jetbrains.compose.resources.StringResource

/** The short forms on the badge of an arrow. */
internal val Hand.short: StringResource
    get() = when (this) {
        Hand.FH -> Res.string.diagram_hand_fh
        Hand.BH -> Res.string.diagram_hand_bh
    }

internal val Stroke.short: StringResource
    get() = when (this) {
        Stroke.SERVE -> Res.string.diagram_stroke_serve
        Stroke.COUNTER -> Res.string.diagram_stroke_counter
        Stroke.FLIP -> Res.string.diagram_stroke_flip
        Stroke.BLOCK -> Res.string.diagram_stroke_block
        Stroke.TOPSPIN -> Res.string.diagram_stroke_topspin
        Stroke.PUSH -> Res.string.diagram_stroke_push
        Stroke.DEFENSE -> Res.string.diagram_stroke_defense
    }
