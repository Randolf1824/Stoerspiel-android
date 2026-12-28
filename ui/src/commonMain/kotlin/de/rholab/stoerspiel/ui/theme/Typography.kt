// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.resources.archivo_variable
import org.jetbrains.compose.resources.Font

/** The text styles of the design system. Only [label] is written in capitals, which is up to the caller. */
@Immutable
data class StoerspielTypography(
    val display: TextStyle,
    val title: TextStyle,
    val cardTitle: TextStyle,
    val section: TextStyle,
    val counter: TextStyle,
    val next: TextStyle,
    val timer: TextStyle,
    val figure: TextStyle,
    val index: TextStyle,
    val button: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val meta: TextStyle,
    val label: TextStyle,
    val nav: TextStyle,
)

private val WEIGHTS = listOf(400, 500, 560, 600, 640)

/** One variable font file for all weights; the weight has to be set as a variation, too. */
@Composable
internal fun archivo(): FontFamily = FontFamily(
    WEIGHTS.map {
        Font(
            Res.font.archivo_variable,
            weight = FontWeight(it),
            variationSettings = FontVariation.Settings(FontVariation.weight(it)),
        )
    },
)

internal fun typography(family: FontFamily): StoerspielTypography {
    fun style(size: Int, line: Int, weight: Int, spacing: Float = 0f) = TextStyle(
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = FontWeight(weight),
        letterSpacing = spacing.em,
        // Digits of equal width, so that times do not jump.
        fontFeatureSettings = "tnum",
    )
    return StoerspielTypography(
        display = style(40, 44, 640, -0.01f),
        title = style(34, 39, 640, -0.01f),
        cardTitle = style(26, 31, 640),
        section = style(21, 27, 640),
        counter = style(21, 27, 400),
        next = style(19, 24, 560),
        timer = style(104, 104, 640, -0.02f),
        figure = style(28, 34, 560),
        index = style(18, 22, 560),
        button = style(17, 22, 500),
        body = style(16, 22, 400),
        bodySmall = style(15, 23, 400),
        meta = style(13, 18, 400),
        label = style(12, 16, 400, 0.08f),
        nav = style(11, 14, 500),
    )
}

internal fun StoerspielTypography.materialTypography() = Typography(
    displayLarge = display,
    displayMedium = title,
    displaySmall = title,
    headlineLarge = title,
    headlineMedium = cardTitle,
    headlineSmall = section,
    titleLarge = section,
    titleMedium = next,
    titleSmall = button,
    bodyLarge = body,
    bodyMedium = bodySmall,
    bodySmall = meta,
    // Buttons, tabs and chips.
    labelLarge = button,
    labelMedium = meta,
    labelSmall = nav,
)
