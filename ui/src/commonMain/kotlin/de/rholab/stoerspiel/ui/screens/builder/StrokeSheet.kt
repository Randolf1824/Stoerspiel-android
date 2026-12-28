// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import de.rholab.stoerspiel.core.diagram.Bounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.model.Hand
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.Segments
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Hand and stroke of one box on the table (SPEC 6.3). With [index] `null` it is a new one, which is only placed with
 * "Apply"; at least one of the two has to be chosen.
 */
@Composable
internal fun StrokeSheet(edit: DiagramEdit, index: Int?, view: Bounds, onEdit: (DiagramEdit) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val old = index?.let { edit.diagram.strokes.getOrNull(it) ?: return }
    var hand by rememberSaveable(index, edit.placing) { mutableStateOf(old?.hand) }
    var stroke by rememberSaveable(index, edit.placing) { mutableStateOf(old?.stroke) }
    var pos by remember(index, edit.placing) { mutableStateOf(old?.pos ?: edit.placing) }
    // The sheet reports its closing also after "Apply" or "Delete"; that must not undo them.
    var finished by remember(index, edit.placing) { mutableStateOf(false) }
    fun finish(result: DiagramEdit) {
        finished = true
        onEdit(result)
    }

    AppSheet(onDismiss = { if (!finished) onEdit(edit.select(null)) }) { closer ->
        SheetHeader(stringResource(Res.string.stroke_title))
        Label(stringResource(Res.string.arrow_hand))
        // A second tap on the chosen hand takes it away again: the hand is optional.
        Segments(
            listOf(stringResource(Res.string.hand_fh), stringResource(Res.string.hand_bh)),
            selected = hand?.ordinal ?: -1,
            onSelect = { chosen -> hand = Hand.entries[chosen].takeIf { it != hand } },
        )
        Label(stringResource(Res.string.arrow_stroke))
        for (choice in listOf(null) + Stroke.entries) {
            StrokeRow(choice, chosen = choice == stroke) { stroke = choice }
        }
        PositionSection {
            PositionSteps(stringResource(Res.string.position_stroke)) { by ->
                pos = pos?.let { edit.shiftedStroke(it, by, view) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (index != null) {
                OutlineIconButton(
                    BinIcon,
                    stringResource(Res.string.stroke_delete),
                    { closer.close { finish(edit.delete(DiagramItem.StrokeItem(index))) } },
                    Modifier.size(56.dp),
                )
            }
            PrimaryButton(
                stringResource(Res.string.entry_apply),
                {
                    closer.close {
                        finish(
                            if (index == null) {
                                edit.copy(placing = pos).addStroke(hand, stroke)
                            } else {
                                edit.changeStroke(index, hand, stroke, pos).select(null)
                            },
                        )
                    }
                },
                Modifier.weight(1f),
                enabled = hand != null || stroke != null,
                haptic = HapticFeedbackType.Confirm,
            )
        }
    }
}

@Composable
private fun StrokeRow(stroke: Stroke?, chosen: Boolean, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(
                selected = chosen,
                interactionSource = null,
                indication = RowPressIndication,
                role = Role.RadioButton,
                onClick = onChoose,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(stroke?.label ?: Res.string.arrow_not_given),
            Modifier.weight(1f),
            style = StoerspielTheme.typography.body,
        )
        if (chosen) Icon(CheckIcon, contentDescription = null, Modifier.size(22.dp))
    }
}
