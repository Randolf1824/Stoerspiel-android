// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.validation

enum class Severity { ERROR, WARNING }

/**
 * A problem found while reading data from outside (SPEC 4.8, 4.11).
 *
 * @property code language neutral key, translated by the UI
 * @property path field path such as `diagram.arrows[2].spin`, empty for the root and for parser errors
 * @property line 1-based, `null` where no position exists
 * @property column 1-based, counted in Unicode code points
 */
data class Issue(
    val code: String,
    val path: String = "",
    val line: Int? = null,
    val column: Int? = null,
    val severity: Severity = Severity.ERROR,
    val args: Map<String, String> = emptyMap(),
)
