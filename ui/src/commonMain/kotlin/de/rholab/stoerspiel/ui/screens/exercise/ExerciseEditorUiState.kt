// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.exercise

import de.rholab.stoerspiel.core.diagram.DiagramEdit
import de.rholab.stoerspiel.core.editing.ExerciseForm
import de.rholab.stoerspiel.core.editing.FormError
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.Language
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber

enum class EditorStatus {
    LOADING,
    READY,

    /** The exercise to edit is not there (any more) or the folder cannot be read. */
    MISSING,
}

/**
 * @property isNew the id may be chosen; the id of an existing exercise follows its name when it is saved (SPEC 6.2)
 * @property errors of the last attempt to save, shown at their fields until the field is changed
 * @property droppedFields unknown fields of the file, which saving removes (SPEC 4.1); names are safe to show
 * @property dirty there are changes that are not saved
 * @property saveFailed the file could not be written
 * @property discardAsked "Discard changes?" is shown
 * @property refused how many saves did not work; each one brings the first error into view
 * @property builder the drawing while the diagram builder is open (SPEC 6.3)
 */
data class ExerciseEditorUiState(
    val status: EditorStatus,
    val form: ExerciseForm = ExerciseForm(id = "", name = "", category = null, duration = ""),
    val isNew: Boolean = true,
    val errors: List<FormError> = emptyList(),
    val droppedFields: List<String> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val discardAsked: Boolean = false,
    val refused: Int = 0,
    val builder: DiagramEdit? = null,
)

sealed interface ExerciseEditorAction {
    /** Opening the codes is up to the activity. */
    data object Share : ExerciseEditorAction

    data class NameChanged(val name: String) : ExerciseEditorAction
    data class IdChanged(val id: String) : ExerciseEditorAction
    data class CategoryChosen(val category: Category) : ExerciseEditorAction
    data class DurationChanged(val duration: String) : ExerciseEditorAction

    /** The + and − buttons, by [seconds] */
    data class StepDuration(val seconds: Int) : ExerciseEditorAction
    data class TogglePlayStyle(val playStyle: PlayStyle) : ExerciseEditorAction
    data class ToggleRubber(val rubber: Rubber) : ExerciseEditorAction

    /** `null` for "not given" */
    data class LanguageChosen(val language: Language?) : ExerciseEditorAction
    data class DescriptionChanged(val description: String) : ExerciseEditorAction
    data object Save : ExerciseEditorAction

    data object OpenDiagram : ExerciseEditorAction
    data class DiagramEdited(val edit: DiagramEdit) : ExerciseEditorAction

    /** "Done" in the builder: the drawing goes into the form; nothing is written yet. */
    data object CloseDiagram : ExerciseEditorAction

    /** The way out without saving; asks first if there are changes. */
    data object Back : ExerciseEditorAction
    data object ConfirmDiscard : ExerciseEditorAction
    data object DismissDialog : ExerciseEditorAction
}
