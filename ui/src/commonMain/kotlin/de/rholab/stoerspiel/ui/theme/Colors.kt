// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** The colour tokens of the design system. This file is the only place with colour values. */
@Immutable
data class StoerspielColors(
    val bg: Color,
    val ink: Color,
    val mute: Color,
    val rule: Color,
    val buttonBg: Color,
    val buttonFg: Color,
    val table: Color,
    val tableLine: Color,
    val tableMute: Color,
    val net: Color,
    val netEdge: Color,
    val accent: Color,
    /** Only for the active player. */
    val red: Color,
    val onRed: Color,
    val spinTop: Color,
    val spinBack: Color,
    val spinNone: Color,
    val spinSide: Color,
    /** Surface of dialogs and sheets. */
    val overlay: Color,
    /** 1 px edge of dialogs and sheets; only visible in dark mode, where it differs from [overlay]. */
    val overlayEdge: Color,
    /** Dims what is behind a dialog or sheet. */
    val scrim: Color,
    /** The grip at the top of a sheet. */
    val handle: Color,
)

val LightColors = StoerspielColors(
    bg = Color(0xFFEDEDEA),
    ink = Color(0xFF0B0B0B),
    mute = Color(0xFF5E5E5B),
    rule = Color(0xFFD3D3CF),
    buttonBg = Color(0xFF0B0B0B),
    buttonFg = Color(0xFFEDEDEA),
    table = Color(0xFF1B4D3E),
    tableLine = Color(0xFFEDEDEA),
    tableMute = Color(0xFFB9C9C1),
    net = Color(0xFFEDEDEA),
    netEdge = Color(0xFF8A8A86),
    accent = Color(0xFF1B4D3E),
    red = Color(0xFFD7001A),
    onRed = Color(0xFFEDEDEA),
    spinTop = Color(0xFFFF7A7A),
    spinBack = Color(0xFF8EC5FF),
    spinNone = Color(0xFFCFCFCB),
    spinSide = Color(0xFFB8F28A),
    overlay = Color(0xFFEDEDEA),
    overlayEdge = Color(0xFFEDEDEA),
    scrim = Color(0x6B0B0B0B),
    handle = Color(0xFFB5B5B1),
)

/** The table and what lies on it look the same in both modes. */
val DarkColors = LightColors.copy(
    bg = Color(0xFF0B0B0B),
    ink = Color(0xFFEDEDEA),
    mute = Color(0xFF9E9E9B),
    rule = Color(0xFF2A2A29),
    buttonBg = Color(0xFFEDEDEA),
    buttonFg = Color(0xFF0B0B0B),
    accent = Color(0xFF3E8E6E),
    red = Color(0xFFF23B45),
    onRed = Color(0xFF0B0B0B),
    overlay = Color(0xFF161615),
    overlayEdge = Color(0xFF2A2A29),
    scrim = Color(0x9E000000),
    handle = Color(0xFF5E5E5B),
)

/**
 * For the Material components in use (dialogs, chips, text fields). Every slot is set, because a slot that is left
 * out shows a colour of Material.
 */
internal fun StoerspielColors.materialScheme(dark: Boolean): ColorScheme {
    // Dims what is behind a dialog, so it is the near black in both modes.
    val scrim = if (dark) bg else ink
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = buttonBg,
        onPrimary = buttonFg,
        primaryContainer = buttonBg,
        onPrimaryContainer = buttonFg,
        inversePrimary = buttonFg,
        secondary = accent,
        onSecondary = bg,
        secondaryContainer = buttonBg,
        onSecondaryContainer = buttonFg,
        tertiary = accent,
        onTertiary = bg,
        tertiaryContainer = buttonBg,
        onTertiaryContainer = buttonFg,
        background = bg,
        onBackground = ink,
        surface = bg,
        onSurface = ink,
        surfaceVariant = bg,
        onSurfaceVariant = mute,
        surfaceTint = bg,
        inverseSurface = ink,
        inverseOnSurface = bg,
        error = ink,
        onError = bg,
        errorContainer = bg,
        onErrorContainer = ink,
        outline = rule,
        outlineVariant = rule,
        scrim = scrim,
        surfaceBright = bg,
        surfaceDim = bg,
        surfaceContainer = bg,
        surfaceContainerHigh = bg,
        surfaceContainerHighest = bg,
        surfaceContainerLow = bg,
        surfaceContainerLowest = bg,
        primaryFixed = buttonBg,
        primaryFixedDim = buttonBg,
        onPrimaryFixed = buttonFg,
        onPrimaryFixedVariant = buttonFg,
        secondaryFixed = buttonBg,
        secondaryFixedDim = buttonBg,
        onSecondaryFixed = buttonFg,
        onSecondaryFixedVariant = buttonFg,
        tertiaryFixed = buttonBg,
        tertiaryFixedDim = buttonBg,
        onTertiaryFixed = buttonFg,
        onTertiaryFixedVariant = buttonFg,
    )
}
