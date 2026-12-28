// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.scan

import de.rholab.stoerspiel.ui.components.asHeading
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.components.BackButton
import de.rholab.stoerspiel.ui.components.PrimaryButton
import de.rholab.stoerspiel.ui.components.SheetTextButton
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.screens.exercise.Notice
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource

/** QR-Scannen and Kamera-Berechtigung of the design; [camera] is the picture, which only Android can show. */
@Composable
fun ScanScreen(state: ScanUiState, onAction: (ScanAction) -> Unit, camera: @Composable (Modifier) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = dimensions.space4),
    ) {
        BackButton(
            stringResource(Res.string.scan_cancel),
            { onAction(ScanAction.Cancel) },
            Modifier.padding(start = dimensions.space3),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = dimensions.space6),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state.access) {
                CameraAccess.GRANTED -> Scanning(state, onAction, camera)
                CameraAccess.ASK, CameraAccess.DENIED -> Permission(state, onAction)
                CameraAccess.NONE -> NoCamera(onAction)
            }
        }
    }
}

@Composable
private fun Scanning(state: ScanUiState, onAction: (ScanAction) -> Unit, camera: @Composable (Modifier) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    val colors = StoerspielTheme.colors
    Text(stringResource(Res.string.scan_title), Modifier.padding(vertical = dimensions.space4), style = typography.section)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).border(2.dp, colors.ink, StoerspielTheme.shape)
            .padding(2.dp).clipToBounds(),
    ) { camera(Modifier.fillMaxSize()) }
    if (state.total > 1) {
        Text(
            stringResource(Res.string.scan_parts, state.received.size, state.total),
            Modifier.padding(top = dimensions.space5).asHeading(),
            style = typography.title,
        )
        Text(stringResource(Res.string.scan_any_order), color = colors.mute, style = typography.bodySmall)
        Row(
            Modifier.fillMaxWidth().padding(top = dimensions.space3),
            horizontalArrangement = Arrangement.spacedBy(dimensions.space2),
        ) {
            repeat(state.total) { part ->
                Box(
                    Modifier.weight(1f).height(6.dp)
                        .background(if (part in state.received) colors.accent else colors.rule),
                )
            }
        }
    }
    Text(
        stringResource(Res.string.scan_hint),
        Modifier.padding(vertical = dimensions.space4),
        color = colors.mute,
        textAlign = TextAlign.Center,
        style = typography.bodySmall,
    )
    state.notice?.let {
        Notice(
            stringResource(
                when (it) {
                    ScanNotice.NOT_A_CODE -> Res.string.scan_not_a_code
                    ScanNotice.BROKEN -> Res.string.scan_broken
                    ScanNotice.OTHER_PLAN -> Res.string.scan_other_plan
                },
            ),
        )
        // The parts of the plan scanned first may never come; then the other one can be taken.
        if (it == ScanNotice.OTHER_PLAN) {
            SheetTextButton(stringResource(Res.string.scan_restart)) { onAction(ScanAction.Restart) }
        }
    }
    Spacer(Modifier.height(dimensions.space6))
}

@Composable
private fun NoCamera(onAction: (ScanAction) -> Unit) {
    Notice(stringResource(Res.string.camera_none))
    PrimaryButton(
        stringResource(Res.string.import_open_file),
        { onAction(ScanAction.OpenFile) },
        Modifier.fillMaxWidth().padding(top = StoerspielTheme.dimensions.space5),
    )
}

@Composable
private fun Permission(state: ScanUiState, onAction: (ScanAction) -> Unit) {
    val dimensions = StoerspielTheme.dimensions
    val typography = StoerspielTheme.typography
    Text(
        stringResource(Res.string.camera_title),
        Modifier.padding(top = dimensions.space9, bottom = dimensions.space3).asHeading(),
        textAlign = TextAlign.Center,
        style = typography.title,
    )
    Text(
        stringResource(Res.string.camera_text),
        Modifier.padding(bottom = dimensions.space5),
        textAlign = TextAlign.Center,
        style = typography.body,
    )
    val denied = state.access == CameraAccess.DENIED
    if (denied) Notice(stringResource(Res.string.camera_denied))
    PrimaryButton(
        stringResource(if (denied) Res.string.camera_settings else Res.string.camera_allow),
        { onAction(if (denied) ScanAction.OpenSettings else ScanAction.Allow) },
        Modifier.fillMaxWidth().padding(top = dimensions.space5, bottom = dimensions.space3),
    )
    SheetTextButton(stringResource(Res.string.import_open_file)) { onAction(ScanAction.OpenFile) }
}
