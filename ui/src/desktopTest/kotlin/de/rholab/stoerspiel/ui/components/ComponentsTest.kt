// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.DarkColors
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The building blocks of the design system. The test density is 1, so a dp is a pixel. */
class ComponentsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun themed(dark: Boolean = false, content: @Composable () -> Unit) =
        rule.setContent { StoerspielTheme(dark) { content() } }

    /** On a ground that no component uses, with room for what reaches over the edge. */
    @Composable
    private fun OnMagenta(content: @Composable () -> Unit) {
        Box(Modifier.testTag("ground").background(Color.Magenta).padding(24.dp)) { content() }
    }

    private fun pixel(x: Int, y: Int) = rule.onNodeWithTag("ground").captureToImage().toPixelMap()[x, y]

    @Test
    fun primaryButtonIsTallAndCanBeClicked() {
        var clicks = 0
        themed { PrimaryButton("Start", { clicks++ }, Modifier.width(300.dp).testTag("button")) }

        rule.onNodeWithTag("button").assertHeightIsAtLeast(56.dp).assertWidthIsEqualTo(300.dp).performClick()
        rule.onNodeWithText("Start").assertIsDisplayed()

        assertEquals(1, clicks)
    }

    @Test
    fun primaryButtonGrowsWithLargeText() {
        themed {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 2f)) {
                PrimaryButton("Training jetzt sofort starten", {}, Modifier.width(200.dp).testTag("button"))
            }
        }

        rule.onNodeWithTag("button").assertHeightIsAtLeast(70.dp)
    }

    @Test
    fun primaryButtonCanBeDisabled() {
        themed { PrimaryButton("Start", {}, Modifier.testTag("button"), enabled = false) }

        rule.onNodeWithTag("button").assertIsNotEnabled()
    }

    @Test
    fun primaryButtonIsInvertedInDarkMode() {
        themed(dark = true) { OnMagenta { PrimaryButton("", {}, Modifier.width(300.dp)) } }

        assertEquals(DarkColors.buttonBg, pixel(24 + 20, 24 + 28))
    }

    @Test
    fun primaryButtonOnTheTableLooksTheSameInBothModes() {
        themed(dark = true) { OnMagenta { PrimaryButton("", {}, Modifier.width(300.dp), onTable = true) } }

        assertEquals(LightColors.tableLine, pixel(24 + 20, 24 + 28))
    }

    @Test
    fun tableHasAPlateWithALineInsideIt() {
        themed {
            OnMagenta { TableCard(Modifier.width(300.dp), top = { Text("Oben") }, bottom = { Text("Unten") }) }
        }

        rule.onNodeWithText("Oben").assertIsDisplayed()
        rule.onNodeWithText("Unten").assertIsDisplayed()
        // Square corner of the plate, then the line 6 dp inwards, 2 dp wide.
        assertEquals(LightColors.table, pixel(24, 24))
        assertEquals(LightColors.table, pixel(24 + 5, 24 + 40))
        assertEquals(LightColors.tableLine, pixel(24 + 7, 24 + 40))
        assertEquals(LightColors.table, pixel(24 + 9, 24 + 40))
    }

    @Test
    fun tableNetReachesOverThePlate() {
        themed {
            OnMagenta { TableCard(Modifier.width(300.dp), top = { Text("Oben") }, bottom = { Text("Unten") }) }
        }

        rule.onNodeWithTag(NET_TAG).assertWidthIsEqualTo(316.dp).assertHeightIsEqualTo(5.dp)
        val net = rule.onNodeWithTag(NET_TAG).fetchSemanticsNode().boundsInRoot
        val middle = net.center.y.toInt()
        assertEquals(LightColors.net, pixel(24 - 1, middle))
        assertEquals(LightColors.netEdge, pixel(24 - 1, net.top.toInt()))
        // The post sits on the end of the net, 8 dp beyond the plate.
        assertEquals(LightColors.netEdge, pixel(24 - 8, middle - 3))
    }

    @Test
    fun miniTableIsASmallDecoration() {
        themed { OnMagenta { MiniTable(Modifier.testTag("mini")) } }

        rule.onNodeWithTag("mini").assertWidthIsEqualTo(30.dp).assertHeightIsEqualTo(36.dp).onChildren()
            .assertCountEquals(0)
        assertEquals(LightColors.table, pixel(24 + 9, 24 + 9))
        // The band is so thin that smoothing mixes in a little of its edge, so only its lightness counts.
        assertTrue(pixel(24 + 9, 24 + 18).luminance() > 0.75f)
        assertEquals(Color.Magenta, pixel(24 + 1, 24 + 5))
    }

    @Test
    fun figuresTableShowsTheFiguresOfAPlan() {
        themed {
            OnMagenta {
                FiguresTable(
                    figure = "47:30",
                    figureLabel = "Gesamt",
                    details = listOf("6" to "Übungen", "4" to "Pausen"),
                    modifier = Modifier.width(342.dp).testTag("table"),
                )
            }
        }

        for (text in listOf("47:30", "GESAMT", "6", "Übungen", "4", "Pausen")) {
            rule.onNodeWithText(text).assertIsDisplayed()
        }
        val table = rule.onNodeWithTag("table").fetchSemanticsNode().boundsInRoot
        val net = rule.onNodeWithTag(NET_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(5f, net.width)
        assertEquals(table.center.x, net.center.x, 1f)
        assertEquals(table.top - 6, net.top)
        assertEquals(table.bottom + 6, net.bottom)
    }

    @Test
    fun planRowShowsItsPartsAndCanBeClicked() {
        var clicks = 0
        themed {
            PlanRow(
                title = "Falkenberg",
                meta = "Technik",
                modifier = Modifier.width(342.dp).testTag("row"),
                onClick = { clicks++ },
                leading = { Text("2") },
                trailing = { Text("10:00") },
            )
        }

        for (text in listOf("2", "Falkenberg", "Technik", "10:00")) {
            rule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
        }
        rule.onNodeWithTag("row").assertHeightIsAtLeast(60.dp).assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun planRowWithoutActionIsNotClickable() {
        themed { PlanRow(title = "Grundlagen", meta = "6 Übungen", modifier = Modifier.testTag("row")) }

        rule.onNodeWithTag("row").assertHasNoClickAction()
    }

    @Test
    fun planRowHasALineBelowUnlessItIsTheLast() {
        themed {
            OnMagenta {
                Box(Modifier.background(LightColors.bg)) { PlanRow("A", "B", Modifier.width(300.dp)) }
            }
        }
        val bottom = rule.onNodeWithTag("ground").captureToImage().height - 24 - 1

        assertEquals(LightColors.rule, pixel(100, bottom))
    }

    @Test
    fun lastPlanRowHasNoLine() {
        themed {
            OnMagenta {
                Box(Modifier.background(LightColors.bg)) {
                    PlanRow("A", "B", Modifier.width(300.dp), divider = false)
                }
            }
        }
        val bottom = rule.onNodeWithTag("ground").captureToImage().height - 24 - 1

        assertEquals(LightColors.bg, pixel(100, bottom))
    }
}
