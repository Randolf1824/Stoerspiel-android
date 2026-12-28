// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.share

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.validation.Issue
import de.rholab.stoerspiel.core.validation.Severity
import de.rholab.stoerspiel.ui.samples.ImportSamples
import de.rholab.stoerspiel.ui.theme.StoerspielTheme
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ImportScreenTest {
    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @Test
    fun aConflictIsDecidedInASheet() = runComposeUiTest {
        val actions = mutableListOf<ImportAction>()
        setContent { StoerspielTheme { ImportScreen(ImportSamples.conflicts) { actions += it } } }

        onNodeWithText("Falkenberg").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("The new one replaces yours.").performClick()
        waitForIdle()
        onNodeWithText("Take over").performClick()

        val key = ImportSamples.conflicts.conflicts.first().key
        assertEquals(listOf(ImportAction.Choose(key, Resolution.OVERWRITE), ImportAction.Confirm), actions)
    }

    /** An unused exercise is written like any other, so it must not be called dropped. */
    @Test
    fun onlyUnknownFieldsAreCalledDropped() = runComposeUiTest {
        val unused = Issue("bundle.unused_exercise", "exercises[1]", severity = Severity.WARNING,
            args = mapOf("id" to "b"))
        setContent {
            StoerspielTheme { ImportScreen(ImportSamples.conflicts.copy(warnings = listOf(unused))) {} }
        }

        onNodeWithText("Notes:").assertExists()
        onNodeWithText("This will be ignored:").assertDoesNotExist()
    }

    @Test
    fun aRefusedImportSaysWhereAndWhy() = runComposeUiTest {
        setContent { StoerspielTheme { ImportScreen(ImportSamples.refused) {} } }

        onNodeWithText("Import not possible").assertExists()
        onNodeWithText("Line 14, column 9 · plan.entries[3].exercise").assertExists()
    }
}
