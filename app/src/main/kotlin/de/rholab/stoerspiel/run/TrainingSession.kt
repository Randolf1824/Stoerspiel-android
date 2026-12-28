// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.sequencer.Phase
import de.rholab.stoerspiel.core.sequencer.SequencerState
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.ZoneOffset

/** The settings that count for one training. */
data class TrainingOptions(
    val countdown: Duration? = Duration(5),
    val warning: Boolean = true,
    val alarmSounds: Boolean = false,
    val sounds: Sounds = Sounds(),
)

/**
 * A training that is to begin. [bundle] holds the plan and all of its exercises; [startedAt] is wall clock time and
 * [offset] that of the time zone then (SPEC 5.3).
 */
data class TrainingRequest(
    val bundle: Bundle,
    val options: TrainingOptions,
    val startedAt: Long,
    val offset: ZoneOffset,
    val restore: SequencerState? = null,
)

/** The training as the screens see it. */
data class RunningTraining(
    val bundle: Bundle,
    val phases: List<Phase>,
    val state: SequencerState,
)

/**
 * The bridge between the service, which owns a running training, and the screens (ADR 0008). One per process.
 */
class TrainingSession {
    /** `null` while there is no training; one that is over stays until its result is written. */
    val running = MutableStateFlow<RunningTraining?>(null)

    /** What the service is to start next. */
    var pending: TrainingRequest? = null
}
