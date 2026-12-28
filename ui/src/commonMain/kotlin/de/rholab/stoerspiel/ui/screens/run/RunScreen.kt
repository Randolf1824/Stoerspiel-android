// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.run

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import de.rholab.stoerspiel.ui.theme.StoerspielMotion
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import de.rholab.stoerspiel.ui.icons.WarningIcon
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.core.sequencer.Player
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppSheet
import de.rholab.stoerspiel.ui.components.DialogAction
import de.rholab.stoerspiel.ui.components.LeftHandedSwitches
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.diagram.DiagramView
import de.rholab.stoerspiel.ui.icons.PauseIcon
import de.rholab.stoerspiel.ui.icons.PlayIcon
import de.rholab.stoerspiel.ui.icons.RestartIcon
import de.rholab.stoerspiel.ui.icons.SkipIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.builder.LegendSheet
import de.rholab.stoerspiel.ui.screens.library.label
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal const val RUN_DIAGRAM = "run-diagram"

/** The timer (SPEC 6.5). */
@Composable
fun RunScreen(state: RunUiState, onAction: (RunAction) -> Unit) {
    var far by rememberSaveable { mutableStateOf(false) }
    var stopAsked by rememberSaveable { mutableStateOf(false) }
    var legend by rememberSaveable { mutableStateOf(false) }
    val colors = StoerspielTheme.colors
    // A surface, so that the text has the ink of the mode wherever the screen is put.
    Surface(Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.ink) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            when {
                far -> Far(state, onAction) { far = false }
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth > maxHeight
                    val parts = Parts(state, onAction, wide, { stopAsked = true }, { far = true }, { legend = true })
                    if (wide) parts.Wide() else parts.Tall()
                }
            }
        }
    }
    AppDialog(
        title = stringResource(Res.string.run_stop_title),
        onDismissRequest = { stopAsked = false },
        confirm = DialogAction(stringResource(Res.string.run_stop), {
            stopAsked = false
            onAction(RunAction.Stop)
        }),
        dismiss = DialogAction(stringResource(Res.string.run_keep_going), { stopAsked = false }),
        visible = stopAsked,
    ) {
        Text(stringResource(Res.string.run_stop_text, state.number, state.count))
    }
    if (legend) LegendSheet { legend = false }
}

