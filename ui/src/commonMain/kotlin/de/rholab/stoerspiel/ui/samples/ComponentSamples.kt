// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.FiguresTable
import de.rholab.stoerspiel.ui.components.MiniTable
import de.rholab.stoerspiel.ui.components.PlanRow
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.TableCard
import de.rholab.stoerspiel.ui.icons.PlayIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** All building blocks with example content, for the desktop preview. */
@Composable
fun ComponentGallery() {
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    val dimensions = StoerspielTheme.dimensions
    val start = stringResource(Res.string.start_training)
    val exercises = pluralStringResource(Res.plurals.exercise_word, 6)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(dimensions.space6),
        verticalArrangement = Arrangement.spacedBy(dimensions.space6),
    ) {
        PrimaryButton(start, {}, Modifier.fillMaxWidth(), icon = PlayIcon)
        TableCard(
            top = {
                Text(
                    stringResource(Res.string.plan_card_label).uppercase(),
                    color = colors.tableMute,
                    style = typography.label,
                )
                Text("Vorhand Grundlagen", Modifier.padding(top = dimensions.space2), style = typography.cardTitle)
                Text(
                    "6 $exercises · 47 min",
                    Modifier.padding(top = 6.dp),
                    color = colors.tableMute,
                    style = typography.bodySmall,
                )
            },
            bottom = {
                PrimaryButton(start, {}, Modifier.fillMaxWidth(), icon = PlayIcon, onTable = true)
            },
        )
        FiguresTable(
            figure = "47:30",
            figureLabel = stringResource(Res.string.plan_total),
            details = listOf("6" to exercises, "4" to pluralStringResource(Res.plurals.break_word, 4)),
        )
        Column {
            PlanRow("Aufschlag & Rückschlag", "5 $exercises · 35 min", onClick = {}, leading = { MiniTable() })
            PlanRow(
                "Falkenberg",
                "Technik · A ⇄ B",
                divider = false,
                leading = { Text("2", color = colors.accent, style = typography.index) },
                trailing = { Text("10:00", style = typography.body) },
            )
        }
    }
}
