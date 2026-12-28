// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.samples

import de.rholab.stoerspiel.core.editing.ExerciseField
import de.rholab.stoerspiel.core.editing.ExerciseForm
import de.rholab.stoerspiel.core.editing.FormError
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.exercise.ExerciseEditorUiState

object ExerciseEditorSamples {
    val new = ExerciseEditorUiState(EditorStatus.READY, ExerciseForm(id = "", name = "", category = null, duration = "5m"))

    val existing = ExerciseEditorUiState(
        EditorStatus.READY,
        ExerciseForm(
            id = "falkenberg",
            name = "Falkenberg",
            category = Category.FOOTWORK,
            duration = "5m",
            playStyles = setOf(PlayStyle.ATTACKER),
            rubbers = setOf(Rubber.INVERTED),
            playerSwitch = true,
            language = Language.DE,
            description = "Klassische Beinarbeitsübung.\nRückhand, Vorhand aus der Rückhandseite, Vorhand aus der Vorhandseite.",
        ),
        isNew = false,
    )

    val errors = new.copy(
        form = new.form.copy(id = "falkenberg", name = "Falkenberg", duration = "abc"),
        errors = listOf(
            FormError(ExerciseField.ID, "id.taken"),
            FormError(ExerciseField.CATEGORY, "schema.missing_field"),
            FormError(ExerciseField.DURATION, "duration.syntax"),
        ),
    )

    val droppedFields = existing.copy(droppedFields = listOf("color", "rating"), dirty = true)

    val discard = existing.copy(dirty = true, discardAsked = true)

    val missing = ExerciseEditorUiState(EditorStatus.MISSING, isNew = false)
}
