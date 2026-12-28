// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.share

import de.rholab.stoerspiel.core.model.Bundle
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan

/** The plan with all exercises it names (SPEC 4.7); `null` if one of them is not in [exercises]. */
fun bundleOf(plan: Plan, exercises: Map<String, Exercise>): Bundle? =
    Bundle(plan, plan.entries.map { it.exercise }.distinct().map { exercises[it] ?: return null })
