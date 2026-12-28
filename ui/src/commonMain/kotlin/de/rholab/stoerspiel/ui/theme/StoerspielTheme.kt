// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Spacing, radii and sizes of the design system. */
object StoerspielDimensions {
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space9 = 36.dp

    /** Distance between the status bar and the heading of a page. */
    val pageTop = 24.dp
    val radiusMedium = 10.dp
    val touchMin = 48.dp
    val buttonHeight = 56.dp
    val controlHeight = 64.dp
    val netHeight = 5.dp
    val netPost = 10.dp
    val tableInset = 6.dp
}

// The defaults let single composables be shown without the theme, as tests do.
private val LocalColors = staticCompositionLocalOf { LightColors }
private val LocalTypography = staticCompositionLocalOf { typography(FontFamily.Default) }

object StoerspielTheme {
    val colors: StoerspielColors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current

    val typography: StoerspielTypography
        @Composable @ReadOnlyComposable
        get() = LocalTypography.current

    val dimensions = StoerspielDimensions

    /** Everything has this shape except the table. */
    val shape = RoundedCornerShape(StoerspielDimensions.radiusMedium)
}

/** The look of the design system, also applied to the Material components. No dynamic colours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoerspielTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val typography = typography(archivo())
    val shape = StoerspielTheme.shape
    CompositionLocalProvider(LocalColors provides colors, LocalTypography provides typography) {
        MaterialTheme(
            colorScheme = colors.materialScheme(dark),
            typography = typography.materialTypography(),
            shapes = Shapes(shape, shape, shape, shape, shape),
        ) {
            // Inside MaterialTheme, which sets a ripple itself. No ripple anywhere: a touch shows as a press layer.
            CompositionLocalProvider(
                LocalIndication provides PressIndication,
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}
