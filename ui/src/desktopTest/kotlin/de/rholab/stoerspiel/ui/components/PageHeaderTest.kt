// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.ui.resources.*
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule

/** The headings of the pages with "Back", with the largest type on a narrow phone. */
class PageHeaderTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.GERMAN)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    @Test
    fun noWordOfAGermanHeadingIsBroken() {
        var titles = emptyList<String>()
        rule.setContent {
            titles = listOf(
                Res.string.plan_editor_title_edit,
                Res.string.editor_title_edit,
                Res.string.schedule_title,
                Res.string.picker_title,
                Res.string.builder_title,
            ).map { stringResource(it) }
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                StoerspielTheme {
                    Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) { for (title in titles) PageHeader(title) {} }
                }
            }
        }

        rule.waitForIdle()
        val broken = titles.flatMap { title ->
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(title).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertFalse(layout.hasVisualOverflow, "$title is cut off")
            (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }
                .filter { !title[it - 1].isWhitespace() && !title[it].isWhitespace() }
                .map { title.substring(0, it) + "|" + title.substring(it) }
        }

        assertEquals(emptyList(), broken)
    }

    private fun show(title: String, fontScale: Float) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = fontScale)) {
            StoerspielTheme { Column(Modifier.width(360.dp)) { PageHeader(title) {} } }
        }
    }

    private fun bounds(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    /** design-projekt.md: "Back" stands at the top right, level with the heading. */
    @Test
    fun backStandsBesideAShortHeading() = assertBesideHeading(1f)

    @Test
    fun backStandsBesideAShortHeadingWithLargeType() = assertBesideHeading(2f)

    private fun assertBesideHeading(scale: Float) {
        show("Ort", scale)

        val back = bounds("Zurück")
        val heading = bounds("Ort")
        assertTrue(back.left >= heading.right, "font scale $scale: not to the right")
        assertTrue(back.top < heading.bottom && heading.top < back.bottom, "font scale $scale: not level")
        assertTrue(back.right > 330, "font scale $scale: not at the edge")
    }

    /** Where a word of the heading does not fit beside it, "Back" keeps its place on a line of its own above. */
    @Test
    fun besideALongWordBackStandsAboveAtTheRight() {
        show("Wochenplanung", 2f)

        val back = bounds("Zurück")
        val heading = bounds("Wochenplanung")
        assertTrue(back.bottom <= heading.top, "not above")
        assertTrue(back.right > 330, "not at the right edge")
    }
}
