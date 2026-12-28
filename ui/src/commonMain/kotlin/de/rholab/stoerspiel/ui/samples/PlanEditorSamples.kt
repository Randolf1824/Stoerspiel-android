// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.editing.PlanField
import de.rholab.stoerspiel.core.editing.PlanForm
import de.rholab.stoerspiel.core.editing.PlanFormError
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.plan.EntrySheetState
import de.rholab.stoerspiel.ui.screens.plan.ExercisePickerState
import de.rholab.stoerspiel.ui.screens.plan.PickerRow
import de.rholab.stoerspiel.ui.screens.plan.PlanEditorUiState
import de.rholab.stoerspiel.ui.screens.plan.PlanEntryRow

object PlanEditorSamples {
    val new = PlanEditorUiState(EditorStatus.READY, PlanForm(id = "", name = ""))

    val existing = PlanEditorUiState(
        EditorStatus.READY,
        PlanForm(id = "grundlagen-45", name = "Grundlagen 45 min"),
        isNew = false,
        entries = listOf(
            PlanEntryRow(1, "Einspielen", false, "10:00", switch = true, pause = "01:00", pauseIgnored = false),
            PlanEntryRow(2, "Falkenberg", false, "08:00", switch = false, pause = null, pauseIgnored = false),
            PlanEntryRow(3, "Schupf – Topspin", false, "12:00", switch = false, pause = null, pauseIgnored = false),
        ),
        // 3 countdowns of 5 s + 10:00 + 8:00 + 12:00 + the pause of 1:00
        total = "31:15",
    )

    val missingExercise = existing.copy(
        entries = existing.entries + PlanEntryRow(
            4,
            "aufschlag-kurz-alt",
            true,
            null,
            switch = false,
            pause = null,
            pauseIgnored = false,
        ),
        total = "31:15",
        totalComplete = false,
    )

    val ignoredPause = existing.copy(
        entries = existing.entries.dropLast(1) +
            existing.entries.last().copy(pause = "01:00", pauseIgnored = true),
    )

    val errors = new.copy(
        errors = listOf(
            PlanFormError(PlanField.NAME, "string.length", mapOf("min" to "1", "max" to "80")),
            PlanFormError(PlanField.ENTRIES, "array.empty"),
        ),
    )

    val discard = existing.copy(dirty = true, discardAsked = true)

    val picking = existing.copy(
        picker = ExercisePickerState(
            rows = listOf(
                PickerRow("aufschlag", "Aufschlag kurz + Flip", Category.SERVE_RETURN, "06:00", chosen = true),
                PickerRow("block", "Block VH/RH", Category.TECHNIQUE, "16:00", chosen = false),
                PickerRow("falkenberg", "Falkenberg", Category.FOOTWORK, "10:00", chosen = false),
            ),
            chosen = 1,
        ),
    )

    val entrySheet = existing.copy(
        entrySheet = EntrySheetState(
            number = 2,
            count = 3,
            title = "Falkenberg",
            exerciseId = "falkenberg",
            defaultDuration = "05:00",
            duration = "07:30",
            durationChanged = true,
            switch = true,
            total = "15:00",
        ),
    )


    val missing = PlanEditorUiState(EditorStatus.MISSING, isNew = false)
}
