// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.schedule

import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan

/** A plan can be shown but not started while one of its exercises is missing (SPEC 4.8). */
fun Plan.isStartable(exercises: Map<String, Exercise>): Boolean = entries.all { it.exercise in exercises }
