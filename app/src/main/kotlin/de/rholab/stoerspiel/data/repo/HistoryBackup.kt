// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import de.rholab.stoerspiel.core.history.HistoryExport
import de.rholab.stoerspiel.core.history.HistoryFiles
import de.rholab.stoerspiel.core.history.exportHistory
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.WriteTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.OffsetDateTime

enum class ExportOutcome {
    DONE,

    /** At least one of the files is there, and the user has not agreed to replace it. */
    EXISTS,

    /** There are no trainings. */
    EMPTY,

    /** More than an import would accept (SPEC 4.9). */
    TOO_LARGE,

    /** The log or the date breaks a rule of the format. */
    REFUSED,

    /** The log cannot be read. */
    LOG_FAILED,

    /** The folder is as it was before. */
    FAILED,

    /** It is not: a file is missing, or the two do not belong together. */
    FAILED_PARTLY,
}

// Far more than an export has. A larger file under its name is none, and it is not read into memory to be kept.
private const val MAX_OLD_BYTES = 16L * 1024 * 1024

/**
 * Writes the whole log to `history/`, as JSON and as CSV (SPEC 5.2), both files or none.
 *
 * @param date names the files; it stays the same while the user is asked whether to replace them
 * @param overwrite whether the user has agreed to replace the files of this day
 */
suspend fun HistoryRepository.export(
    store: DocumentTreeStore,
    date: LocalDate,
    now: OffsetDateTime,
    overwrite: Boolean,
): ExportOutcome {
    val exportedAt: Timestamp
    val targets: List<WriteTarget>
    try {
        exportedAt = Timestamp.of(now)
        targets = listOf(WriteTarget.HistoryJson(date), WriteTarget.HistoryCsv(date))
    } catch (_: IllegalArgumentException) {
        return ExportOutcome.REFUSED
    }
    val entries = when (val log = state.first()) {
        is HistoryState.Loaded -> log.entries
        HistoryState.Failed -> return ExportOutcome.LOG_FAILED
    }
    if (entries.isEmpty()) return ExportOutcome.EMPTY
    try {
        // Asking comes before the work.
        if (!overwrite && targets.any { store.find(it) != null }) return ExportOutcome.EXISTS
        val export = withContext(Dispatchers.Default) { exportHistory(entries, exportedAt) }
        return when (export) {
            HistoryExport.TooLarge -> ExportOutcome.TOO_LARGE
            is HistoryExport.Refused -> ExportOutcome.REFUSED
            is HistoryExport.Ready -> withContext(NonCancellable) {
                // A file may have come in the meantime.
                if (!overwrite && targets.any { store.find(it) != null }) return@withContext ExportOutcome.EXISTS
                store.replace(targets.zip(listOf(export.json, export.csv)))
            }
        }
    } catch (_: IOException) {
        // Only looking at the folder gets here, so nothing has changed.
        return ExportOutcome.FAILED
    }
}

/** The files the import offers, newest first. */
suspend fun importableFiles(store: DocumentTreeStore): List<FileEntry> {
    val files = store.list(Folder.HISTORY).associateBy { it.name }
    return HistoryFiles.importable(files.keys.toList()).mapNotNull(files::get)
}

/** @throws IOException if what is there now cannot be read; nothing is written then */
private suspend fun DocumentTreeStore.replace(files: List<Pair<WriteTarget, ByteArray>>): ExportOutcome {
    val before = files.map { (target, _) -> target to contentOf(target) }
    try {
        for ((target, content) in files) write(target, content)
        return ExportOutcome.DONE
    } catch (_: IOException) {
        attempt { recoverInterruptedWrites() }
    }
    // The write that failed may have removed the old file, so both are looked at.
    for ((target, content) in before.asReversed()) {
        attempt { if (!holds(target, content)) if (content == null) delete(target) else write(target, content) }
    }
    attempt { recoverInterruptedWrites() }
    val restored = attempt { before.all { (target, content) -> holds(target, content) } } ?: false
    return if (restored) ExportOutcome.FAILED else ExportOutcome.FAILED_PARTLY
}

/** `null` if there is no such file. */
private suspend fun DocumentTreeStore.contentOf(target: WriteTarget): ByteArray? {
    val entry = find(target) ?: return null
    // Not every provider knows the size, so it is watched while reading as well.
    if (entry.size > MAX_OLD_BYTES) throw IOException("too large to be kept")
    return read(entry, ::readOld)
}

private fun readOld(input: InputStream): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) return content.toByteArray()
        if (content.size() + count > MAX_OLD_BYTES) throw IOException("too large to be kept")
        content.write(buffer, 0, count)
    }
}

private suspend fun DocumentTreeStore.holds(target: WriteTarget, content: ByteArray?): Boolean =
    contentOf(target).let { if (it == null || content == null) it === content else it.contentEquals(content) }

private suspend fun <T : Any> attempt(block: suspend () -> T): T? = try {
    block()
} catch (_: IOException) {
    null
}
