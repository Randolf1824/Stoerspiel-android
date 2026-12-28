// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import de.rholab.stoerspiel.core.model.Diagram
import de.rholab.stoerspiel.ui.components.AppDialog
import de.rholab.stoerspiel.ui.components.AppTextField
import de.rholab.stoerspiel.ui.components.RemovableChip
import de.rholab.stoerspiel.ui.components.SheetHeader
import de.rholab.stoerspiel.ui.diagram.DiagramView
import de.rholab.stoerspiel.ui.samples.RunSamples
import de.rholab.stoerspiel.ui.samples.TodaySamples
import de.rholab.stoerspiel.ui.screens.run.RunScreen
import de.rholab.stoerspiel.ui.screens.settings.SettingsScreen
import de.rholab.stoerspiel.ui.screens.today.TodayScreen
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** What a screen reader gets to hear (SPEC §7 "Barrierefreiheit"). */
class SemanticsTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) =
        rule.setContent { StoerspielTheme { content() } }

    @Test
    fun aTextFieldCarriesItsLabelAndSaysThatItIsWrong() {
        show { AppTextField("Name", "x", {}, error = true) }

        rule.onNode(hasSetTextAction())
            .assert(hasText("NAME"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
    }

    @Test
    fun thePageAndItsSectionsAreHeadings() {
        show { SettingsScreen {} }

        rule.onNodeWithText("Settings").assert(isHeading())
        rule.onNodeWithText("Training").assert(isHeading())
    }

    @Test
    fun theStartPageHasAHeading() {
        show { TodayScreen(TodaySamples.due) {} }

        rule.onNodeWithText("Today").assert(isHeading())
    }

    @Test
    fun sheetsAndDialogsHaveHeadings() {
        show {
            SheetHeader("Sheet title")
            AppDialog("Dialog title", onDismissRequest = {}, confirm = null, dismiss = null)
        }

        rule.onNodeWithText("Sheet title").assert(isHeading())
        rule.onNodeWithText("Dialog title").assert(isHeading())
    }

    @Test
    fun anEmptyDrawingSaysNothing() {
        show { DiagramView(Diagram()) }

        rule.onNodeWithContentDescription("arrows", substring = true).assertDoesNotExist()
    }

    @Test
    fun theTimeSaysWhatATapDoes() {
        show { RunScreen(RunSamples.running) {} }

        rule.onNodeWithText("03:42").assert(
            SemanticsMatcher("says what a tap does") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == "Large view"
            },
        )
    }

    @Test
    fun aFilterSaysOnceWhatATapDoes() {
        show { RemovableChip("Footwork", "Remove filter Footwork") {} }

        rule.onNodeWithContentDescription("Remove filter Footwork").assert(
            SemanticsMatcher("no second wording") { it.config.getOrNull(SemanticsActions.OnClick)?.label == null },
        )
    }
}
