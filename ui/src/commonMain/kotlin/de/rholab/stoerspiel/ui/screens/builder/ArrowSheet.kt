// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.builder

import de.rholab.stoerspiel.core.diagram.Bounds
import de.rholab.stoerspiel.core.diagram.Grip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import de.rholab.stoerspiel.ui.components.feltToggle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.diagram.DiagramItem
import de.rholab.stoerspiel.core.diagram.ballLabel
import de.rholab.stoerspiel.core.model.Arrow
import de.rholab.stoerspiel.core.model.Point
import de.rholab.stoerspiel.core.model.Spin
import de.rholab.stoerspiel.core.model.Stroke
import de.rholab.stoerspiel.core.model.LAST_BALL
import de.rholab.stoerspiel.core.model.balls
import de.rholab.stoerspiel.core.model.withBalls
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.AppSwitch
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.icons.BinIcon
import de.rholab.stoerspiel.ui.screens.exercise.StepButton
import de.rholab.stoerspiel.ui.icons.CheckIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val Stroke.label: StringResource
    get() = when (this) {
        Stroke.SERVE -> Res.string.stroke_serve
        Stroke.COUNTER -> Res.string.stroke_counter
        Stroke.FLIP -> Res.string.stroke_flip
        Stroke.BLOCK -> Res.string.stroke_block
        Stroke.TOPSPIN -> Res.string.stroke_topspin
        Stroke.PUSH -> Res.string.stroke_push
        Stroke.DEFENSE -> Res.string.stroke_defense
    }

internal val Spin.label: StringResource
    get() = when (this) {
        Spin.TOP -> Res.string.spin_top
        Spin.BACK -> Res.string.spin_back
        Spin.SIDE -> Res.string.spin_side
    }

/**
 * The settings of one arrow (SPEC 6.3). What is chosen counts only with "Apply", as one step; closing the sheet in
 * any other way drops it and keeps the arrow.
 */
