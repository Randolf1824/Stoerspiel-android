// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.run

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule

/** The hint about the battery optimisation, with the largest type on a narrow phone. */
class BackgroundSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.GERMAN)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    @Test
    fun noWordOfALinkIsBroken() {
        rule.setContent {
            // The window of the test is 1024 px wide: 341 dp at this density.
            CompositionLocalProvider(LocalDensity provides Density(density = 3f, fontScale = 2f)) {
                StoerspielTheme { BackgroundSheet(starting = true, {}, {}, {}, {}) }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Benachrichtigungs-Einstellungen", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        assertEquals(1, layouts.single().lineCount)
    }
}
