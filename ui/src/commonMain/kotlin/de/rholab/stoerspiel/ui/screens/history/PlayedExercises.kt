// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/**
 * One exercise of a training (SPEC 6.7).
 *
 * @property time as `mm:ss`; `null` if it was not played at all
 * @property finished false if it was not played to its end
 */
data class PlayedExercise(val name: String, val time: String?, val finished: Boolean = true)

/** Number, name and time of every exercise, in the order of the plan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayedExercises(exercises: List<PlayedExercise>, modifier: Modifier = Modifier) {
    val dimensions = StoerspielTheme.dimensions
    val colors = StoerspielTheme.colors
    val typography = StoerspielTheme.typography
    Column(modifier.fillMaxWidth()) {
        exercises.forEachIndexed { index, exercise ->
            HorizontalDivider(color = colors.rule)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = dimensions.space3),
                horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            ) {
                Text(
                    "${index + 1}",
                    Modifier.widthIn(min = 20.dp),
                    style = typography.body,
                    color = if (exercise.time == null) colors.mute else colors.accent,
                )
                // With a long name or large type the time goes below it.
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        exercise.name,
                        Modifier.padding(end = dimensions.space3),
                        style = typography.body,
                        color = if (exercise.time == null) colors.mute else colors.ink,
                    )
                    Text(
                        when {
                            exercise.time == null -> stringResource(Res.string.result_not_played)
                            exercise.finished -> exercise.time
                            else -> stringResource(Res.string.result_unfinished, exercise.time)
                        },
                        style = typography.bodySmall,
                        color = colors.mute,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.rule)
    }
}