/** The pieces of the screen, which portrait and landscape arrange differently. */
private class Parts(
    val state: RunUiState,
    val onAction: (RunAction) -> Unit,
    /** Turned sideways there is less height. */
    val wide: Boolean,
    val stop: () -> Unit,
    val far: () -> Unit,
    val legend: () -> Unit,
) {
    @Composable
    fun Tall() {
        val dimensions = StoerspielTheme.dimensions
        // It grows with the system font size only up to 120 sp (design system, Sonderfälle).
        // Said in dp: Android 14 and later scale large sizes much less than the factor of the system font size.
        val time = with(LocalDensity.current) { minOf(TALL_TIME * fontScale, TALL_TIME_MAX).dp.toSp() }
        Column(Modifier.fillMaxSize().padding(horizontal = dimensions.space6)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Header()
                Notice()
                Middle(time)
                val drawing = Modifier.width(170.dp).height(264.dp)
                if (LocalDensity.current.fontScale > LARGE_TYPE) {
                    // Beside the drawing the words would be broken: what comes stands below it.
                    Drawing(Modifier.padding(top = dimensions.space5).then(drawing).align(Alignment.CenterHorizontally))
                    Next(Modifier.padding(vertical = dimensions.space3))
                } else {
                    Row(
                        Modifier.padding(top = dimensions.space5, bottom = dimensions.space3),
                        horizontalArrangement = Arrangement.spacedBy(dimensions.space4),
                    ) {
                        Drawing(drawing)
                        Next(Modifier.weight(1f))
                    }
                }
                LeftHanded()
            }
            Controls(Modifier.padding(vertical = dimensions.space4))
        }
    }

    @Composable
    fun Wide() {
        val dimensions = StoerspielTheme.dimensions
        Row(
            Modifier.fillMaxSize().padding(dimensions.space4),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space5),
        ) {
            // The hint stands below the drawing, so that it never pushes the time out of the window. With large type it
            // needs the width of the other side and follows the time there.
            val large = LocalDensity.current.fontScale > LARGE_TYPE
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Drawing(Modifier.weight(1f).fillMaxWidth())
                if (!large) Notice()
            }
            BoxWithConstraints(Modifier.weight(1.4f).fillMaxHeight()) {
                // As large as in the design system, smaller in a small window. It is fitted to the window, so it must
                // not follow the system font size.
                val pause = state.phase == RunPhase.PAUSE
                // In a pause the exercise that comes has to fit below.
                val largest = if (pause) WIDE_PAUSE_TIME else WIDE_TIME
                // The lines above and below the time and the controls keep their room, so that none is half hidden.
                // With large type the line below is left out anyway.
                val scale = LocalDensity.current.fontScale
                val room = if (pause || scale > LARGE_TYPE) {
                    largest
                } else {
                    maxHeight.value - WIDE_FIXED - WIDE_TEXT * scale
                }
                val size = minOf(largest, room, maxHeight.value * 0.42f, maxWidth.value / 2.8f)
                val time = with(LocalDensity.current) { size.dp.toSp() }
                // The next exercise stands beside the controls only where Pause keeps room for its word.
                val beside = !pause && maxWidth >= CONTROLS_WIDTH + PAUSE_WIDTH * scale + NEXT_WIDTH
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Header()
                        Middle(time)
                        if (large) Notice()
                        // In a pause there is a description to read; it needs the width.
                        if (!beside) Next(Modifier.padding(top = dimensions.space3))
                        LeftHanded()
                    }
                    Row(
                        Modifier.padding(top = dimensions.space3),
                        horizontalArrangement = Arrangement.spacedBy(dimensions.space4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) { Controls(Modifier) }
                        if (beside && state.next != null) Next(Modifier.widthIn(max = NEXT_WIDTH))
                    }
                }
            }
        }
    }

    @Composable
    private fun Header() {
        val typography = StoerspielTheme.typography
        val colors = StoerspielTheme.colors
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    if (state.phase == RunPhase.PAUSE) Res.string.run_after else Res.string.run_progress,
                    state.number,
                    state.count,
                ),
                Modifier.weight(1f),
                style = typography.bodySmall,
                color = colors.mute,
            )
            Box(
                Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin)
                    .clickable(role = Role.Button, onClick = stop),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.run_stop),
                    style = typography.bodySmall,
                    color = colors.mute,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (segment in state.segments) {
                Box(Modifier.weight(segment.weight.coerceAtLeast(0.01f)).height(3.dp).background(colors.rule)) {
                    Box(Modifier.fillMaxWidth(segment.done).height(3.dp).background(colors.accent))
                }
            }
        }
    }

    @Composable
    private fun Notice() {
        if (!state.notificationHint) return
        Row(
            // Hinweiszeile of the design system.
            Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space3)
                .border(1.dp, StoerspielTheme.colors.rule, StoerspielTheme.shape)
                .padding(horizontal = 14.dp, vertical = StoerspielTheme.dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
        ) {
            Icon(WarningIcon, contentDescription = null, Modifier.size(20.dp))
            // The action stands below the text, which keeps its width with large type.
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.run_no_notification), style = StoerspielTheme.typography.bodySmall)
                Box(
                    Modifier.heightIn(min = StoerspielTheme.dimensions.touchMin)
                        .clickable(role = Role.Button) { onAction(RunAction.AllowNotifications) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        stringResource(Res.string.run_allow),
                        style = StoerspielTheme.typography.button,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
    }

    /** What changes with the phase: title, player and time. */
    @Composable
    private fun Middle(time: TextUnit) {
        val typography = StoerspielTheme.typography
        val colors = StoerspielTheme.colors
        val dimensions = StoerspielTheme.dimensions
        val exercise = state.exercise ?: return
        val title = when (state.phase) {
            RunPhase.COUNTDOWN -> stringResource(Res.string.run_get_ready)
            RunPhase.PAUSE -> stringResource(Res.string.run_pause_title)
            else -> exercise.name
        }
        // Turned and with large type the time comes first: the title gives way below it, never the time.
        val large = wide && LocalDensity.current.fontScale > LARGE_TYPE
        val heading: @Composable () -> Unit = {
            if (wide) {
                // Turned, the player stands beside the title, which leaves the height to the time.
                Row(
                    Modifier.padding(top = dimensions.space2),
                    horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Fading(title, Modifier.weight(1f, fill = false)) {
                        Text(it, Modifier.asHeading(), style = typography.cardTitle)
                    }
                    // With large type the badge alone, so that the title keeps its line.
                    if (state.phase == RunPhase.COUNTDOWN && !large) PlayerRow(Modifier) else PlayerShort()
                }
            } else {
                Fading(title, Modifier.padding(top = dimensions.space5)) {
                    Text(it, Modifier.asHeading(), style = typography.title)
                }
                if (state.phase != RunPhase.PAUSE) {
                    val below =
                        if (state.phase == RunPhase.COUNTDOWN) exercise.name else stringResource(exercise.category.label)
                    Text(below, style = typography.bodySmall, color = colors.mute)
                }
                if (state.player != null) PlayerRow(Modifier.padding(top = dimensions.space4))
            }
        }
        if (!large) heading()
        val remaining: @Composable () -> Unit = {
            Time(
                // A countdown counts seconds only.
                if (state.phase == RunPhase.COUNTDOWN) seconds(state.remaining) else state.remaining,
                time,
                Res.string.run_large_view,
                far,
            )
        }
        if (large) {
            remaining()
            heading()
            // The additional line below gives way to large type (design system, Sonderfälle).
            return
        }
        val total: @Composable (Modifier) -> Unit = { modifier ->
            val line = when {
                state.phase == RunPhase.COUNTDOWN -> Res.string.run_seconds
                state.phase == RunPhase.RUN && exercise.switch -> Res.string.run_of_per_player
                else -> Res.string.run_of
            }
            Text(
                if (state.phase == RunPhase.COUNTDOWN) {
                    stringResource(line)
                } else {
                    stringResource(line, state.phaseTotal)
                },
                modifier,
                style = typography.bodySmall,
                color = colors.mute,
            )
        }
        if (wide && state.phase == RunPhase.PAUSE) {
            // Turned, the line stands beside the time, which leaves the height to what comes next.
            Row(horizontalArrangement = Arrangement.spacedBy(dimensions.space3)) {
                Box(Modifier.alignByBaseline()) { remaining() }
                total(Modifier.alignByBaseline())
            }
        } else {
            remaining()
            total(Modifier)
        }
    }

    @Composable
    private fun PlayerRow(modifier: Modifier) {
        val typography = StoerspielTheme.typography
        val colors = StoerspielTheme.colors
        val player = state.player ?: return
        val switch = state.exercise?.switch == true
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Fading(player) { Badge(it, 34) }
            Text(
                stringResource(
                    if (state.phase == RunPhase.COUNTDOWN) Res.string.run_player_begins else Res.string.run_player,
                    player.name,
                ),
                style = typography.body,
            )
            if (switch && player == Player.A && state.phase == RunPhase.RUN) {
                Text(stringResource(Res.string.run_then_b), style = typography.bodySmall, color = colors.mute)
            }
        }
    }

    /** The badge alone, and who comes after; a screen reader hears the player's name. */
    @Composable
    private fun PlayerShort() {
        val player = state.player ?: return
        val description = stringResource(Res.string.run_player, player.name)
        Box(Modifier.clearAndSetSemantics { contentDescription = description }) { Fading(player) { Badge(it, 30) } }
        if (state.exercise?.switch == true && player == Player.A && state.phase == RunPhase.RUN) {
            Text(
                stringResource(Res.string.run_then_b),
                style = StoerspielTheme.typography.bodySmall,
                color = StoerspielTheme.colors.mute,
            )
        }
    }

    @Composable
    private fun Drawing(modifier: Modifier) {
        // In a pause the drawing shows what comes.
        val diagram = state.exercise?.diagram ?: return
        Box(modifier.testTag(RUN_DIAGRAM).clickable(role = Role.Button, onClick = legend)) {
            Fading(diagram, Modifier.fillMaxSize()) { DiagramView(it, Modifier.fillMaxSize(), animated = !state.paused) }
        }
    }

    /** A row that opens the two switches; they work at once. Only a drawing can be mirrored. */
    @Composable
    private fun LeftHanded() {
        val exercise = state.exercise?.takeIf { it.diagram != null } ?: return
        // Which exercise the sheet was opened for: it closes when the training moves on.
        var openFor by rememberSaveable { mutableStateOf<String?>(null) }
        val hands = state.leftHanded
        val typography = StoerspielTheme.typography
        val colors = StoerspielTheme.colors
        HorizontalDivider(color = colors.rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = StoerspielTheme.dimensions.buttonHeight)
                .clickable(null, RowPressIndication, role = Role.Button) { openFor = exercise.id },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.left_handed), Modifier.weight(1f), style = typography.body)
            Text(
                stringResource(
                    when {
                        hands.leftA && hands.leftB -> Res.string.left_handed_both
                        hands.leftA -> Res.string.left_handed_a
                        hands.leftB -> Res.string.left_handed_b
                        else -> Res.string.left_handed_none
                    },
                ) + "  ›",
                style = typography.bodySmall,
                color = colors.mute,
            )
        }
        if (openFor == exercise.id) {
            AppSheet(onDismiss = { openFor = null }) { closer ->
                SheetHeader(stringResource(Res.string.left_handed), meta = exercise.name)
                LeftHandedSwitches(hands) { onAction(RunAction.LeftHanded(exercise.id, it)) }
                PrimaryButton(
                    stringResource(Res.string.run_done),
                    { closer.close {} },
                    Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space4),
                )
            }
        }
    }

    @Composable
    private fun Next(modifier: Modifier) {
        val typography = StoerspielTheme.typography
        val colors = StoerspielTheme.colors
        // In a pause the exercise that comes is the one to read about.
        val shown = if (state.phase == RunPhase.PAUSE) state.exercise else state.next
        if (shown == null) return
        Column(modifier) {
            Text(stringResource(Res.string.run_next).uppercase(), style = typography.label, color = colors.mute)
            Text(shown.name, style = typography.next)
            Text(
                listOfNotNull(
                    stringResource(shown.category.label),
                    "A ⇄ B".takeIf { shown.switch },
                    shown.duration,
                ).joinToString(" · "),
                style = typography.bodySmall,
                color = colors.mute,
            )
            if (state.phase == RunPhase.PAUSE) {
                shown.description?.let {
                    Text(it, Modifier.padding(top = StoerspielTheme.dimensions.space3), style = typography.bodySmall)
                }
            }
        }
    }

    @Composable
    private fun Controls(modifier: Modifier) {
        val skip = when (state.phase) {
            RunPhase.COUNTDOWN -> Res.string.run_start_now
            RunPhase.PAUSE -> Res.string.run_end_pause
            else -> null
        }
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(StoerspielTheme.dimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val large = Modifier.size(StoerspielTheme.dimensions.controlHeight)
            OutlineIconButton(
                RestartIcon,
                stringResource(Res.string.run_restart),
                { onAction(RunAction.Restart) },
                large,
            )
            PauseButton(state, onAction, Modifier.weight(1f).heightIn(min = StoerspielTheme.dimensions.controlHeight))
            if (skip == null || wide) {
                OutlineIconButton(
                    SkipIcon,
                    stringResource(skip ?: Res.string.run_skip),
                    { onAction(RunAction.Skip) },
                    large,
                )
            }
        }
        if (skip == null || wide) return
        Box(
            Modifier.fillMaxWidth().heightIn(min = StoerspielTheme.dimensions.touchMin)
                .clickable(role = Role.Button) { onAction(RunAction.Skip) },
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(skip), style = StoerspielTheme.typography.button)
        }
    }
}

