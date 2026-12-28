// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException

/**
 * A folder on disk behind the Storage Access Framework. It copies three habits of real providers: creating an existing
 * name yields `name (1)`, a name that does not end as its MIME type wants gets another ending, and writing only
 * truncates if the mode asks for it. Document ids are relative paths.
 */
class FakeDocumentsProvider : DocumentsProvider() {
    lateinit var root: File
    var supportsRename = true

    /** Folder listings are what makes real providers slow. */
    var childQueries = 0

    /** Called when a file is opened for writing. */
    var beforeWrite: () -> Unit = {}

    private fun file(documentId: String): File {
        val file = if (documentId == ROOT) root else File(root, documentId.removePrefix("$ROOT/"))
        if (!file.exists()) throw FileNotFoundException(documentId)
        return file
    }

    private fun id(file: File) = if (file == root) ROOT else "$ROOT/${file.relativeTo(root).path}"

    private fun MatrixCursor.add(file: File) {
        val row = newRow()
        row.add(Document.COLUMN_DOCUMENT_ID, id(file))
        row.add(Document.COLUMN_DISPLAY_NAME, file.name)
        row.add(Document.COLUMN_MIME_TYPE, if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream")
        row.add(Document.COLUMN_SIZE, file.length())
        row.add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
        row.add(Document.COLUMN_FLAGS, if (supportsRename) Document.FLAG_SUPPORTS_RENAME else 0)
    }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(COLUMNS)

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: COLUMNS).apply { add(file(documentId)) }

    override fun queryChildDocuments(parentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        childQueries++
        return MatrixCursor(projection ?: COLUMNS).apply { file(parentId).listFiles().orEmpty().forEach { add(it) } }
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) =
        documentId == parentDocumentId || documentId.startsWith("$parentDocumentId/")

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val parent = file(parentDocumentId)
        val ending = ENDINGS[mimeType]?.takeUnless { displayName.endsWith(it) }.orEmpty()
        var target = File(parent, displayName + ending)
        var number = 1
        while (target.exists()) target = File(parent, "$displayName (${number++})$ending")
        if (mimeType == Document.MIME_TYPE_DIR) target.mkdir() else target.createNewFile()
        return id(target)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val source = file(documentId)
        val target = File(source.parentFile, displayName)
        check(!target.exists() && source.renameTo(target)) { "cannot rename to $displayName" }
        return id(target)
    }

    override fun deleteDocument(documentId: String) {
        check(file(documentId).deleteRecursively())
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        if (mode.startsWith("w")) beforeWrite()
        return ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode))
    }

    companion object {
        const val AUTHORITY = "de.rholab.stoerspiel.test.documents"
        private const val ROOT = "root"
        private val ENDINGS = mapOf("application/json" to ".json", "text/csv" to ".csv", "text/plain" to ".txt")
        private val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
        )

        val treeUri: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT)

        /** Registers the provider for [root]. */
        fun install(root: File): FakeDocumentsProvider {
            val info = ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            }
            val provider = Robolectric.buildContentProvider(FakeDocumentsProvider::class.java).create(info).get()
            provider.root = root
            return provider
        }
    }
}
