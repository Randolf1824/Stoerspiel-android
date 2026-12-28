// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.ui.samples.BackupSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import org.junit.Rule
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The sheet for export and import of the training log (SPEC 5.2, 6.7). */
class BackupSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private val locale = Locale.getDefault()
    private val actions = mutableListOf<BackupAction>()
    private var state by mutableStateOf<BackupUiState?>(null)

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    private fun show(shown: BackupUiState?, fontScale: Float = 1f) {
        state = shown
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                StoerspielTheme { Box(Modifier.size(412.dp, 740.dp)) { BackupSheet(state) { actions += it } } }
            }
        }
        rule.waitForIdle()
    }

    private fun text(text: String, part: Boolean = false) = rule.onNodeWithText(text, substring = part)

    private fun button(text: String): SemanticsNodeInteraction = rule.onNode(hasText(text) and hasClickAction())

    @Test
    fun offersExportAndImport() {
        show(BackupSamples.menu)

        text("Back up the log").assertIsDisplayed()
        text("history/training-log-2026-12-18 as .json and .csv").assertIsDisplayed()
        button("Export").performClick()
        button("Import").performClick()

        assertEquals(listOf(BackupAction.Export, BackupAction.ChooseFile), actions)
    }

    @Test
    fun anEmptyLogCanOnlyBeImported() {
        show(BackupSamples.empty)

        text("There is no training to export yet").assertIsDisplayed().assertIsNotEnabled().performClick()
        button("Import").performClick()

        assertEquals(listOf<BackupAction>(BackupAction.ChooseFile), actions)
    }

    /** Neither a log that is still loading nor one that cannot be read may be exported. */
    @Test
    fun aLogThatIsNotKnownIsNotExported() {
        show(BackupSamples.menu.copy(log = LogAccess.LOADING))
        text("Export").assertIsNotEnabled().performClick()

        state = BackupSamples.menu.copy(log = LogAccess.FAILED)
        rule.waitForIdle()
        text("The log cannot be read. This does not mean that your trainings are lost.").assertIsDisplayed()
        text("Export").assertIsNotEnabled().performClick()

        assertEquals(emptyList(), actions)
    }

    @Test
    fun workIsSaidAndLocksTheRows() {
        show(BackupSamples.exporting)

        text("Exporting the log …").assertIsDisplayed()
        text("Export").assertIsNotEnabled().performClick()
        text("Import").assertIsNotEnabled().performClick()

        assertEquals(emptyList(), actions)
    }

    @Test
    fun everyErrorHasItsOwnText() {
        show(BackupSamples.menu)
        val texts = mapOf(
            BackupError.TOO_LARGE to "The log is too large for one file",
            BackupError.REFUSED to "so that the app can read it again",
            BackupError.LOG_UNREADABLE to "The log cannot be read.",
            BackupError.EXPORT_FAILED to "Your files are unchanged.",
            BackupError.EXPORT_FAILED_PARTLY to "The export failed halfway.",
            BackupError.IMPORT_FAILED to "Nothing was taken over.",
        )
        for (error in BackupError.entries) {
            state = BackupSamples.menu.copy(error = error)
            rule.waitForIdle()
            text(texts.getValue(error), part = true).assertIsDisplayed()
        }
    }

    /** One question for both files. */
    @Test
    fun asksBeforeReplacing() {
        show(BackupSamples.replace)

        rule.onNode(isDialog() and hasAnyDescendant(hasText("Replace the export?")))
            .assertIsDisplayed()
        text("“training-log-2026-12-18”", part = true).assertIsDisplayed()
        button("Overwrite").performClick()
        button("Cancel").performClick()

        assertEquals(listOf(BackupAction.Replace, BackupAction.Keep), actions)
    }

    /** There may be one export per day for years. */
    @Test
    fun showsTheNewestFilesFirstAndTheOthersOnDemand() {
        show(BackupSamples.files)

        button("training-log-2026-11-30.json").performClick()
        text("training-log-2026-11-08.json").assertDoesNotExist()
        button("Show older exports").performScrollTo().performClick()
        text("training-log-2026-11-08.json").performScrollTo().assertIsDisplayed()
        button("Choose another file").performScrollTo().performClick()

        assertEquals(
            listOf(BackupAction.OpenFile("training-log-2026-11-30.json"), BackupAction.PickFile),
            actions,
        )
    }

    @Test
    fun aFileCanBeChosenWithoutExportsAndWithoutTheFolder() {
        show(BackupSamples.noFiles)
        text("There is no export in the folder “history”.").assertIsDisplayed()
        button("Choose another file").performClick()

        state = BackupSamples.folderFailed
        rule.waitForIdle()
        text("The data folder cannot be read. You can still choose a file.").assertIsDisplayed()
        text("There is no export in the folder “history”.").assertDoesNotExist()
        button("Choose another file").performClick()

        assertEquals(listOf<BackupAction>(BackupAction.PickFile, BackupAction.PickFile), actions)
    }

    @Test
    fun nothingIsClaimedWhileTheFolderIsRead() {
        show(BackupSamples.noFiles.copy(work = BackupWork.LISTING))

        text("Looking for exports …").assertIsDisplayed()
        text("There is no export in the folder “history”.").assertDoesNotExist()
    }

    @Test
    fun previewsTheImport() {
        show(BackupSamples.preview)

        text("training-log-2026-12-18.json").assertIsDisplayed()
        text("12 new entries").assertIsDisplayed()
        text("31 already there").assertIsDisplayed()
        button("Take over 12 entries").performClick()

        assertEquals(listOf<BackupAction>(BackupAction.TakeOver), actions)
    }

    @Test
    fun oneEntryIsSingular() {
        show(BackupSamples.menu.copy(step = BackupStep.Preview(null, 1, 0)))

        text("1 new entry").assertIsDisplayed()
        button("Take over 1 entry").assertIsDisplayed()
    }

    @Test
    fun withoutNewEntriesNothingCanBeTakenOver() {
        show(BackupSamples.nothingNew)

        text("Everything is here already.").assertIsDisplayed()
        button("Take over").assertIsNotEnabled()
    }

    /** What is new is only known once the log is. */
    @Test
    fun countsNothingWithoutTheLog() {
        show(BackupSamples.menu.copy(step = BackupStep.Preview("a.json", null, null), log = LogAccess.FAILED))

        text("The log cannot be read. This does not mean that your trainings are lost.").assertIsDisplayed()
        text("new entr", part = true).assertDoesNotExist()
        text("Everything is here already.").assertDoesNotExist()
        button("Take over").assertIsNotEnabled()
    }

    @Test
    fun takesOverOnlyOnce() {
        show(BackupSamples.preview.copy(work = BackupWork.IMPORTING))

        text("Taking over the trainings …").assertIsDisplayed()
        button("Take over 12 entries").assertIsNotEnabled()
    }

    /** A file can give a thousand messages. */
    @Test
    fun aFloodOfWarningsStaysShort() {
        show(BackupSamples.previewWithWarnings)

        text("This will be ignored:").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("mood", substring = true).fetchSemanticsNodes().size <= 10)
        text("and 995 more").performScrollTo().assertIsDisplayed()
        button("Take over 12 entries").performScrollTo().assertIsEnabled()
    }

    @Test
    fun saysWhyAFileIsRefused() {
        show(BackupSamples.refused)

        text("Import not possible").assertIsDisplayed()
        text("The file “training-log-2026-12-18.json” is not a valid training log. Nothing was taken over.")
            .assertIsDisplayed()
        text("Line 11, column 25 · entries[0].total_duration").assertIsDisplayed()
        button("Back").performClick()
        assertEquals(listOf<BackupAction>(BackupAction.ChooseFile), actions)
    }

    @Test
    fun aFileThatCannotBeReadIsNotCalledInvalid() {
        show(BackupSamples.menu.copy(step = BackupStep.Refused("a.json", listOf(Issue("file.unreadable")))))

        text("The file could not be read. Nothing was taken over.").assertIsDisplayed()
        text("not a valid", part = true).assertDoesNotExist()
    }

    @Test
    fun leavesWhenItIsClosed() {
        show(BackupSamples.refused)

        button("Close").performClick()
        rule.waitForIdle()
        assertEquals(listOf<BackupAction>(BackupAction.Close), actions)
        text("Import not possible").assertDoesNotExist()

        // Opened again, it is there again.
        state = BackupSamples.menu.copy(visit = 2)
        rule.waitForIdle()
        text("Back up the log").assertIsDisplayed()

        // And it slides out if the app closes it.
        state = null
        rule.waitForIdle()
        text("Back up the log").assertDoesNotExist()
        assertEquals(1, actions.size)
    }

    @Test
    fun everythingIsReachableWithLargeType() {
        show(BackupSamples.preview, fontScale = 2f)

        button("Take over 12 entries").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        button("Back").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
