// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.storage

import de.rholab.stoerspiel.core.history.HistoryFiles
import de.rholab.stoerspiel.core.model.Ids
import java.io.InputStream
import java.time.LocalDate

/** The subfolders of the data folder (SPEC 5.1). */
enum class Folder(val directory: String) {
    EXERCISES("exercises"),
    PLANS("plans"),

    /** Only exports of the training log (SPEC 5.2); they do not belong to the library. */
    HISTORY("history"),
}

/**
 * A file as listed; [lastModified] and [size] tell whether it has to be read again. [handle] belongs to the store
 * that listed it and lets it open the file without searching the folder again.
 */
data class FileEntry(val name: String, val size: Long, val lastModified: Long, val handle: String)

/**
 * The only files the app writes. Their names come from validated ids or a date or are fixed (SPEC 4.9), so no other
 * target can be expressed. [folder] is `null` for the data folder itself.
 */
sealed class WriteTarget(val folder: Folder?, val fileName: String) {
    class Exercise(id: String) : WriteTarget(Folder.EXERCISES, jsonName(id))

    class Plan(id: String) : WriteTarget(Folder.PLANS, jsonName(id))

    data object Schedule : WriteTarget(null, SCHEDULE_FILE)

    /** The training log, exported on [date]. */
    class HistoryJson(date: LocalDate) : WriteTarget(Folder.HISTORY, exportName(HistoryFiles.json(date)))

    /** The same for reading on a computer. */
    class HistoryCsv(date: LocalDate) : WriteTarget(Folder.HISTORY, exportName(HistoryFiles.csv(date)))
}

const val SCHEDULE_FILE = "schedule.json"

/** Ending of the file a store writes first and then renames. It must not be `.json`, or it would be listed. */
const val TEMPORARY_SUFFIX = ".tmp"

/**
 * The file that a temporary file called [name] in [folder] was meant to replace, or `null` if the app never writes
 * such a file. Temporary files of other programs must not be touched.
 */
fun interruptedTarget(folder: Folder?, name: String): WriteTarget? {
    if (!name.endsWith(TEMPORARY_SUFFIX)) return null
    val fileName = name.removeSuffix(TEMPORARY_SUFFIX)
    if (folder == null) return WriteTarget.Schedule.takeIf { fileName == it.fileName }
    if (folder == Folder.HISTORY) {
        val date = HistoryFiles.dateOf(fileName) ?: return null
        return listOf(WriteTarget.HistoryJson(date), WriteTarget.HistoryCsv(date)).first { it.fileName == fileName }
    }
    val id = fileName.removeSuffix(".json")
    if (id == fileName || !Ids.isValid(id)) return null
    return if (folder == Folder.EXERCISES) WriteTarget.Exercise(id) else WriteTarget.Plan(id)
}

private fun exportName(name: String): String {
    require(HistoryFiles.dateOf(name) != null) { "not a day with a year of four digits" }
    return name
}

private fun jsonName(id: String): String {
    require(Ids.isValid(id)) { "not a valid id" }
    return "$id.json"
}

/**
 * Access to the data folder. All functions throw [java.io.IOException] if the folder cannot be used. The streams
 * passed to the readers carry untrusted data and belong into `SafeImporter`.
 */
interface DocumentTreeStore {
    /** Creates missing subfolders. */
    suspend fun ensureFolders()

    /**
     * Cleans up after writes that did not finish: a left over file takes the place of its missing target and is
     * removed if the target is there. Only files named by [interruptedTarget] are touched.
     */
    suspend fun recoverInterruptedWrites()

    /** Every `.json` file of [folder], including ones the app would never write, such as conflict copies. */
    suspend fun list(folder: Folder): List<FileEntry>

    /** The file [target] stands for, whatever its ending, or `null` if there is none. */
    suspend fun find(target: WriteTarget): FileEntry?

    suspend fun scheduleEntry(): FileEntry?

    /**
     * @param entry as returned by [list] or [find]
     * @throws java.io.FileNotFoundException if the file is gone by now
     */
    suspend fun <T> read(entry: FileEntry, block: (InputStream) -> T): T

    /** `null` if there is no schedule yet. */
    suspend fun <T> readSchedule(block: (InputStream) -> T): T?

    suspend fun write(target: WriteTarget, content: ByteArray)

    /** Does nothing if the file does not exist. */
    suspend fun delete(target: WriteTarget)
}
