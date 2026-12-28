// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The buttons of the RueckfrageDialog on a phone, also with the largest type of Android. A dp is a pixel here. */
@OptIn(ExperimentalTestApi::class)
class AppDialogTest {
    private val locale = Locale.getDefault()

    @AfterTest
    fun tearDown() = Locale.setDefault(locale)

    /** What the dialogs of the app ask with: dismiss to confirm. */
    private val buttons = listOf(
        Res.string.editor_cancel to Res.string.import_overwrite,
        Res.string.editor_cancel to Res.string.delete_confirm,
        Res.string.editor_cancel to Res.string.copy_confirm,
        Res.string.editor_cancel to Res.string.schedule_replace_confirm,
        Res.string.discard_keep to Res.string.discard_confirm,
        Res.string.result_discard_keep to Res.string.discard_confirm,
        Res.string.run_keep_going to Res.string.run_stop,
        Res.string.starter_skip to Res.string.starter_insert,
        Res.string.starter_skip to Res.string.starter_retry,
    )

    private fun DesktopComposeUiTest.bounds(text: String): DpRect = onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun DesktopComposeUiTest.assertNoWordIsBroken(text: String, case: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        for (line in 0 until layout.lineCount - 1) {
            assertEquals(' ', text[layout.getLineEnd(line) - 1], "$case: line $line of '$text' ends within a word")
        }
    }

    /** Shows every pair of buttons and hands its bounds to [check], after making sure that both can be read. */
    private fun everyDialog(language: Locale, fontScale: Float, check: (String, DpRect, DpRect) -> Unit) {
        Locale.setDefault(language)
        for (pair in buttons) {
            runDesktopComposeUiTest(width = 412, height = 915) {
                var texts = "" to ""
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                        StoerspielTheme(false) {
                            texts = stringResource(pair.first) to stringResource(pair.second)
                            AppDialog("?", {}, DialogAction(texts.second, {}), DialogAction(texts.first, {}))
                        }
                    }
                }
                val case = "$language $fontScale $texts"
                assertNoWordIsBroken(texts.first, case)
                assertNoWordIsBroken(texts.second, case)
                check(case, bounds(texts.first), bounds(texts.second))
            }
        }
    }

    @Test
    fun withNormalTypeTheButtonsStandSideBySide() {
        for (language in listOf(Locale.GERMANY, Locale.UK)) {
            everyDialog(language, 1f) { case, dismiss, confirm ->
                assertEquals(dismiss.top, confirm.top, case)
                assertEquals(dismiss.height, confirm.height, case)
                assertEquals(dismiss.width, confirm.width, case)
                assertTrue(dismiss.right < confirm.left, case)
            }
        }
    }

    @Test
    fun withTheLargestTypeNoWordIsBroken() {
        for (language in listOf(Locale.GERMANY, Locale.UK)) {
            everyDialog(language, 2f) { case, dismiss, confirm ->
                assertEquals(dismiss.width, confirm.width, case)
                val beside = dismiss.top == confirm.top && dismiss.right < confirm.left
                val below = dismiss.left == confirm.left && dismiss.bottom < confirm.top
                assertTrue(beside || below, "$case: $dismiss $confirm")
            }
        }
    }

    @Test
    fun buttonsThatDoNotFitSideBySideStandBelowEachOther() = runDesktopComposeUiTest(width = 412, height = 915) {
        val pressed = mutableListOf<String>()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                StoerspielTheme(false) {
                    AppDialog(
                        "Export überschreiben?",
                        {},
                        DialogAction("Überschreiben", { pressed += "confirm" }),
                        DialogAction("Abbrechen", { pressed += "dismiss" }),
                    )
                }
            }
        }

        val dismiss = bounds("Abbrechen")
        val confirm = bounds("Überschreiben")
        assertEquals(12.dp, confirm.top - dismiss.bottom)
        // The whole width inside the dialog.
        assertEquals((412 - 4 * 24).dp, confirm.width)
        onNodeWithText("Überschreiben").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Abbrechen").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("confirm", "dismiss"), pressed)
    }

    @Test
    fun aSingleButtonTakesTheWholeWidth() = runDesktopComposeUiTest(width = 412, height = 915) {
        setContent { StoerspielTheme(false) { AppDialog("Fertig?", {}, DialogAction("Fertig", {}), null) } }

        assertEquals((412 - 4 * 24).dp, bounds("Fertig").width)
    }

    /** Landscape: the buttons stay in reach, and the text can still be read by scrolling. */
    @Test
    fun aLowWindowKeepsTheButtonsAndRoomForTheText() = runDesktopComposeUiTest(width = 640, height = 360) {
        val text = "Im Ordner „history“ gibt es schon einen Export. Beide Dateien werden neu geschrieben."
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                StoerspielTheme(false) {
                    AppDialog(
                        "Diesen Export überschreiben?",
                        {},
                        DialogAction("Überschreiben und ersetzen", {}),
                        DialogAction("Donaudampfschiff", {}),
                    ) { Text(text) }
                }
            }
        }

        onNodeWithText("Donaudampfschiff").assertIsDisplayed()
        onNodeWithText("Überschreiben und ersetzen").assertIsDisplayed()
        assertTrue(bounds("Überschreiben und ersetzen").bottom <= 360.dp)
        val shown = onNodeWithText(text).fetchSemanticsNode().boundsInRoot.height
        assertTrue(shown >= 48f, "only $shown of the text can be seen")
    }
}
