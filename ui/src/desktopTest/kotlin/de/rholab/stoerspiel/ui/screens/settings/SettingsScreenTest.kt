// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.settings

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.rholab.stoerspiel.ui.resources.Res
import de.rholab.stoerspiel.ui.samples.TodaySamples
import de.rholab.stoerspiel.ui.screens.today.TodayScreen
import de.rholab.stoerspiel.ui.theme.Appearance
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    @Test
    fun changingTheFolderIsReportedAsAction() {
        val actions = mutableListOf<SettingsAction>()
        rule.setContent { StoerspielTheme { SettingsScreen(onAction = { actions.add(it) }) } }

        rule.onNodeWithText("Data folder").performScrollTo().assertIsDisplayed().performClick()

        assertEquals<List<SettingsAction>>(listOf(SettingsAction.ChangeFolder), actions)
    }

    @Test
    fun theLogCanBeBackedUp() {
        val actions = mutableListOf<SettingsAction>()
        rule.setContent { StoerspielTheme { SettingsScreen(onAction = { actions.add(it) }) } }

        rule.onNodeWithText("Back up the log").performScrollTo().performClick()

        assertEquals<List<SettingsAction>>(listOf(SettingsAction.BackUpLog), actions)
    }

    /** SPEC 6.10 "Darstellung". */
    @Test
    fun theAppearanceCanBeChosen() {
        val actions = mutableListOf<SettingsAction>()
        rule.setContent { StoerspielTheme { SettingsScreen(onAction = { actions.add(it) }) } }

        rule.onNodeWithText("System").performScrollTo().assertIsSelected()
        rule.onNodeWithText("Dark").performClick()

        assertEquals<List<SettingsAction>>(listOf(SettingsAction.Theme(Appearance.DARK)), actions)
    }

    /** SPEC 6.10 "Sprache": one row, the choice in a sheet. */
    @Test
    fun theLanguageCanBeChosen() {
        val actions = mutableListOf<SettingsAction>()
        rule.setContent { StoerspielTheme { SettingsScreen(onAction = { actions.add(it) }) } }

        rule.onNodeWithText("Language").performScrollTo().performClick()
        rule.onNodeWithText("Deutsch").performClick()

        assertEquals<List<SettingsAction>>(listOf(SettingsAction.Language(AppLanguage.GERMAN)), actions)
    }

    /** SPEC 6.10 "Über", §9. */
    @Test
    fun aboutNamesVersionLicenceAuthorAndRepository() {
        rule.setContent { StoerspielTheme { SettingsScreen(SettingsUiState(version = "1.2.3")) {} } }

        for (line in listOf("Störspiel 1.2.3", "GPL-3.0-or-later · Randy Bartels", REPOSITORY)) {
            rule.onNodeWithText(line).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun theLicencesOfWhatIsShippedCanBeRead() {
        rule.setContent { StoerspielTheme { SettingsScreen {} } }
        rule.onNodeWithText("Licenses of the libraries").performScrollTo().performClick()

        rule.onNodeWithText("ZXing").performScrollTo().performClick()
        rule.waitUntil(5000) { rule.onAllNodesWithText("Apache License", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun everyLicenceTextIsPackagedAndTheSameAsInTheRepository() = runBlocking {
        for (component in SHIPPED) {
            val text = Res.readBytes(component.file).decodeToString()
            assertTrue(text.length > 500, component.name)
        }
        fun packaged(name: String) = runBlocking { Res.readBytes("files/licenses/$name").decodeToString() }
        assertEquals(File("../../LICENSE").readText(), packaged("GPL-3.0.txt"))
        assertEquals(File("../../licenses/Archivo-OFL.txt").readText(), packaged("Archivo-OFL.txt"))
        assertEquals(File("../../licenses/JSONTestSuite-MIT.txt").readText(), packaged("JSONTestSuite-MIT.txt"))
    }

    @Test
    fun todayScreenShowsItsHeading() {
        rule.setContent { StoerspielTheme { TodayScreen(TodaySamples.due) {} } }

        rule.onNodeWithText("Today").assertIsDisplayed()
    }

    /** design-projekt.md `page-top`: the heading keeps its distance from the status bar. The test window has no insets. */
    @Test
    fun theHeadingsKeepADistanceFromTheTop() {
        rule.setContent { StoerspielTheme { SettingsScreen {} } }
        val settings = rule.onNodeWithText("Settings").fetchSemanticsNode().positionInRoot.y
        assertTrue(settings >= 24f, "settings heading at $settings")

        rule.setContent { StoerspielTheme { TodayScreen(TodaySamples.due) {} } }
        val today = rule.onNodeWithText("Today").fetchSemanticsNode().positionInRoot.y
        assertTrue(today >= 24f, "today heading at $today")
    }
}