@Composable
internal fun ArrowSheet(edit: DiagramEdit, index: Int, view: Bounds, onEdit: (DiagramEdit) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    var draft by remember(index) { mutableStateOf(edit) }
    // The sheet reports its closing also after "Apply" or "Delete"; that must not undo them.
    var finished by remember(index) { mutableStateOf(false) }
    val arrow = draft.diagram.arrows.getOrNull(index) ?: return
    fun change(changed: (Arrow) -> Arrow) {
        draft = draft.changeArrow(index, changed)
    }
    fun finish(result: DiagramEdit) {
        finished = true
        onEdit(result)
    }

    AppSheet(onDismiss = { if (!finished) onEdit(edit.select(null)) }) { closer ->
        SheetHeader(
            title = arrow.n?.let { stringResource(Res.string.arrow_title, checkNotNull(arrow.ballLabel())) }
                ?: stringResource(Res.string.arrow_title_plain),
            meta = stringResource(Res.string.arrow_player, playerAt(arrow.from)),
        )
        if (arrow.n == null) {
            TimesRow(arrow.times) { by -> change { it.copy(times = (it.times + by).coerceIn(1, MAX_TIMES)) } }
        } else {
            BallNumbers(arrow.balls(), draft.diagram.arrows.flatMap { it.balls() }.max()) { number ->
                val balls = arrow.balls()
                val next = if (number in balls) balls - number else balls + number
                // One stays: an arrow in a numbered drawing is some ball.
                if (next.size in 1..MAX_TIMES) change { it.withBalls(next) }
            }
        }
        BothRow(arrow.both) { on -> change { it.copy(both = on) } }

        Label(stringResource(Res.string.arrow_spin))
        Row(horizontalArrangement = Arrangement.spacedBy(dimensions.space2)) {
            for (spin in Spin.entries) {
                SpinChip(spin, spin in arrow.spin, Modifier.weight(1f)) {
                    draft = draft.toggleSpin(index, spin)
                }
            }
        }
        Text(
            stringResource(Res.string.spin_exclusive),
            Modifier.padding(top = dimensions.space1),
            color = StoerspielTheme.colors.mute,
            style = StoerspielTheme.typography.meta,
        )

        PositionSection {
            for ((grip, name) in listOf(Grip.FROM to Res.string.position_start, Grip.TO to Res.string.position_end)) {
                PositionSteps(stringResource(name)) { by ->
                    draft = draft.move(DiagramItem.ArrowItem(index), grip, by, view)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlineIconButton(
                BinIcon,
                stringResource(Res.string.arrow_delete),
                { closer.close { finish(edit.delete(DiagramItem.ArrowItem(index))) } },
                Modifier.size(56.dp),
            )
            PrimaryButton(
                stringResource(Res.string.entry_apply),
                { closer.close { finish(edit.changeArrow(index) { arrow }.select(null)) } },
                Modifier.weight(1f),
                haptic = HapticFeedbackType.Confirm,
            )
        }
    }
}

private const val MAX_TIMES = 10
private const val MIN_OFFERED = 6

/** Which balls of the exercise fly along this arrow; several can be chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BallNumbers(chosen: List<Int>, highest: Int, onToggle: (Int) -> Unit) {
    val colors = StoerspielTheme.colors
    val shape = StoerspielTheme.shape
    val space = StoerspielTheme.dimensions.space2
    Label(stringResource(Res.string.arrow_balls))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(space), verticalArrangement = Arrangement.spacedBy(space)) {
        for (number in 1..minOf(maxOf(MIN_OFFERED, highest + 2), LAST_BALL)) {
            val on = number in chosen
            val name = stringResource(Res.string.arrow_ball, number)
            Box(
                Modifier.size(StoerspielTheme.dimensions.touchMin)
                    .clip(shape)
                    .background(if (on) colors.buttonBg else Color.Transparent)
                    .border(1.dp, if (on) colors.buttonBg else colors.rule, shape)
                    .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle(number) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    number.toString(),
                    Modifier.clearAndSetSemantics {},
                    color = if (on) colors.buttonFg else colors.ink,
                    style = StoerspielTheme.typography.counter,
                )
            }
        }
    }
}

/** How often the arrow is played one after the other, as a counter `– 2× +`. */
@Composable
private fun TimesRow(times: Int, onStep: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.arrow_times), Modifier.weight(1f), style = StoerspielTheme.typography.body)
        StepButton("−", stringResource(Res.string.arrow_times_less), enabled = times > 1) { onStep(-1) }
        Text(
            "$times×",
            Modifier.widthIn(min = 56.dp),
            textAlign = TextAlign.Center,
            style = StoerspielTheme.typography.counter,
        )
        StepButton("+", stringResource(Res.string.arrow_times_more), enabled = times < MAX_TIMES) { onStep(1) }
    }
}

private fun playerAt(point: Point) = if (point.y > 0) "B" else "A"

/** Switches the second head, like "players swap" in the editors. */
@Composable
private fun BothRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(on, null, RowPressIndication, role = Role.Switch, onValueChange = feltToggle(onChange)),
        horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.arrow_both), Modifier.weight(1f), style = StoerspielTheme.typography.body)
        AppSwitch(on)
    }
}

@Composable
internal fun Label(text: String) {
    Text(
        text.uppercase(),
        Modifier.padding(top = 16.dp, bottom = StoerspielTheme.dimensions.space2),
        color = StoerspielTheme.colors.mute,
        style = StoerspielTheme.typography.label,
    )
}

/** SchnittChip of the design system: a border and a tick, not a filling; never bold (design-projekt.md). */
@Composable
private fun SpinChip(spin: Spin, on: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = StoerspielTheme.colors
    val shape = StoerspielTheme.shape
    Column(
        modifier.heightIn(min = StoerspielTheme.dimensions.controlHeight)
            .clip(shape)
            .border(if (on) 1.5.dp else 1.dp, if (on) colors.ink else colors.rule, shape)
            .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(StoerspielTheme.dimensions.space2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space1, Alignment.CenterVertically),
    ) {
        SpinLine(listOf(spin))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (on) Icon(CheckIcon, contentDescription = null, Modifier.padding(end = 4.dp).size(14.dp))
            Text(stringResource(spin.label), style = StoerspielTheme.typography.bodySmall)
        }
    }
}
