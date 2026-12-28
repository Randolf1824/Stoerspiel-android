// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import java.io.FileNotFoundException
import java.io.InputStream

/** The fake of AGENTS.md for repository and ViewModel tests. It has to pass the same contract as the SAF store. */
class InMemoryDocumentTreeStore : DocumentTreeStore {
    private class Entry(val content: ByteArray, val lastModified: Long)

    private val files = mutableMapOf<Pair<Folder?, String>, Entry>()
    private var clock = 1L

    /** Puts a file there without going through the store, as Syncthing or an editor would. */
    fun put(folder: Folder?, name: String, content: ByteArray) {
        files[folder to name] = Entry(content.copyOf(), clock++)
    }

    fun exists(folder: Folder?, name: String) = (folder to name) in files

    override suspend fun ensureFolders() = Unit

    override suspend fun recoverInterruptedWrites() {
        for (key in files.keys.toList()) {
            val target = interruptedTarget(key.first, key.second) ?: continue
            val entry = files.remove(key) ?: continue
            files.putIfAbsent(target.folder to target.fileName, entry)
        }
    }

    override suspend fun list(folder: Folder): List<FileEntry> = files
        .filterKeys { it.first == folder && it.second.endsWith(".json", ignoreCase = true) }
        .map { (key, entry) -> fileEntry(key.second, entry, "${folder.directory}/${key.second}") }

    override suspend fun find(target: WriteTarget): FileEntry? = files[target.folder to target.fileName]?.let {
        fileEntry(target.fileName, it, listOfNotNull(target.folder?.directory, target.fileName).joinToString("/"))
    }

    override suspend fun scheduleEntry(): FileEntry? =
        files[null to SCHEDULE]?.let { fileEntry(SCHEDULE, it, SCHEDULE) }

    override suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T {
        val folder = Folder.entries.first { it.directory == entry.handle.substringBefore('/') }
        val file = files[folder to entry.name] ?: throw FileNotFoundException(entry.name)
        return block(file.content.inputStream())
    }

    override suspend fun <T> readSchedule(block: (InputStream) -> T): T? =
        files[null to SCHEDULE]?.let { block(it.content.inputStream()) }

    override suspend fun write(target: WriteTarget, content: ByteArray) =
        put(target.folder, target.fileName, content)

    override suspend fun delete(target: WriteTarget) {
        files.remove(target.folder to target.fileName)
    }

    private fun fileEntry(name: String, entry: Entry, handle: String) =
        FileEntry(name, entry.content.size.toLong(), entry.lastModified, handle)

    private companion object {
        const val SCHEDULE = "schedule.json"
    }
}
