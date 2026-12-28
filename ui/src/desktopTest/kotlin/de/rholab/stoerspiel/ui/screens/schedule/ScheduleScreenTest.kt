// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.schedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.ui.samples.ScheduleSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The week schedule editor (SPEC 6.8). */
class ScheduleScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val previousLocale = Locale.getDefault()
    private val actions = mutableListOf<ScheduleAction>()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun tearDown() = Locale.setDefault(previousLocale)

    private fun show(state: ScheduleUiState) = rule.setContent {
        StoerspielTheme(false) {
            Box(Modifier.size(412.dp, 900.dp)) { ScheduleScreen(state, actions::add) }
        }
    }

    private fun text(value: String, substring: Boolean = false) = rule.onNodeWithText(value, substring = substring)

    @Test
    fun showsTheWeekWithHints() {
        show(ScheduleSamples.week)

        text("Mon").assertIsDisplayed()
        text("Sun").assertIsDisplayed()
        text("Plan is missing", substring = true).assertIsDisplayed()
        text("Today").assertIsDisplayed()
        text("Save").assertIsDisplayed()
    }

    @Test
    fun aRowOpensTheChoiceForItsDay() {
        show(ScheduleSamples.week)
        text("Mon").performClick()

        assertEquals(listOf<ScheduleAction>(ScheduleAction.OpenDay(Weekday.MON)), actions)
    }

    @Test
    fun theSheetOffersNoTrainingAndEveryPlan() {
        show(ScheduleSamples.picking)

        rule.onNode(hasText("Footwork intense") and isSelectable()).performClick()
        rule.waitForIdle()

        assertEquals(ScheduleAction.ChoosePlan("footwork"), actions.first())
    }

    @Test
    fun anUnreadableFileIsAnnounced() {
        show(ScheduleSamples.invalid)

        text("schedule.json", substring = true).assertIsDisplayed()
    }
}
