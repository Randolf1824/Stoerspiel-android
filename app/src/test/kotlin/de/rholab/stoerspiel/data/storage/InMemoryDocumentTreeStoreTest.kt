// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

class InMemoryDocumentTreeStoreTest : DocumentTreeStoreContract() {
    override val store = InMemoryDocumentTreeStore()

    override fun put(folder: Folder?, name: String, content: ByteArray) = store.put(folder, name, content)

    override fun exists(folder: Folder?, name: String) = store.exists(folder, name)
}
