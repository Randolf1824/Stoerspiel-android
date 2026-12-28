// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import de.rholab.stoerspiel.core.history.HistoryField
import de.rholab.stoerspiel.core.history.partnerSuggestions
import de.rholab.stoerspiel.data.repo.HistoryState
import de.rholab.stoerspiel.ui.screens.history.LogFieldsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/** Far more than a field accepts. A huge text from the clipboard would be too much for the state of the activity. */
internal const val KEPT_CHARS = 10_000

/** With [text] in [field], whose errors are thereby out of date. */
internal fun LogFieldsState.typed(field: HistoryField, text: String) = copy(
    form = if (field == HistoryField.PARTNER) form.copy(partner = text) else form.copy(note = text),
    errors = errors.filterNot { it.field == field },
)

/** Partners of earlier trainings for what is typed (SPEC 6.7). Without the log there are none. */
internal fun suggestions(log: Flow<HistoryState?>, partner: Flow<String>): Flow<List<String>> =
    combine(log, partner.distinctUntilChanged()) { state, typed ->
        val entries = (state as? HistoryState.Loaded)?.entries.orEmpty()
        // What stands in the field needs no row below it.
        partnerSuggestions(entries, typed).filter { it != typed.trim() }
    }.flowOn(Dispatchers.Default)
