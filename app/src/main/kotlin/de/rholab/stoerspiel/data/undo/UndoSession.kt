// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.undo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A deletion that can still be taken back (SPEC 6.1).
 *
 * @property name of what was deleted
 * @property restore `false` if it could not be brought back; no file is replaced
 */
class Undo(val name: String, val kind: Kind = Kind.FILE, val restore: suspend () -> Boolean) {
    enum class Kind { FILE, TRAINING }
}

/**
 * The offer to take the last deletion back. It belongs to the app, not to a page: deleting a training closes its
 * page. It ends with the process.
 *
 * @param scope outlives the screens, so that a restoring is finished
 */
class UndoSession(private val scope: CoroutineScope) {
    private val mutableOffer = MutableStateFlow<Undo?>(null)
    val offer: StateFlow<Undo?> = mutableOffer.asStateFlow()

    private val mutableFailed = MutableStateFlow<String?>(null)

    /** The name of what could not be restored. */
    val failed: StateFlow<String?> = mutableFailed.asStateFlow()

    fun offer(undo: Undo) {
        mutableFailed.value = null
        mutableOffer.value = undo
    }

    /** Takes [undo] back, once; a later deletion has replaced it otherwise. */
    fun take(undo: Undo) {
        if (!mutableOffer.compareAndSet(undo, null)) return
        scope.launch { if (!undo.restore()) mutableFailed.value = undo.name }
    }

    /** The message is gone. */
    fun expired(undo: Undo) = mutableOffer.update { if (it === undo) null else it }

    fun failureSeen() {
        mutableFailed.value = null
    }
}
