// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.diagram.short
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** What the lines and short forms mean (SPEC 4.5). */
@Composable
internal fun LegendSheet(onDismiss: () -> Unit) {
    AppSheet(onDismiss) {
        SheetHeader(stringResource(Res.string.legend_title))
        val lines = listOf(
            listOf(Spin.TOP) to Res.string.legend_top,
            listOf(Spin.BACK) to Res.string.legend_back,
            emptyList<Spin>() to Res.string.legend_none,
            listOf(Spin.SIDE) to Res.string.legend_side,
        )
        for ((spin, text) in lines) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpinLine(spin)
                Text(stringResource(text), style = StoerspielTheme.typography.body)
            }
        }
        Explanation(stringResource(Res.string.legend_number))
        Explanation(stringResource(Res.string.legend_badge))
        val names = Hand.entries.map { hand ->
            val name = stringResource(if (hand == Hand.FH) Res.string.hand_fh else Res.string.hand_bh)
            "${stringResource(hand.short)} = $name"
        } + Stroke.entries.map { "${stringResource(it.short)} = ${stringResource(it.label)}" }
        Explanation(names.joinToString("\n"))
    }
}

@Composable
private fun Explanation(text: String) {
    Text(
        text,
        Modifier.padding(top = StoerspielTheme.dimensions.space3),
        style = StoerspielTheme.typography.body,
    )
}
