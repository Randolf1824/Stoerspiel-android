// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.model

/** The content of one file or QR code. Instances built by the validator satisfy every rule of SPEC 4 and 5.3. */
sealed interface Document

/** SPEC 4.4. [duration] is per player. */
data class Exercise(
    val id: String,
    val name: String,
    val category: Category,
    val duration: Duration,
    val playStyles: List<PlayStyle> = emptyList(),
    val rubbers: List<Rubber> = emptyList(),
    val playerSwitch: Boolean = false,
    val language: Language? = null,
    val description: String? = null,
    val diagram: Diagram? = null,
) : Document

/** SPEC 4.6 */
data class Plan(
    val id: String,
    val name: String,
    val entries: List<PlanEntry>,
    val language: Language? = null,
    val description: String? = null,
) : Document

/** [duration] and [playerSwitch] override the exercise; `null` keeps its value. */
data class PlanEntry(
    val exercise: String,
    val duration: Duration? = null,
    val playerSwitch: Boolean? = null,
    val pauseAfter: Duration? = null,
)

/** SPEC 4.7 */
data class Bundle(val plan: Plan, val exercises: List<Exercise>) : Document

/** SPEC 4.10. Days are kept in the order Monday to Sunday. */
data class Schedule(val days: Map<Weekday, String>) : Document
