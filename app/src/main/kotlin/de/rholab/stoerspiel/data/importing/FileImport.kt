// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.importing

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.core.validation.Issue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** The code of a file that could not be read at all; it belongs to the app, not to the format. */
const val UNREADABLE = "file.unreadable"

/**
 * Reads a file another app gives access to and offers the result to the preview. Only `content://` is read (SPEC
 * 4.9): anything else could name a file of the app itself.
 */
suspend fun ImportSession.offerFile(
    resolver: ContentResolver,
    uri: Uri,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    val file = read(resolver, uri, io, SafeImporter::readShared)
    val source = ImportSource.File(file.name)
    if (file.result == null) {
        offer(Incoming.Refused(source, listOf(Issue(UNREADABLE))))
    } else {
        offer(source, file.result)
    }
}

/** @property result `null` if the file could not be read at all */
class ForeignFile(val name: String?, val result: ImportResult?)

/**
 * Reads a training log the user has chosen (SPEC 5.2). It does not go through the [ImportSession], which takes only
 * what may be shared with the app.
 */
suspend fun readHistory(
    resolver: ContentResolver,
    uri: Uri,
    io: CoroutineDispatcher = Dispatchers.IO,
): ForeignFile = read(resolver, uri, io) { SafeImporter.read(it, DocumentKind.HISTORY) }

private suspend fun read(
    resolver: ContentResolver,
    uri: Uri,
    io: CoroutineDispatcher,
    import: (InputStream) -> ImportResult,
): ForeignFile = withContext(io) {
    // Foreign providers can throw anything.
    val result = try {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("not a content URI")
        resolver.openInputStream(uri)?.use(import)
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }
    ForeignFile(displayName(resolver, uri), result)
}

/** As the sender calls the file, for display only; control characters are not shown. */
private fun displayName(resolver: ContentResolver, uri: Uri): String? = try {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }?.filterNot { it.isISOControl() || it.code in 0x202A..0x202E || it.code in 0x2066..0x2069 }?.take(80)
} catch (_: RuntimeException) {
    null
}
