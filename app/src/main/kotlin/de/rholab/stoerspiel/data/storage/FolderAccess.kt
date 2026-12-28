// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val READ_AND_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** The persisted permission for the data folder (SPEC 5.1). */
interface FolderAccess {
    /** Keeps the permission the folder picker granted, so that it survives a restart. */
    suspend fun keep(tree: Uri)

    /** Android limits the number of kept permissions, so an old folder is given back. */
    suspend fun release(tree: Uri)

    /** `false` if the permission was withdrawn or the folder is gone. */
    suspend fun isAccessible(tree: Uri): Boolean
}

class SafFolderAccess(
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FolderAccess {

    override suspend fun keep(tree: Uri) = withContext(dispatcher) {
        resolver.takePersistableUriPermission(tree, READ_AND_WRITE)
    }

    override suspend fun release(tree: Uri) = withContext(dispatcher) {
        if (resolver.persistedUriPermissions.any { it.uri == tree }) {
            resolver.releasePersistableUriPermission(tree, READ_AND_WRITE)
        }
    }

    override suspend fun isAccessible(tree: Uri): Boolean = withContext(dispatcher) {
        val kept = resolver.persistedUriPermissions.any {
            it.uri == tree && it.isReadPermission && it.isWritePermission
        }
        kept && isDirectory(tree)
    }

    private fun isDirectory(tree: Uri): Boolean = try {
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        resolver.query(root, arrayOf(Document.COLUMN_MIME_TYPE), null, null)
            ?.use { it.moveToFirst() && it.getString(0) == Document.MIME_TYPE_DIR } == true
    } catch (_: RuntimeException) {
        // A missing folder or provider shows up as different exceptions.
        false
    }
}
