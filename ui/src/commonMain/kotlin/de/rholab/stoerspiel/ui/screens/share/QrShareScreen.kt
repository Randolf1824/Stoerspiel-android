// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

import de.rholab.stoerspiel.ui.components.feltToggle
import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.AppSwitch
import de.rholab.stoerspiel.ui.components.BackButton
import de.rholab.stoerspiel.ui.components.OutlineIconButton
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.icons.ChevronLeftIcon
import de.rholab.stoerspiel.ui.icons.ChevronRightIcon
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.RowPressIndication
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** SPEC 6.6: how long one code is shown when they turn by themselves. */
const val QR_TURN_MILLIS = 1500L

// The quiet zone a reader needs around a code, in modules.
private const val QUIET = 4
private val MAX_CODE = 440.dp

/** QR-Teilen of the design: the codes of a plan for another device. */
@Composable
fun QrShareScreen(state: QrShareUiState, onAction: (QrShareAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    val several = state.codes.size > 1
    if (several && state.auto) {
        val turn by rememberUpdatedState(onAction)
        // Starts anew after turning by hand, so that the chosen code stays its full time.
        LaunchedEffect(state.index) {
            delay(QR_TURN_MILLIS)
            turn(QrShareAction.Next)
        }
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = dimensions.space4),
    ) {
        BackButton(
            stringResource(Res.string.share_close),
            { onAction(QrShareAction.Close) },
            Modifier.padding(start = dimensions.space3),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = dimensions.space6),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.name, Modifier.padding(top = dimensions.space3).asHeading(), style = typography.title)
            when (state.status) {
                QrShareStatus.LOADING -> Unit
                QrShareStatus.MISSING -> Message(
                    stringResource(if (state.single) Res.string.editor_missing else Res.string.plan_editor_missing),
                )
                QrShareStatus.TOO_LARGE -> Message(
                    stringResource(if (state.file) Res.string.share_too_large else Res.string.share_too_large_file),
                )
                QrShareStatus.READY -> Codes(state, onAction)
            }
            if (state.file) {
                SheetTextButton(stringResource(Res.string.share_file)) { onAction(QrShareAction.ShareFile) }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        Modifier.padding(vertical = StoerspielTheme.dimensions.space5),
        textAlign = TextAlign.Center,
        style = StoerspielTheme.typography.body,
    )
}

@Composable
private fun Codes(state: QrShareUiState, onAction: (QrShareAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val index = state.index.coerceIn(state.codes.indices)
    Text(
        if (state.single) {
            stringResource(Res.string.share_subtitle_exercise)
        } else {
            pluralStringResource(Res.plurals.share_subtitle, state.exercises, state.exercises)
        },
        Modifier.padding(top = dimensions.space2, bottom = dimensions.space5),
        color = StoerspielTheme.colors.mute,
        textAlign = TextAlign.Center,
        style = StoerspielTheme.typography.bodySmall,
    )
    Code(state.codes[index], stringResource(Res.string.share_code, index + 1, state.codes.size))
    if (state.codes.size == 1) return
    Row(
        Modifier.padding(vertical = dimensions.space4),
        horizontalArrangement = Arrangement.spacedBy(dimensions.space5),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlineIconButton(
            ChevronLeftIcon,
            stringResource(Res.string.share_previous),
            { onAction(QrShareAction.Previous) },
        )
        Text("${index + 1} / ${state.codes.size}", style = StoerspielTheme.typography.section)
        OutlineIconButton(
            ChevronRightIcon,
            stringResource(Res.string.share_next),
            { onAction(QrShareAction.Next) },
        )
    }
    HorizontalDivider(color = StoerspielTheme.colors.rule)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(
            value = state.auto,
            interactionSource = null,
            indication = RowPressIndication,
            role = Role.Switch,
            onValueChange = feltToggle { onAction(QrShareAction.Auto(it)) },
        ),
        horizontalArrangement = Arrangement.spacedBy(dimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.share_auto), Modifier.weight(1f), style = StoerspielTheme.typography.body)
        AppSwitch(state.auto)
    }
}

/** Dark on light in both modes, since that is what every reader expects, with every module on whole pixels. */
@Composable
private fun Code(code: QrMatrix, description: String) {
    Canvas(
        Modifier.widthIn(max = MAX_CODE).fillMaxWidth().aspectRatio(1f)
            .semantics { contentDescription = description },
    ) {
        drawRect(LightColors.bg)
        val cell = (size.minDimension / (code.size + 2 * QUIET)).toInt().toFloat()
        val start = ((size.minDimension - cell * code.size) / 2).toInt().toFloat()
        for (y in 0 until code.size) {
            for (x in 0 until code.size) {
                if (code[x, y]) {
                    drawRect(LightColors.ink, Offset(start + x * cell, start + y * cell), Size(cell, cell))
                }
            }
        }
    }
}
