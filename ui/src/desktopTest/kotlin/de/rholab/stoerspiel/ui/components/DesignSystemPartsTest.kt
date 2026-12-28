// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.center
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.theme.DarkColors
import de.rholab.stoerspiel.ui.theme.LightColors
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule

/** Dialog, text field, tabs and the press layer of the design system. The test density is 1, so a dp is a pixel. */
class DesignSystemPartsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun themed(dark: Boolean = false, content: @Composable () -> Unit) =
        rule.setContent { StoerspielTheme(dark) { content() } }

    @Test
    fun hasTheTokensOfPopups() {
        assertEquals(Color(0xFFEDEDEA), LightColors.overlay)
        assertEquals(Color(0xFF161615), DarkColors.overlay)
        assertEquals(Color(0xFF2A2A29), DarkColors.overlayEdge)
        assertEquals(Color(0xFFB5B5B1), LightColors.handle)
        assertEquals(Color(0xFF5E5E5B), DarkColors.handle)
        // 42 % and 62 % of the near black.
        assertEquals(107, Math.round(LightColors.scrim.alpha * 255))
        assertEquals(158, Math.round(DarkColors.scrim.alpha * 255))
    }

    @Test
    fun aDialogAsksWithCancelOnTheLeftAndConfirmOnTheRight() {
        var confirmed = 0
        var cancelled = 0
        themed {
            AppDialog(
                title = "Delete?",
                onDismissRequest = { cancelled++ },
                confirm = DialogAction("Delete", { confirmed++ }),
                dismiss = DialogAction("Cancel", { cancelled++ }),
                content = { androidx.compose.material3.Text("This cannot be undone.") },
            )
        }

        rule.onNodeWithText("Delete?").assertIsDisplayed()
        rule.onNodeWithText("This cannot be undone.").assertIsDisplayed()
        val cancel = rule.onNodeWithText("Cancel").getUnclippedBoundsInRoot()
        val confirm = rule.onNodeWithText("Delete").getUnclippedBoundsInRoot()
        assertTrue(cancel.left < confirm.left, "cancel stands left of confirm")
        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, confirmed)
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun theButtonsOfADialogAreAtLeast48Tall() {
        themed {
            AppDialog("Quit?", {}, DialogAction("Quit", {}), DialogAction("Stay", {}))
        }

        rule.onNodeWithText("Quit").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Stay").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun aDisabledDialogButtonCannotBePressed() {
        var clicks = 0
        themed { AppDialog("Wait", {}, DialogAction("Go", { clicks++ }, enabled = false), null) }

        rule.onNodeWithText("Go").performClick()

        assertEquals(0, clicks)
    }

    @Test
    fun aTextFieldShowsItsLabelAboveInCapitalsAndTakesInput() {
        var text by mutableStateOf("")
        themed { AppTextField("Name", text, { text = it }) }

        rule.onNodeWithText("NAME").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("Falkenberg")

        assertEquals("Falkenberg", text)
    }

    @Test
    fun aTextFieldShowsItsHintOnlyWhileEmpty() {
        var text by mutableStateOf("")
        themed { AppTextField("Note", text, { text = it }, placeholder = "Anything") }

        rule.onNodeWithText("Anything").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("x")
        rule.onNodeWithText("Anything").assertDoesNotExist()
    }

    @Test
    fun tabsMarkTheChosenOneAndReportATap() {
        var chosen = -1
        themed { Tabs(listOf("Exercises", "Plans"), selected = 0, onSelect = { chosen = it }) }

        rule.onNodeWithText("Exercises").assertIsSelected()
        rule.onNodeWithText("Plans").performClick()

        assertEquals(1, chosen)
    }

    @Test
    fun aSheetSlidesUpFromTheBottom() {
        rule.mainClock.autoAdvance = false
        themed {
            AppSheet(onDismiss = {}) { SheetHeader("Category") }
        }
        rule.mainClock.advanceTimeBy(32)
        val early = rule.onNodeWithText("Category").getUnclippedBoundsInRoot().top
        rule.mainClock.advanceTimeBy(1000)
        val end = rule.onNodeWithText("Category").getUnclippedBoundsInRoot().top

        assertTrue(early > end, "the sheet comes from below: $early > $end")
    }

    @Test
    fun aChoiceInASheetTakesEffectAfterTheSheetHasSlidOut() {
        var chosen = 0
        var open by mutableStateOf(true)
        themed {
            if (open) {
                AppSheet(onDismiss = { open = false }) { closer ->
                    SheetTextButton("Footwork") { closer.close { chosen++ } }
                }
            }
        }

        rule.onNodeWithText("Footwork").performClick()
        rule.waitForIdle()

        assertEquals(1, chosen)
        assertTrue(!open, "the sheet is closed")
        rule.onNodeWithText("Footwork").assertDoesNotExist()
    }

    @Test
    fun aTouchShowsAPressLayerInsteadOfARipple() {
        themed {
            Box(Modifier.testTag("area").size(100.dp).background(LightColors.bg).clickable {})
        }
        val before = rule.onNodeWithTag("area").captureToImage().toPixelMap()[50, 50]

        rule.onNodeWithTag("area").performTouchInput { down(center) }
        rule.waitForIdle()
        val pressed = rule.onNodeWithTag("area").captureToImage().toPixelMap()[50, 50]

        assertEquals(LightColors.bg, before)
        assertNotEquals(before, pressed)
        // 12 % of the near black over the light page is darker, but not much.
        assertTrue(pressed.red < before.red && pressed.red > before.red * 0.8f)
    }

    /** The sorting of the library on a narrow phone with the largest type: a label shrinks before its word breaks. */
    @Test
    fun noWordOfASegmentIsBroken() {
        val labels = listOf("Name", "Kategorie", "Geändert")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme { Segments(labels, selected = 0, onSelect = {}, modifier = Modifier.width(312.dp)) }
            }
        }
        for (label in labels) {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(1, layouts.single().lineCount, label)
        }
    }

    /** design-projekt.md: a choice is never marked by bold text. */
    @Test
    fun chosenChipsAndSegmentsAreNotBold() {
        themed {
            Column {
                SelectChip("Chosen", selected = true, onClick = {})
                SelectChip("Other", selected = false, onClick = {})
                Segments(listOf("First", "Second"), selected = 0, onSelect = {})
            }
        }
        fun weightOf(value: String): FontWeight? {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(value, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.fontWeight
        }

        assertEquals(weightOf("Other"), weightOf("Chosen"))
        assertEquals(weightOf("Second"), weightOf("First"))
    }
}
