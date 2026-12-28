// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The tokens of the design system. */
class StoerspielThemeTest {
    @get:Rule
    val rule = createComposeRule()

    private fun rgb(value: Long) = Color(0xFF000000 or value)

    private fun expected(dark: Boolean): List<Color> {
        fun pick(light: Long, night: Long) = rgb(if (dark) night else light)
        return listOf(
            pick(0xEDEDEA, 0x0B0B0B), pick(0x0B0B0B, 0xEDEDEA), pick(0x5E5E5B, 0x9E9E9B), pick(0xD3D3CF, 0x2A2A29),
            pick(0x0B0B0B, 0xEDEDEA), pick(0xEDEDEA, 0x0B0B0B), rgb(0x1B4D3E), rgb(0xEDEDEA), rgb(0xB9C9C1),
            rgb(0xEDEDEA), rgb(0x8A8A86), pick(0x1B4D3E, 0x3E8E6E), pick(0xD7001A, 0xF23B45), pick(0xEDEDEA, 0x0B0B0B),
            rgb(0xFF7A7A), rgb(0x8EC5FF), rgb(0xCFCFCB), rgb(0xB8F28A),
        )
    }

    private fun StoerspielColors.all() = listOf(
        bg, ink, mute, rule, buttonBg, buttonFg, table, tableLine, tableMute,
        net, netEdge, accent, red, onRed, spinTop, spinBack, spinNone, spinSide,
    )

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun hasTheColoursOfTheDesign() {
        assertEquals(expected(dark = false), LightColors.all())
        assertEquals(expected(dark = true), DarkColors.all())
    }

    @Test
    fun textAndArrowsAreReadable() {
        for (colors in listOf(LightColors, DarkColors)) with(colors) {
            for ((text, background) in listOf(ink to bg, mute to bg, accent to bg, buttonFg to buttonBg, onRed to red)) {
                assertTrue(contrast(text, background) >= 4.5f, "$text on $background")
            }
            assertTrue(contrast(tableMute, table) >= 4.5f)
            // Lines only need the contrast of graphics (SPEC 4.5).
            for (arrow in listOf(spinTop, spinBack, spinNone, spinSide)) assertTrue(contrast(arrow, table) >= 3f)
        }
    }

    @Test
    fun followsTheRequestedMode() {
        var light: StoerspielColors? = null
        var dark: StoerspielColors? = null

        rule.setContent {
            StoerspielTheme(dark = false) { light = StoerspielTheme.colors }
            StoerspielTheme(dark = true) { dark = StoerspielTheme.colors }
        }
        rule.waitForIdle()

        assertEquals(LightColors, light)
        assertEquals(DarkColors, dark)
    }

    // Every colour of the scheme, whatever Material adds later.
    private fun ColorScheme.all(): Map<String, Color> = javaClass.declaredMethods
        .filter { it.name.startsWith("get") && it.returnType == Long::class.javaPrimitiveType && it.parameterCount == 0 }
        .associate { it.name.substringBefore('-') to Color((it.invoke(this) as Long).toULong()) }

    @Test
    fun materialComponentsOnlyGetColoursOfTheDesign() {
        var light: ColorScheme? = null
        var dark: ColorScheme? = null

        rule.setContent {
            StoerspielTheme(dark = false) { light = MaterialTheme.colorScheme }
            StoerspielTheme(dark = true) { dark = MaterialTheme.colorScheme }
        }
        rule.waitForIdle()

        for ((scheme, colors) in listOf(light!! to LightColors, dark!! to DarkColors)) {
            assertEquals(colors.bg, scheme.background)
            assertEquals(colors.bg, scheme.surface)
            assertEquals(colors.ink, scheme.onBackground)
            assertEquals(colors.ink, scheme.onSurface)
            assertEquals(colors.mute, scheme.onSurfaceVariant)
            assertEquals(colors.buttonBg, scheme.primary)
            assertEquals(colors.buttonFg, scheme.onPrimary)
            assertEquals(colors.rule, scheme.outline)
            assertEquals(colors.rule, scheme.outlineVariant)
            assertEquals(colors.accent, scheme.secondary)
            // Errors are shown in ink with an icon; red belongs to the active player.
            assertEquals(colors.ink, scheme.error)

            val allowed = listOf(
                colors.bg, colors.ink, colors.mute, colors.rule, colors.buttonBg, colors.buttonFg, colors.accent,
            )
            val all = scheme.all()
            assertTrue(all.size > 30, "${all.size} colours found")
            assertEquals(emptyMap(), all.filterValues { it !in allowed })
        }
    }

