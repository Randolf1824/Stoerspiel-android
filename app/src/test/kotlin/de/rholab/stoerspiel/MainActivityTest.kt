// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel

import de.rholab.stoerspiel.data.repo.HistoryState
import kotlinx.coroutines.flow.first
import android.app.Activity
import android.app.UiModeManager
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.storage.FakeDocumentsProvider
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import de.rholab.stoerspiel.ui.theme.Appearance
import de.rholab.stoerspiel.ui.theme.DarkColors
import de.rholab.stoerspiel.run.UUID_1
import de.rholab.stoerspiel.run.UUID_2
import de.rholab.stoerspiel.vm.DataFolderViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowUIModeManager
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

private const val CHOOSE = "Choose folder"

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class MainActivityTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @get:Rule
    val temporary = TemporaryFolder()

    private val sessions = ApplicationProvider.getApplicationContext<StoerspielApp>().container.sessions

    @Before
    fun setUp() = Locale.setDefault(Locale.ENGLISH)

    /** What is read from the disk comes from other threads. */
    private fun waitFor(text: String) = rule.waitUntil(5000) {
        shadowOf(Looper.getMainLooper()).idle()
        rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun finishTraining() {
        val start = assertNotNull(Timestamp.parse("2026-10-21T18:05:00+02:00"))
        val exercise = HistoryExercise("a", "A", Duration(60), skipped = false)
        val entry = HistoryEntry(UUID_1, start, "p", "Basics", Duration(60), aborted = false, listOf(exercise))
        sessions.finish(History(start, listOf(entry)))
    }

    /** SPEC 6.10: the chosen appearance holds from the first picture on, also for the system bars. */
    @Test
    @Config(qualifiers = "en-notnight")
    fun aChosenDarkAppearanceHoldsFromTheStart() {
        val settings = ApplicationProvider.getApplicationContext<StoerspielApp>().container.settings
        runBlocking { settings.setAppearance(Appearance.DARK) }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity {
                    val bars = WindowCompat.getInsetsController(it.window, it.window.decorView)
                    assertFalse(bars.isAppearanceLightStatusBars)
                    assertFalse(bars.isAppearanceLightNavigationBars)
                    assertEquals(DarkColors.bg.toArgb(), (it.window.decorView.background as ColorDrawable).color)
                }
            }
        } finally {
            runBlocking { settings.setAppearance(Appearance.SYSTEM) }
        }
    }

    /**
     * SPEC 6.10: Android draws the window of the start before the app runs. It takes the colours of the choice only
     * if Android is told about it.
     */
    @Test
    @Config(sdk = [31, 37], qualifiers = "en-notnight")
    fun androidLearnsTheChosenAppearanceForTheNextStart() {
        val app = ApplicationProvider.getApplicationContext<StoerspielApp>()
        val shadow = Shadow.extract<ShadowUIModeManager>(app.getSystemService(UiModeManager::class.java))
        try {
            for ((appearance, night) in listOf(
                Appearance.DARK to UiModeManager.MODE_NIGHT_YES,
                Appearance.LIGHT to UiModeManager.MODE_NIGHT_NO,
                Appearance.SYSTEM to UiModeManager.MODE_NIGHT_AUTO,
            )) {
                runBlocking { app.container.settings.setAppearance(appearance) }
                ActivityScenario.launch(MainActivity::class.java).use {
                    rule.waitForIdle()
                    assertEquals(night, shadow.applicationNightMode, "$appearance")
                }
            }
        } finally {
            runBlocking { app.container.settings.setAppearance(Appearance.SYSTEM) }
        }
    }

    private fun chooseLanguage(language: AppLanguage) = runBlocking {
        ApplicationProvider.getApplicationContext<StoerspielApp>().container.settings.setLanguage(language)
    }

    /** SPEC 6.10: texts of the screens, texts of Android and dates follow the choice, also before Android 13. */
    @Test
    @Config(sdk = [26], qualifiers = "en")
    fun aChosenLanguageHoldsFromTheStart() {
        chooseLanguage(AppLanguage.GERMAN)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                waitFor("Ordner wählen")
                scenario.onActivity { assertEquals("Überspringen", it.getString(R.string.notification_skip)) }
                assertEquals("de", Locale.getDefault().language)
            }
        } finally {
            chooseLanguage(AppLanguage.SYSTEM)
        }
    }

    @Test
    fun aNewLanguageTakesEffectAtOnceAndBack() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(CHOOSE)
            try {
                chooseLanguage(AppLanguage.GERMAN)
                waitFor("Ordner wählen")
            } finally {
                chooseLanguage(AppLanguage.SYSTEM)
            }
            waitFor(CHOOSE)
        }
    }

    @Test
    fun aNewLanguageLeavesTheUserOnTheSettings() = openSavedTraining { scenario ->
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("Settings").performClick()
        try {
            chooseLanguage(AppLanguage.GERMAN)
            waitFor("Protokoll sichern")
            rule.onNode(hasText("Einstellungen") and isSelected()).assertIsDisplayed()
        } finally {
            chooseLanguage(AppLanguage.SYSTEM)
        }
    }

    @Test
    fun startsWithAppName() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertEquals("Störspiel", it.title.toString()) }
        }
    }

    /** SPEC 6.7: before everything else, here the choice of the folder. */
    @Test
    fun aWaitingResultComesFirst() {
        finishTraining()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Well done")
            rule.onNodeWithText(CHOOSE).assertDoesNotExist()

            rule.onNodeWithText("Save").performClick()

            waitFor(CHOOSE)
            rule.onNodeWithText("Well done").assertDoesNotExist()
        }
    }

    /** SPEC 6.7: a training ended in the notification, while the app is open. "Back" leaves, nothing is lost. */
    @Test
    fun theFormCoversWhatIsOpenAndBackOnlyLeavesTheApp() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor(CHOOSE)

            finishTraining()
            waitFor("Well done")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            scenario.onActivity { activity: Activity -> assertFalse(activity.isFinishing) }
            rule.onNodeWithText("Well done").assertIsDisplayed()
        }
    }

    /** SPEC 6.7: a question is a window of its own and would lie over the form. It waits below, as the page does. */
    @Test
    fun aQuestionOfTheLogDoesNotCoverTheForm() {
        openSavedTraining {
            rule.onNodeWithContentDescription("Delete training").performClick()
            rule.onNodeWithText("Delete this training?").assertIsDisplayed()

            finishTraining()
            waitFor("Well done")
            rule.onNodeWithText("Delete this training?").assertDoesNotExist()

            rule.onNodeWithText("Save").performClick()
            waitFor("Delete this training?")
            rule.onNodeWithText("Delete").performClick()

            // Back in the log, where only the new training is left.
            waitFor("Basics")
            rule.waitUntil(5000) {
                shadowOf(Looper.getMainLooper()).idle()
                rule.onAllNodes(hasText("Saved plan")).fetchSemanticsNodes().isEmpty()
            }
            rule.onNode(hasText("Log") and isSelected()).assertIsDisplayed()
        }
    }

    /** SPEC 5.2, 6.7: from the log and from the settings; it waits below the form like every other window. */
    @Test
    fun theLogIsBackedUpAndTheSheetDoesNotCoverTheForm() = openSavedTraining {
        rule.onNodeWithText("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Back up the log").performClick()
        waitFor("Export")

        finishTraining()
        waitFor("Well done")
        rule.onNodeWithText("Export").assertDoesNotExist()
        rule.onNodeWithText("Save").performClick()
        waitFor("Export")

        rule.onNodeWithText("Export").performClick()
        waitFor("Exported to the folder “history”")
        assertEquals(2, File(temporary.root, "data/history").listFiles().orEmpty().size)

        // The message goes by itself.
        rule.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            rule.onAllNodes(hasText("Exported to the folder “history”")).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Back up the log").performScrollTo().performClick()
        waitFor("Import")
    }

    /** SPEC 6.7: turning the phone builds everything anew, but what is typed stays. */
    @Test
    fun whatIsTypedForATrainingSurvivesTurningThePhone() = openSavedTraining { scenario ->
        rule.onNodeWithText("Edit").performScrollTo().performClick()
        waitFor("Partner and note")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Jonas")

        scenario.recreate()

        waitFor("Partner and note")
        rule.onAllNodes(hasSetTextAction()).onFirst().assertTextContains("Jonas")
    }

    /** Starts the app with a data folder and one training in the log, and opens that training. */
    /** SPEC 6.1, 6.7: the page of a deleted training closes; the message over the log brings it back. */
    @Test
    fun aDeletedTrainingComesBackWithUndo() = openSavedTraining {
        rule.onNodeWithContentDescription("Delete training").performClick()
        waitFor("Delete this training?")
        rule.onNode(hasText("Delete") and hasClickAction()).performClick()

        waitFor("Training “Saved plan” deleted")
        val app = ApplicationProvider.getApplicationContext<StoerspielApp>()
        assertEquals(emptyList<String>(), runBlocking { app.saved() })
        rule.onNodeWithText("Undo").performClick()

        rule.waitUntil(5000) { runBlocking { app.saved() } == listOf(UUID_2) }
    }

    private suspend fun StoerspielApp.saved() =
        (container.history.state.first() as HistoryState.Loaded).entries.map { it.uuid }

    private fun openSavedTraining(block: (ActivityScenario<MainActivity>) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<StoerspielApp>()
        FakeDocumentsProvider.install(temporary.newFolder("data"))
        val start = assertNotNull(Timestamp.parse("2026-10-20T18:05:00+02:00"))
        val exercise = HistoryExercise("a", "A", Duration(60), skipped = false)
        val saved = HistoryEntry(UUID_2, start, "p", "Saved plan", Duration(60), aborted = false, listOf(exercise))
        runBlocking { app.container.history.add(saved) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor(CHOOSE)
            scenario.onActivity {
                ViewModelProvider(it, app.container.viewModels)[DataFolderViewModel::class.java]
                    .folderChosen(FakeDocumentsProvider.treeUri)
            }
            waitFor("No, thanks")
            rule.onNodeWithText("No, thanks").performClick()
            rule.onNodeWithText("Log").performClick()
            waitFor("Saved plan")
            rule.onNodeWithText("Saved plan").performClick()
            rule.waitForIdle()
            block(scenario)
        }
    }
}
