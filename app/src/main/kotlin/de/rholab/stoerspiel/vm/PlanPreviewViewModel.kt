// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.library.planTotal
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.data.repo.LibraryFile
import de.rholab.stoerspiel.data.repo.LibraryRepository
import de.rholab.stoerspiel.data.repo.LibraryState
import de.rholab.stoerspiel.ui.screens.exercise.EditorStatus
import de.rholab.stoerspiel.ui.screens.preview.PlanPreviewUiState
import de.rholab.stoerspiel.ui.screens.preview.PreviewRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** What the preview shows of the plan [planId]; it follows the data folder. */
class PlanPreviewViewModel(
    private val repository: LibraryRepository,
    private val planId: String,
    countdown: Flow<Duration?> = flowOf(DEFAULT_COUNTDOWN),
) : ViewModel() {
    private val since = repository.renames.value.size

    /** The id of the plan by now: saving it under another name changes it (SPEC 6.2). */
    val currentId: String
        get() = repository.renames.value.drop(since)
            .filter { it.kind == DocumentKind.PLAN }
            .fold(planId) { id, rename -> if (id == rename.from) rename.to else id }

    val state: StateFlow<PlanPreviewUiState> = combine(repository.start, countdown, ::uiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlanPreviewUiState(EditorStatus.LOADING))

    private fun uiState(library: LibraryState, countdown: Duration?): PlanPreviewUiState {
        if (library == LibraryState.Loading) return PlanPreviewUiState(EditorStatus.LOADING)
        val loaded = (library as? LibraryState.Loaded)?.library
        val plans = loaded?.plans.orEmpty().filterIsInstance<LibraryFile.Valid<Plan>>().map { it.document }
        // The old id as long as the folder has not been read again.
        val plan = plans.firstOrNull { it.id == currentId } ?: plans.firstOrNull { it.id == planId }
            ?: return PlanPreviewUiState(EditorStatus.MISSING)
        val exercises = loaded?.exercises.orEmpty().filterIsInstance<LibraryFile.Valid<Exercise>>()
            .associate { it.document.id to it.document }
        val total = planTotal(plan.entries, exercises, countdown)
        val rows = plan.entries.mapIndexed { index, entry ->
            val exercise = exercises[entry.exercise]
            val switch = exercise != null && (entry.playerSwitch ?: exercise.playerSwitch)
            PreviewRow(
                number = index + 1,
                title = exercise?.name ?: entry.exercise,
                // Both players together, as in the plan editor and the design.
                duration = exercise?.let {
                    clockTime(Duration((entry.duration ?: it.duration).seconds * if (switch) 2 else 1))
                },
                switch = switch,
                pause = entry.pauseAfter?.takeIf { index < plan.entries.lastIndex }?.let(::clockTime),
            )
        }
        return PlanPreviewUiState(
            EditorStatus.READY,
            name = plan.name,
            description = plan.description,
            total = clockTime(total.duration),
            totalComplete = total.complete,
            pauses = rows.count { it.pause != null },
            rows = rows,
            countdownSeconds = countdown?.seconds,
        )
    }
}
