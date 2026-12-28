// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule

/** The bottom navigation of the design system with the tabs of SPEC 10 O3. */
class BottomNavigationTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun themed(dark: Boolean = false, content: @Composable () -> Unit) =
        rule.setContent { StoerspielTheme(dark) { content() } }

    @Test
    fun showsTheFourTabsInOrder() {
        assertEquals(listOf(MainTab.TODAY, MainTab.LIBRARY, MainTab.LOG, MainTab.SETTINGS), MainTab.entries)
        themed { BottomNavigation(MainTab.TODAY, {}) }

        // The tests run in English, the default language.
        rule.onNodeWithText("Today").assertIsDisplayed()
        rule.onNodeWithText("Library").assertIsDisplayed()
        rule.onNodeWithText("Log").assertIsDisplayed()
        rule.onNodeWithText("Settings").assertIsDisplayed()
    }

    @Test
    fun marksOnlyTheSelectedTab() {
        themed { BottomNavigation(MainTab.LIBRARY, {}) }

        rule.onNodeWithText("Library").assertIsSelected()
        rule.onNodeWithText("Today").assertIsNotSelected()
        rule.onNodeWithText("Settings").assertIsNotSelected()
    }

    @Test
    fun reportsTheTappedTab() {
        val taps = mutableListOf<MainTab>()
        themed { BottomNavigation(MainTab.TODAY, { taps += it }) }

        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Library").performClick()

        assertEquals(listOf(MainTab.SETTINGS, MainTab.LIBRARY), taps)
    }

    @Test
    fun everyTabIsAtLeastAsTallAsATouchTarget() {
        themed(dark = true) { BottomNavigation(MainTab.TODAY, {}) }

        for (label in listOf("Today", "Library", "Log", "Settings")) {
            rule.onNodeWithText(label).assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun usesTheGermanLabels() {
        Locale.setDefault(Locale.GERMANY)
        themed { BottomNavigation(MainTab.TODAY, {}) }

        rule.onNodeWithText("Heute").assertIsDisplayed()
        rule.onNodeWithText("Bibliothek").assertIsDisplayed()
        rule.onNodeWithText("Protokoll").assertIsDisplayed()
        rule.onNodeWithText("Einstellungen").assertIsDisplayed()
    }

    @Test
    fun theMarkerSlidesToTheTappedTab() {
        rule.mainClock.autoAdvance = false
        var selected by mutableStateOf(MainTab.TODAY)
        themed { BottomNavigation(selected, { selected = it }) }
        rule.mainClock.advanceTimeBy(100)
        fun markerX() = rule.onNodeWithTag(NAV_MARKER_TAG).getUnclippedBoundsInRoot().left
        fun centreOf(label: String) = rule.onNodeWithText(label).getUnclippedBoundsInRoot().let { (it.left + it.right) / 2 }
        val start = markerX()

        rule.onNodeWithText("Settings").performClick()
        rule.mainClock.advanceTimeBy(100)
        val moving = markerX()
        rule.mainClock.advanceTimeBy(400)
        val end = markerX()

        assertTrue(start < centreOf("Today"), "the marker starts below the first tab")
        assertTrue(moving > start && moving < end, "half way the marker is between both tabs: $start < $moving < $end")
        assertTrue(end < centreOf("Settings") && end + 16.dp > centreOf("Settings"), "it ends below the tapped tab")
    }

    @Test
    fun theMarkerIsBelowTheLabel() {
        themed { BottomNavigation(MainTab.LIBRARY, {}) }

        val marker = rule.onNodeWithTag(NAV_MARKER_TAG).assertWidthIsEqualTo(16.dp).assertHeightIsEqualTo(3.dp)
            .getUnclippedBoundsInRoot()
        val label = rule.onNodeWithText("Library", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(marker.top >= label.bottom, "the marker lies below the label")
    }

    /** design-projekt.md, Rückmeldung: the press layer of a tab is rounded and keeps away from the edges. */
    @Test
    fun thePressLayerOfATabIsRoundedAndInset() {
        themed { BottomNavigation(MainTab.TODAY, {}) }
        val tab = rule.onNodeWithText("Settings")
        val before = tab.captureToImage().toPixelMap()

        tab.performTouchInput { down(center) }
        rule.waitForIdle()
        val pressed = tab.captureToImage().toPixelMap()

        val middle = before.height / 2
        assertNotEquals(before[14, middle], pressed[14, middle], "inside the layer")
        assertEquals(before[3, middle], pressed[3, middle], "margin at the side")
        assertEquals(before[before.width / 2, 2], pressed[before.width / 2, 2], "margin at the top")
        assertEquals(before[9, 7], pressed[9, 7], "the corner is rounded")
    }

    private fun layoutOf(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** Four tabs on a Pixel 7a and on a narrow phone: no label is cut off, and all have the same size. */
    @Test
    fun theLabelsFitWhateverTheFontSize() {
        Locale.setDefault(Locale.GERMANY)
        var width by mutableStateOf(412.dp)
        var fontScale by mutableStateOf(1f)
        themed {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                Box(Modifier.size(width, 200.dp)) { BottomNavigation(MainTab.SETTINGS, {}) }
            }
        }

        val sizes = mutableMapOf<Pair<Dp, Float>, Float>()
        for (case in listOf(412.dp to 1f, 412.dp to 2f, 320.dp to 1f, 320.dp to 2f)) {
            width = case.first
            fontScale = case.second
            rule.waitForIdle()
            val layouts = listOf("Heute", "Bibliothek", "Protokoll", "Einstellungen").map(::layoutOf)
            layouts.forEach {
                val needed = it.multiParagraph.maxIntrinsicWidth
                assertTrue(needed <= it.layoutInput.constraints.maxWidth, "${it.layoutInput.text} at $case: $needed")
            }
            sizes[case] = layouts.map { it.layoutInput.style.fontSize.value * fontScale }.distinct().single()
        }

        assertEquals(11f, sizes[412.dp to 1f])
        // Larger type still makes the labels larger, as far as there is room.
        assertTrue(sizes.getValue(412.dp to 2f) > 13f, "$sizes")
    }
}
