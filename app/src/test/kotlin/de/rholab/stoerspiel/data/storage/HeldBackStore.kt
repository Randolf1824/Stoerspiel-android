// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import kotlinx.coroutines.CompletableDeferred
import java.io.InputStream

/** A folder in which one file takes forever to read. */
class HeldBackStore(private val files: DocumentTreeStore, private val held: String) : DocumentTreeStore by files {
    val release = CompletableDeferred<Unit>()

    override suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T {
        if (entry.name == held) release.await()
        return files.read(entry, block)
    }
}