/** Size of the remaining time in dp: upright it follows the system font size a little, turned it is fitted. */
private const val TALL_TIME = 104f
private const val TALL_TIME_MAX = 120f
private const val LARGE_TYPE = 1.3f
private const val WIDE_TIME = 150f
private const val WIDE_PAUSE_TIME = 72f

/** Turned: what stands around the time, in dp. Header and controls, and the text that grows with the font size. */
private const val WIDE_FIXED = 135f
private const val WIDE_TEXT = 56f
private val NEXT_WIDTH = 160.dp

/** The two square controls and the gaps around Pause, and what Pause itself needs at the normal font size. */
private val CONTROLS_WIDTH = 168.dp
private val PAUSE_WIDTH = 140.dp

/**
 * At a change of phase the name, the player and the drawing fade over to what comes; the digits of the time jump
 * (design system, Bewegung). With "remove animations" of the system it happens at once.
 */
@Composable
private fun <T> Fading(target: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) = Crossfade(
    target,
    modifier,
    tween(StoerspielMotion.PHASE_MILLIS, easing = StoerspielMotion.easeStandard),
    content = { content(it) },
)

private fun seconds(clock: String): String =
    clock.split(':').fold(0) { sum, part -> sum * 60 + (part.toIntOrNull() ?: 0) }.toString()

