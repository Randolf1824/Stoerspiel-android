// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.ui.screens.plan

import de.rholab.stoerspiel.core.diagram.Handedness
import de.rholab.stoerspiel.core.editing.PlanForm
import de.rholab.stoerspiel.core.editing.PlanFormError
import de.rholab.stoerspiel.core.model.Category
import de.rholab.stoerspiel.core.model.PlayStyle
import de.rholab.stoerspiel.core.model.Rubber
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus

/**
 * One entry of the plan as the list shows it (SPEC 6.4).
 *
 * @property title name of the exercise, or its id if the exercise is missing
 * @property duration time of the entry (per player × players) as `mm:ss`; `null` if the exercise is missing
 * @property switch both players do the exercise one after the other
 * @property pause pause after the entry as `mm:ss`
 * @property pauseIgnored the pause stands after the last entry and is not used (SPEC 4.6)
 */
data class PlanEntryRow(
    val number: Int,
    val title: String,
    val missing: Boolean,
    val duration: String?,
    val switch: Boolean,
    val pause: String?,
    val pauseIgnored: Boolean,
)

/** An exercise in the picker. */
data class PickerRow(
    val id: String,
    val name: String,
    val category: Category,
    val duration: String,
    val chosen: Boolean,
)

/**
 * The page on which exercises are added to the plan (SPEC 6.4).
 *
 * @property rows what matches the search and the filters
 * @property chosen number of chosen exercises, also of those the search hides
 * @property full the plan cannot take more than the chosen ones (SPEC 4.9)
 */
data class ExercisePickerState(
    val query: String = "",
    val categories: Set<Category> = emptySet(),
    val playStyles: Set<PlayStyle> = emptySet(),
    val rubbers: Set<Rubber> = emptySet(),
    val filtersOpen: Boolean = false,
    val rows: List<PickerRow> = emptyList(),
    val chosen: Int = 0,
    val full: Boolean = false,
)

/**
 * The sheet of one entry (SPEC 6.4). It works on a copy: nothing counts before "Apply".
 *
 * @property defaultDuration time per player of the exercise; `null` if the exercise is missing
 * @property duration time per player as `mm:ss`; `null` if the exercise is missing
 * @property durationChanged the duration differs
 * @property pause pause after the entry as `mm:ss`; `null` is none
 * @property last the entry is the last one, so that a pause after it is not used
 * @property total time of the entry with both players and its pause
 * @property timeError code of SPEC 4.11 if the last typed duration was refused, as [pauseError] for the pause
 */
data class EntrySheetState(
    val number: Int,
    val count: Int,
    val title: String,
    val exerciseId: String,
    val missing: Boolean = false,
    val defaultDuration: String? = null,
    val defaultSwitch: Boolean = false,
    val duration: String? = null,
    val changed: Boolean = false,
    val durationChanged: Boolean = false,
    val canShorten: Boolean = true,
    val switch: Boolean = false,
    val pause: String? = null,
    val last: Boolean = false,
    val total: String? = null,
    val timeError: String? = null,
    val pauseError: String? = null,
    /** `null` if the exercise has no drawing, which is all the setting changes (SPEC 4.5). */
    val leftHanded: Handedness? = null,
)

/**
 * @property picker the page for adding exercises, or `null` if it is not open
 * @property isNew the id may be chosen; the id of an existing plan follows its name when it is saved (SPEC 6.2)
 * @property total time of the whole plan as `mm:ss`, with countdowns and pauses
 * @property totalComplete `false` if an exercise is missing: [total] is then only a part
 * @property errors of the last attempt to save, shown at their fields until the field is changed
 * @property droppedFields unknown fields of the file, which saving removes (SPEC 4.1); names are safe to show
 * @property dirty there are changes that are not saved
 * @property refused how many saves did not work; each one brings the first error into view
 * @property discardAsked "Discard changes?" is shown
 */
data class PlanEditorUiState(
    val status: EditorStatus,
    val form: PlanForm = PlanForm(id = "", name = ""),
    val isNew: Boolean = true,
    val entries: List<PlanEntryRow> = emptyList(),
    val total: String = "0:00",
    val totalComplete: Boolean = true,
    val errors: List<PlanFormError> = emptyList(),
    val droppedFields: List<String> = emptyList(),
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val discardAsked: Boolean = false,
    val picker: ExercisePickerState? = null,
    val entrySheet: EntrySheetState? = null,
    val refused: Int = 0,
)

sealed interface PlanEditorAction {
    data class NameChanged(val name: String) : PlanEditorAction
    data class DescriptionChanged(val description: String) : PlanEditorAction
    data class IdChanged(val id: String) : PlanEditorAction
    data object Save : PlanEditorAction

    /** The way out without saving; asks first if there are changes. */
    data object Back : PlanEditorAction
    data object ConfirmDiscard : PlanEditorAction
    data object DismissDialog : PlanEditorAction

    data class MoveEntry(val from: Int, val to: Int) : PlanEditorAction
    data class OpenEntry(val index: Int) : PlanEditorAction

    /** The user wants to edit the exercise itself; handled by the navigation. */
    data class OpenExercise(val id: String) : PlanEditorAction
    data class EntryStep(val seconds: Int) : PlanEditorAction
    data class EntryTime(val text: String) : PlanEditorAction
    data class EntrySwitch(val on: Boolean) : PlanEditorAction
    data class EntryLeftHanded(val hands: Handedness) : PlanEditorAction

    data class PauseStep(val seconds: Int) : PlanEditorAction
    data class PauseTime(val text: String) : PlanEditorAction
    data object ApplyEntry : PlanEditorAction
    data object RemoveEntry : PlanEditorAction

    /** The bin in the list, without the sheet. */
    data class DeleteEntry(val index: Int) : PlanEditorAction

    /** Closes the sheet and throws its changes away. */
    data object CloseEntry : PlanEditorAction

    data object OpenPicker : PlanEditorAction
    data class PickerSearch(val query: String) : PlanEditorAction
    data object PickerToggleFilters : PlanEditorAction
    data class PickerToggleCategory(val category: Category) : PlanEditorAction
    data class PickerTogglePlayStyle(val playStyle: PlayStyle) : PlanEditorAction
    data class PickerToggleRubber(val rubber: Rubber) : PlanEditorAction
    data object PickerClearFilters : PlanEditorAction
    data class PickExercise(val id: String) : PlanEditorAction
    data object AddPicked : PlanEditorAction

    /** Back from the picker without adding anything. */
    data object ClosePicker : PlanEditorAction
}