    private fun TextStyle.values() = listOf(fontSize, lineHeight, fontWeight, letterSpacing)

    private fun style(size: Int, line: Int, weight: Int, spacing: Float = 0f) =
        listOf(size.sp, line.sp, FontWeight(weight), spacing.em)

    @Test
    fun hasTheTextStylesOfTheDesign() {
        var typography: StoerspielTypography? = null
        var material: Typography? = null

        rule.setContent {
            StoerspielTheme {
                typography = StoerspielTheme.typography
                material = MaterialTheme.typography
            }
        }
        rule.waitForIdle()

        with(typography!!) {
            assertEquals(style(40, 44, 640, -0.01f), display.values())
            assertEquals(style(34, 39, 640, -0.01f), title.values())
            assertEquals(style(26, 31, 640), cardTitle.values())
            assertEquals(style(21, 27, 640), section.values())
            // The size of section without its weight, for the number of a counter (design-projekt.md).
            assertEquals(style(21, 27, 400), counter.values())
            assertEquals(style(19, 24, 560), next.values())
            assertEquals(style(104, 104, 640, -0.02f), timer.values())
            assertEquals(style(28, 34, 560), figure.values())
            assertEquals(style(18, 22, 560), index.values())
            assertEquals(style(17, 22, 500), button.values())
            assertEquals(style(16, 22, 400), body.values())
            assertEquals(style(15, 23, 400), bodySmall.values())
            assertEquals(style(13, 18, 400), meta.values())
            assertEquals(style(12, 16, 400, 0.08f), label.values())
            assertEquals(style(11, 14, 500), nav.values())

            val all = listOf(
                display, title, cardTitle, section, counter, next, timer, figure,
                index, button, body, bodySmall, meta, label, nav,
            )
            assertTrue(all.all { it.fontFeatureSettings == "tnum" })
            assertTrue(all.all { it.fontFamily == body.fontFamily })
        }
        // No Material component falls back to the system font.
        with(material!!) {
            val all = listOf(
                displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
                titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall,
                labelLarge, labelMedium, labelSmall,
            )
            assertTrue(all.all { it.fontFamily == typography!!.body.fontFamily })
        }
    }

    /** The font is variable; if the weight were not applied, its default of 600 would be used everywhere. */
    @Test
    fun theWeightsOfTheFontDiffer() {
        val weights = listOf(400, 500, 560, 600, 640)

        rule.setContent {
            StoerspielTheme(dark = false) {
                val body = StoerspielTheme.typography.body
                androidx.compose.foundation.layout.Column {
                    for (weight in weights) {
                        Text(
                            "Störspiel Störspiel 05:00",
                            Modifier.testTag("$weight"),
                            color = Color.Black,
                            style = body.copy(fontWeight = FontWeight(weight), fontSize = 32.sp, lineHeight = 40.sp),
                        )
                    }
                }
            }
        }

        val ink = weights.map { weight ->
            val pixels = rule.onNodeWithTag("$weight").captureToImage().toPixelMap()
            var sum = 0.0
            for (x in 0 until pixels.width) for (y in 0 until pixels.height) sum += pixels[x, y].alpha *
                (1 - pixels[x, y].luminance())
            sum
        }

        assertEquals(ink.sorted(), ink)
        assertEquals(weights.size, ink.distinct().size, "$ink")
    }

    @Test
    fun hasTheSizesOfTheDesign() {
        with(StoerspielDimensions) {
            assertEquals(
                listOf(4, 8, 12, 16, 20, 24, 36).map { it.dp },
                listOf(space1, space2, space3, space4, space5, space6, space9),
            )
            assertEquals(10.dp, radiusMedium)
            assertEquals(listOf(48, 56, 64).map { it.dp }, listOf(touchMin, buttonHeight, controlHeight))
            assertEquals(listOf(5, 10, 6).map { it.dp }, listOf(netHeight, netPost, tableInset))
        }
    }
}