@Composable
private fun PauseButton(state: RunUiState, onAction: (RunAction) -> Unit, modifier: Modifier) {
    PrimaryButton(
        stringResource(if (state.paused) Res.string.run_resume else Res.string.run_pause),
        { onAction(if (state.paused) RunAction.Resume else RunAction.Pause) },
        modifier,
        icon = if (state.paused) PlayIcon else PauseIcon,
    )
}

/** The only red of the app: who plays. */
@Composable
private fun Badge(player: Player, size: Int) {
    Box(
        Modifier.size(size.dp).background(StoerspielTheme.colors.red, StoerspielTheme.shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            player.name,
            style = StoerspielTheme.typography.button.copy(fontSize = (size / 2).sp),
            color = StoerspielTheme.colors.onRed,
        )
    }
}

/** The remaining time in the size of [fontSize]; the caller decides how it follows the system font size. */
@Composable
private fun Time(text: String, fontSize: TextUnit, action: StringResource, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clickable(onClickLabel = stringResource(action), onClick = onClick),
        // Numbers in normal weight (design-projekt.md, Schrift).
        style = StoerspielTheme.typography.timer.copy(
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Normal,
        ),
        maxLines = 1,
        softWrap = false,
    )
}

/** Readable from 2 to 3 m: player, time, name and pause. */
@Composable
private fun Far(state: RunUiState, onAction: (RunAction) -> Unit, back: () -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    BoxWithConstraints(Modifier.fillMaxSize().padding(dimensions.space6)) {
        // Five digits take about 2.8 times the size of the font; a low window limits it too.
        val size = minOf(maxWidth.value / 2.8f, maxHeight.value * 0.45f)
        // Fitted to the window, so it must not follow the system font size at all.
        val fontSize = with(LocalDensity.current) { size.dp.toSp() }
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.player?.let { Badge(it, 64) }
            Time(state.remaining, fontSize, Res.string.run_all_controls, back)
            Text(
                state.exercise?.name.orEmpty(),
                Modifier.padding(bottom = dimensions.space6),
                style = StoerspielTheme.typography.cardTitle,
                textAlign = TextAlign.Center,
            )
            PauseButton(state, onAction, Modifier.fillMaxWidth())
        }
    }
}
