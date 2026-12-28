// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.importing

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** A plan on its way to another app (SPEC 4.9): a copy in the cache, handed out through the FileProvider. */
class SharedFile(val name: String, val content: ByteArray)

/**
 * The share menu of Android for [file]; the receiver may read it and nothing else. Writes the file, so not to be
 * called on the main thread.
 */
fun shareIntent(context: Context, file: SharedFile): Intent {
    val folder = File(context.cacheDir, "share")
    // Only the latest one stays behind.
    folder.listFiles()?.forEach { it.delete() }
    folder.mkdirs()
    val target = File(folder, file.name).apply { writeBytes(file.content) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", target)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The share menu shows a preview and needs the permission as well.
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, null)
}
