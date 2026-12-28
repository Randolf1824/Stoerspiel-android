// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

// Providers append an extension to names that do not fit the MIME type, for example to `x.csv.tmp` with `text/csv`.
// This type keeps every name as it is, so it is used for all files.
private const val MIME_TYPE = "application/octet-stream"

/**
 * [DocumentTreeStore] on a folder chosen with the Storage Access Framework. It lists with one query per folder,
 * because asking for each property of each file separately is too slow for large libraries (SPEC §7).
 *
 * There must be only one store per folder: it keeps [recoverInterruptedWrites] away from files that are being written.
 */
class SafDocumentTreeStore(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DocumentTreeStore {

    private class Child(val entry: FileEntry, val isDirectory: Boolean)

    private val rootId: String get() = DocumentsContract.getTreeDocumentId(tree)

    private val changes = Mutex()

    override suspend fun ensureFolders() = change {
        for (folder in Folder.entries) directory(folder.directory)
    }

    override suspend fun recoverInterruptedWrites() = change {
        // Listing the data folder first also reports a folder that is gone.
        val root = children(rootId)
        recover(root, folder = null)
        for (folder in Folder.entries) {
            val directory = root.firstOrNull { it.isDirectory && it.entry.name == folder.directory } ?: continue
            recover(children(directory.entry.handle), folder)
        }
    }

    /**
     * A provider that cannot rename is overwritten in place, so there a left over may be the only complete copy.
     * Such files stay until the next write of their target.
     */
    private fun recover(children: List<Child>, folder: Folder?) {
        for (child in children) {
            if (child.isDirectory) continue
            val target = interruptedTarget(folder, child.entry.name) ?: continue
            if (!canRename(child.entry.handle)) continue
            val existing = children.firstOrNull { it.entry.name == target.fileName }
            when {
                existing == null -> rename(child.entry.handle, target.fileName)
                !existing.isDirectory -> remove(child.entry.handle)
            }
        }
    }

    override suspend fun list(folder: Folder): List<FileEntry> = io {
        val directory = findDirectory(folder.directory) ?: return@io emptyList()
        children(directory)
            .filter { !it.isDirectory && it.entry.name.endsWith(".json", ignoreCase = true) }
            .map { it.entry }
    }

    override suspend fun find(target: WriteTarget): FileEntry? = io {
        directoryOf(target)?.let { findFile(it, target.fileName) }?.entry
    }

    override suspend fun scheduleEntry(): FileEntry? = io { findFile(rootId, SCHEDULE_FILE)?.entry }

    override suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T = io { open(entry.handle, block) }

    override suspend fun <T> readSchedule(block: (InputStream) -> T): T? = io {
        findFile(rootId, SCHEDULE_FILE)?.let { open(it.entry.handle, block) }
    }

    /**
     * Writes a temporary file and renames it, so that an interrupted write does not leave half a file. Providers
     * that cannot rename are overwritten in place.
     */
    override suspend fun write(target: WriteTarget, content: ByteArray) = change {
        val directory = target.folder?.let { directory(it.directory) } ?: rootId
        val temporaryName = target.fileName + TEMPORARY_SUFFIX
        findFile(directory, temporaryName)?.let { remove(it.entry.handle) }
        val temporary = create(directory, temporaryName, MIME_TYPE)
        overwrite(temporary, content)

        val existing = findFile(directory, target.fileName)
        if (canRename(temporary)) {
            existing?.let { remove(it.entry.handle) }
            rename(temporary, target.fileName)
        } else {
            overwrite(existing?.entry?.handle ?: create(directory, target.fileName, MIME_TYPE), content)
            remove(temporary)
        }
        Unit
    }

    override suspend fun delete(target: WriteTarget) = change {
        directoryOf(target)?.let { findFile(it, target.fileName) }?.let { remove(it.entry.handle) }
        Unit
    }

    /** One change at a time. */
    private suspend fun <T> change(block: () -> T): T = changes.withLock { io(block) }

    /** Providers report problems with all kinds of runtime exceptions, for example a revoked permission. */
    private suspend fun <T> io(block: () -> T): T = withContext(dispatcher) {
        try {
            block()
        } catch (failure: RuntimeException) {
            throw IOException("the data folder cannot be used", failure)
        }
    }

    private fun uri(documentId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)

    private fun children(directoryId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, directoryId)
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
        val cursor = resolver.query(uri, projection, null, null) ?: throw IOException("the folder cannot be listed")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val entry = FileEntry(it.getString(1), it.getLong(3), it.getLong(4), handle = it.getString(0))
                    add(Child(entry, isDirectory = it.getString(2) == Document.MIME_TYPE_DIR))
                }
            }
        }
    }

    private fun directoryOf(target: WriteTarget): String? =
        if (target.folder == null) rootId else findDirectory(target.folder.directory)

    private fun findDirectory(name: String): String? =
        children(rootId).firstOrNull { it.isDirectory && it.entry.name == name }?.entry?.handle

    private fun findFile(directoryId: String, name: String): Child? =
        children(directoryId).firstOrNull { !it.isDirectory && it.entry.name == name }

    private fun directory(name: String): String =
        findDirectory(name) ?: create(rootId, name, Document.MIME_TYPE_DIR)

    private fun create(directoryId: String, name: String, mimeType: String): String {
        val created = DocumentsContract.createDocument(resolver, uri(directoryId), mimeType, name)
            ?: throw IOException("cannot create $name")
        return requireName(DocumentsContract.getDocumentId(created), name)
    }

    private fun rename(documentId: String, name: String) {
        val renamed = DocumentsContract.renameDocument(resolver, uri(documentId), name)
            ?: throw IOException("cannot rename to $name")
        requireName(DocumentsContract.getDocumentId(renamed), name)
    }

    /**
     * Providers choose another name such as `x (1)` if something is in the way. Keeping that document would let
     * copies pile up that the app never reads, so it is removed again.
     */
    private fun requireName(documentId: String, name: String): String {
        val cursor = resolver.query(uri(documentId), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null)
        val actual = cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
        if (actual == name) return documentId
        remove(documentId)
        throw IOException("$name is taken")
    }

    private fun canRename(documentId: String): Boolean {
        val cursor = resolver.query(uri(documentId), arrayOf(Document.COLUMN_FLAGS), null, null) ?: return false
        return cursor.use { it.moveToFirst() && it.getInt(0) and Document.FLAG_SUPPORTS_RENAME != 0 }
    }

    private fun <T> open(documentId: String, block: (InputStream) -> T): T {
        val input = resolver.openInputStream(uri(documentId)) ?: throw IOException("cannot open the file")
        return input.use(block)
    }

    private fun overwrite(documentId: String, content: ByteArray) {
        // "w" alone does not truncate with every provider.
        val output = resolver.openOutputStream(uri(documentId), "wt") ?: throw IOException("cannot write the file")
        output.use { it.write(content) }
    }

    private fun remove(documentId: String) {
        if (!DocumentsContract.deleteDocument(resolver, uri(documentId))) throw IOException("cannot delete the file")
    }
}
