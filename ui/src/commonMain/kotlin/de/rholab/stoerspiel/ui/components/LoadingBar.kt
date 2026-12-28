// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme

// How much of the bar is filled where nothing may move.
private const val STILL = 0.35f

/** Ladebalken of the design system for imports and exports: [text] says what is happening, below it an endless bar. */
@Composable
fun LoadingBar(text: String, modifier: Modifier = Modifier) {
    val colors = StoerspielTheme.colors
    val dimensions = StoerspielTheme.dimensions
    val still = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    // The text already says it, so the bar itself is nothing for a screen reader.
    val bar = Modifier.fillMaxWidth().height(3.dp).clearAndSetSemantics {}
    Column(
        modifier.fillMaxWidth().padding(vertical = dimensions.space3).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(dimensions.space3),
    ) {
        Text(text, style = StoerspielTheme.typography.bodySmall)
        if (still) {
            LinearProgressIndicator({ STILL }, bar, colors.ink, colors.rule, StrokeCap.Round, 0.dp) {}
        } else {
            LinearProgressIndicator(bar, colors.ink, colors.rule, StrokeCap.Round, 0.dp)
        }
    }
}
