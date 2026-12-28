// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.core.importing.ImportMerge
import de.rholab.stoerspiel.core.importing.ItemKey
import de.rholab.stoerspiel.core.importing.Merge
import de.rholab.stoerspiel.core.importing.Resolution
import de.rholab.stoerspiel.core.json.JsonEmitter
import de.rholab.stoerspiel.core.json.JsonStyle
import de.rholab.stoerspiel.core.model.Document
import de.rholab.stoerspiel.core.model.DocumentKind
import de.rholab.stoerspiel.core.model.Exercise
import de.rholab.stoerspiel.core.model.Plan
import de.rholab.stoerspiel.core.model.Schedule
import de.rholab.stoerspiel.core.security.ImportResult
import de.rholab.stoerspiel.core.security.SafeImporter
import de.rholab.stoerspiel.data.storage.DocumentTreeStore
import de.rholab.stoerspiel.data.storage.FileEntry
import de.rholab.stoerspiel.data.storage.Folder
import de.rholab.stoerspiel.data.storage.SCHEDULE_FILE
import de.rholab.stoerspiel.data.storage.WriteTarget
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

private const val PARALLEL_READS = 8

/** A file that got another id because it was renamed (SPEC 6.2). */
data class Rename(val kind: DocumentKind, val from: String, val to: String)

/**
 * The content of one data folder. Every file is read through [SafeImporter], and only files that changed are read
 * again. All access to the store goes through here, one operation at a time.
 */
class LibraryRepository(private val store: DocumentTreeStore) {
    private class Read(val entry: FileEntry, val file: LibraryFile<Document>) {
        // Without a modification time a change of the same size would go unnoticed.
        fun isCurrent(now: FileEntry) = now.lastModified != 0L && now.name == entry.name &&
            now.size == entry.size && now.lastModified == entry.lastModified
    }

    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    // The part of the folder that the start page needs, only until the whole of it has been read.
    private val early = MutableStateFlow<LibraryState>(LibraryState.Loading)

    /**
     * For the start page, the preview of a plan and starting a training: with a large library the plans and the exercises they use are
     * here long before [state] (SPEC §7). Once [state] is there, this is the same. Not to be taken for the whole
     * folder, so nothing that changes files may rely on it.
     */
    val start: Flow<LibraryState> = combine(mutableState, early) { whole, part ->
        if (whole == LibraryState.Loading) part else whole
    }

    private val mutableRenames = MutableStateFlow(emptyList<Rename>())

    /** In the order they happened, for screens that still hold an old id. */
    val renames: StateFlow<List<Rename>> = mutableRenames.asStateFlow()

    // By the handle of the file. Files that could not be read are not remembered, so that they are tried again.
    private val cache = mutableMapOf<String, Read>()
    private var recovered = false

    /** Reads what changed in the folder. To be called whenever the app becomes visible (SPEC 5.1). */
    suspend fun refresh() = mutex.withLock { reload() }

    /**
     * Writes the exercise. With [refresh] `false` the folder is not read again afterwards; the caller then has to call
     * [refresh] itself. Reading again is what takes the time after a write, and an editor can close without it.
     */
    suspend fun save(exercise: Exercise, refresh: Boolean = true): SaveResult =
        save(WriteTarget.Exercise(exercise.id), exercise, refresh)

    suspend fun save(plan: Plan, refresh: Boolean = true): SaveResult = save(WriteTarget.Plan(plan.id), plan, refresh)

    /**
     * Writes a new exercise, only if there is no file of that name. The check is made here, under the lock and
     * against the folder itself, because a file may have arrived since the library was read (SPEC 6.2).
     */
    suspend fun create(exercise: Exercise, refresh: Boolean = true): CreateResult =
        create(WriteTarget.Exercise(exercise.id), exercise, refresh)

    /** Writes a new plan, only if there is no file of that name (SPEC 6.4). */
    suspend fun create(plan: Plan, refresh: Boolean = true): CreateResult =
        create(WriteTarget.Plan(plan.id), plan, refresh)

    /**
     * Writes the exercise under its new id, lets the plans point at it and deletes the file of [from], all of it or
     * nothing (SPEC 6.2). No other file is replaced.
     */
    suspend fun rename(exercise: Exercise, from: String, refresh: Boolean = true): SaveResult =
        rename(
            Rename(DocumentKind.EXERCISE, from, exercise.id),
            WriteTarget.Exercise(from),
            WriteTarget.Exercise(exercise.id),
            exercise,
            refresh,
        ) { library ->
            library.plans.filterIsInstance<LibraryFile.Valid<Plan>>().map { it.document }
                .filter { plan -> plan.entries.any { it.exercise == from } }
                .map { plan ->
                    val entries = plan.entries.map { if (it.exercise == from) it.copy(exercise = exercise.id) else it }
                    WriteTarget.Plan(plan.id) to plan.copy(entries = entries)
                }
        }

    /** As for an exercise; here it is the schedule that points at the plan. */
    suspend fun rename(plan: Plan, from: String, refresh: Boolean = true): SaveResult =
        rename(
            Rename(DocumentKind.PLAN, from, plan.id),
            WriteTarget.Plan(from),
            WriteTarget.Plan(plan.id),
            plan,
            refresh,
        ) { library ->
            val schedule = (library.schedule as? LibraryFile.Valid)?.document
            if (schedule == null || from !in schedule.days.values) {
                emptyList()
            } else {
                val days = schedule.days.mapValues { if (it.value == from) plan.id else it.value }
                listOf(WriteTarget.Schedule to Schedule(days))
            }
        }

    private suspend fun rename(
        rename: Rename,
        old: WriteTarget,
        new: WriteTarget,
        document: Document,
        refresh: Boolean,
        references: (Library) -> List<Pair<WriteTarget, Document>>,
    ): SaveResult = mutex.withLock {
        withContext(NonCancellable) {
            reload()
            val library = (mutableState.value as? LibraryState.Loaded)?.library
                ?: return@withContext SaveResult.FAILED
            try {
                if (isProtected(old) || filesNamed(new).isNotEmpty()) return@withContext SaveResult.REFUSED
            } catch (_: IOException) {
                return@withContext SaveResult.FAILED
            }
            val outcome = writeAll(listOf(new to document) + references(library), delete = old)
            cache.clear()
            if (outcome == ImportOutcome.DONE) mutableRenames.value += rename
            if (refresh || outcome != ImportOutcome.DONE) reload()
            if (outcome == ImportOutcome.DONE) SaveResult.SAVED else SaveResult.FAILED
        }
    }

    private suspend fun create(target: WriteTarget, doc: Document, refresh: Boolean): CreateResult = mutex.withLock {
        try {
            if (filesNamed(target).isNotEmpty()) return@withLock CreateResult.EXISTS
            write(target, doc)
        } catch (_: IOException) {
            recover()
            reload()
            return@withLock CreateResult.FAILED
        }
        if (refresh) reload()
        CreateResult.CREATED
    }

    suspend fun deleteExercise(id: String, refresh: Boolean = true): DeleteResult = mutex.withLock {
        val deleted = deleting { store.delete(WriteTarget.Exercise(id)) }
        if (refresh || !deleted) reload()
        if (deleted) DeleteResult.DELETED else DeleteResult.FAILED
    }

    /**
     * Deletes the plan and takes its days out of the schedule (SPEC 6.4).
     *
     * @param removed the days the schedule file named it on, so that they can be given back
     */
    suspend fun deletePlan(
        id: String,
        refresh: Boolean = true,
        removed: (List<Weekday>) -> Unit = {},
    ): DeleteResult = mutex.withLock {
        if (!deleting { store.delete(WriteTarget.Plan(id)) }) {
            reload()
            return@withLock DeleteResult.FAILED
        }
        val kept = !removeFromSchedule(id, removed)
        if (refresh) reload()
        if (kept) DeleteResult.DELETED_SCHEDULE_KEPT else DeleteResult.DELETED
    }

    /**
     * Brings a deleted plan back, only if there is no file of its id (SPEC 6.1), and gives it those of its [days] that
     * are still free. A schedule the app cannot read or write stays as it is.
     */
    suspend fun restorePlan(plan: Plan, days: List<Weekday>): CreateResult {
        val created = create(plan, refresh = false)
        if (created == CreateResult.CREATED && days.isNotEmpty()) mutex.withLock { addToSchedule(plan.id, days) }
        refresh()
        return created
    }

    private suspend fun addToSchedule(planId: String, days: List<Weekday>) {
        try {
            val entry = store.scheduleEntry()
            val present = entry?.let {
                val read = read(it) { store.readSchedule { stream -> SafeImporter.read(stream, DocumentKind.SCHEDULE) } }
                (read?.file as? LibraryFile.Valid<*>)?.document as? Schedule ?: return
            }
            val kept = present?.days.orEmpty()
            val free = days.filter { it !in kept }
            if (free.isEmpty()) return
            write(WriteTarget.Schedule, Schedule(kept + free.associateWith { planId }))
            cache.values.removeAll { it.entry.name == SCHEDULE_FILE }
        } catch (_: IOException) {
            recover()
        }
    }

    /**
     * Writes the schedule (SPEC 6.8).
     *
     * @param replaceInvalid whether a schedule file the app cannot read may be replaced; the user has to agree to that
     *   first (SPEC 4.10)
     */
    suspend fun saveSchedule(
        schedule: Schedule,
        replaceInvalid: Boolean = false,
        refresh: Boolean = true,
    ): SaveResult = mutex.withLock {
        try {
            if (!replaceInvalid && isScheduleProtected()) return@withLock SaveResult.REFUSED
            write(WriteTarget.Schedule, schedule)
        } catch (_: IOException) {
            recover()
            reload()
            return@withLock SaveResult.FAILED
        }
        cache.values.removeAll { it.entry.name == SCHEDULE_FILE }
        if (refresh) reload()
        SaveResult.SAVED
    }

    private suspend fun deleting(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (_: IOException) {
        false
    }

    /** @return `false` if the schedule names the plan and could not be changed */
    private suspend fun removeFromSchedule(planId: String, removed: (List<Weekday>) -> Unit): Boolean {
        val entry = try {
            store.scheduleEntry()
        } catch (_: IOException) {
            return false
        } ?: return true
        val read = try {
            read(entry) { store.readSchedule { SafeImporter.read(it, DocumentKind.SCHEDULE) } }
        } catch (_: IOException) {
            null
        }
        val schedule = (read?.file as? LibraryFile.Valid<*>)?.document as? Schedule ?: return false
        if (planId !in schedule.days.values) return true
        return try {
            write(WriteTarget.Schedule, Schedule(schedule.days.filterValues { it != planId }))
            cache.values.removeAll { it.entry.name == SCHEDULE_FILE }
            removed(schedule.days.filterValues { it == planId }.keys.toList())
            true
        } catch (_: IOException) {
            recover()
            false
        }
    }

    /** Whether the schedule file exists and the app cannot read it, so that it must not be replaced (SPEC 4.10). */
    private suspend fun isScheduleProtected(): Boolean {
        val entry = store.scheduleEntry() ?: return false
        val read = read(entry) { store.readSchedule { SafeImporter.read(it, DocumentKind.SCHEDULE) } }
        remember(read)
        return read != null && read.file !is LibraryFile.Valid
    }

    /**
     * Writes those exercises and plans for which there is no file yet; existing files are never touched (SPEC 6.9).
     *
     * @return `false` if not all of them could be written
     */
    suspend fun add(documents: List<Document>): Boolean = mutex.withLock {
        val complete = try {
            for (document in documents) {
                val target = when (document) {
                    is Exercise -> WriteTarget.Exercise(document.id)
                    is Plan -> WriteTarget.Plan(document.id)
                    else -> throw IllegalArgumentException("only exercises and plans are added")
                }
                if (filesNamed(target).isEmpty()) write(target, document)
            }
            true
        } catch (_: IOException) {
            recover()
            false
        }
        reload()
        complete
    }

    /**
     * Writes what an import has to write: all of it or nothing (SPEC 4.9). Exercises come first and plans last, so
     * that a plan is never there without them.
     *
     * @param expected what the preview showed; if the folder has changed so that something else would happen now,
     *   nothing is written
     */
    suspend fun import(
        exercises: List<Exercise>,
        plans: List<Plan>,
        choices: Map<ItemKey, Resolution>,
        allowOverwrite: Boolean,
        expected: Merge,
    ): ImportOutcome = mutex.withLock {
        // Once begun it has to end, also when the screen that asked for it is gone.
        withContext(NonCancellable) {
            reload()
            val library = (mutableState.value as? LibraryState.Loaded)?.library
                ?: return@withContext ImportOutcome.FAILED
            val merge = ImportMerge.of(exercises, plans, library.localFiles(), choices, allowOverwrite)
            if (merge != expected) return@withContext ImportOutcome.CHANGED
            val writes = merge.exercises.map { WriteTarget.Exercise(it.id) to it } +
                merge.plans.map { WriteTarget.Plan(it.id) to it }
            val outcome = writeAll(writes)
            cache.clear()
            reload()
            outcome
        }
    }

    /** @param delete a file that goes once everything is written */
    private suspend fun writeAll(
        writes: List<Pair<WriteTarget, Document>>,
        delete: WriteTarget? = null,
    ): ImportOutcome {
        // What each target holds now, `null` if there is no file: that is what a failure goes back to.
        val before = try {
            writes.map { (target, _) ->
                target to if (target == WriteTarget.Schedule) {
                    store.readSchedule { it.readBytes() }
                } else {
                    filesNamed(target).firstOrNull()?.let { entry -> store.read(entry) { it.readBytes() } }
                }
            }
        } catch (_: IOException) {
            return ImportOutcome.FAILED
        }
        var started = 0
        try {
            for ((target, document) in writes) {
                started++
                write(target, document)
            }
            if (delete != null) store.delete(delete)
        } catch (_: IOException) {
            recover()
            var restored = true
            // The write that failed may have removed the old file, so it is undone too.
            for ((target, content) in before.take(started).asReversed()) {
                try {
                    if (content == null) store.delete(target) else store.write(target, content)
                } catch (_: IOException) {
                    restored = false
                }
            }
            recover()
            return if (restored) ImportOutcome.FAILED else ImportOutcome.FAILED_PARTLY
        }
        return ImportOutcome.DONE
    }

    private suspend fun write(target: WriteTarget, document: Document) =
        store.write(target, JsonEmitter.write(document, JsonStyle.FILE).encodeToByteArray())

    private suspend fun filesNamed(target: WriteTarget): List<FileEntry> {
        val folder = requireNotNull(target.folder) { "the schedule has its own rules (SPEC 4.10)" }
        // Some file systems ignore the case of names.
        return store.list(folder).filter { it.name.equals(target.fileName, ignoreCase = true) }
    }

    private suspend fun save(target: WriteTarget, document: Document, refresh: Boolean = true): SaveResult =
        mutex.withLock {
        try {
            if (isProtected(target)) return@withLock SaveResult.REFUSED
            write(target, document)
        } catch (_: IOException) {
            // The write may have stopped after the old file was removed.
            recover()
            reload()
            return@withLock SaveResult.FAILED
        }
        cache.values.removeAll { it.entry.name == target.fileName }
        if (refresh) reload()
        SaveResult.SAVED
    }

    /** Whether the target is a file the app cannot read and therefore must keep. */
    private suspend fun isProtected(target: WriteTarget): Boolean {
        val folder = requireNotNull(target.folder)
        return filesNamed(target).any { entry ->
            read(folder, entry).also(::remember)?.file.let { it != null && it !is LibraryFile.Valid }
        }
    }

    private suspend fun recover() {
        recovered = try {
            store.recoverInterruptedWrites()
            true
        } catch (_: IOException) {
            // Tried again with the next read, which reports if the folder cannot be used at all.
            false
        }
    }

    private suspend fun reload() {
        if (!recovered) recover()
        // Listing a large folder takes time too: the first load does it once for its two steps.
        val listings = mutableMapOf<Folder, List<FileEntry>>()
        if (mutableState.value == LibraryState.Loading) loadStart(listings)
        mutableState.value = try {
            val exercises = load<Exercise>(Folder.EXERCISES, listings)
            val plans = load<Plan>(Folder.PLANS, listings)
            LibraryState.Loaded(Library(exercises, plans, loadSchedule()))
        } catch (_: IOException) {
            LibraryState.Failed
        }
    }

    /** The plans, the exercises they name and the schedule. What is read here is not read again. */
    private suspend fun loadStart(listings: MutableMap<Folder, List<FileEntry>>) {
        try {
            val plans = load<Plan>(Folder.PLANS, listings)
            // The file of an exercise is named after its id (SPEC 4.9).
            val used = plans.filterIsInstance<LibraryFile.Valid<Plan>>()
                .flatMap { plan -> plan.document.entries.map { "${it.exercise}.json" } }
                .toSet()
            val exercises = load<Exercise>(Folder.EXERCISES, listings) { it in used }
            early.value = LibraryState.Loaded(Library(exercises, plans, loadSchedule()))
        } catch (_: IOException) {
            // Reading the whole folder reports it.
        }
    }

    @Suppress("UNCHECKED_CAST") // SafeImporter only accepts documents of the requested kind.
    private suspend fun loadSchedule(): LibraryFile<Schedule>? = store.scheduleEntry()?.let { entry ->
        read(entry) { store.readSchedule { SafeImporter.read(it, DocumentKind.SCHEDULE) } }
            .also(::remember)?.file as LibraryFile<Schedule>?
    }

    @Suppress("UNCHECKED_CAST") // SafeImporter only accepts documents of the requested kind.
    private suspend fun <T : Document> load(
        folder: Folder,
        listings: MutableMap<Folder, List<FileEntry>>,
        wanted: (String) -> Boolean = { true },
    ): List<LibraryFile<T>> {
        val listed = listings.getOrPut(folder) { store.list(folder) }
        val entries = listed.filter { wanted(it.name) }.sortedBy { it.name }
        // Opening files is what takes time with a large library (SPEC §7), so several are read at once. The cache
        // is only filled afterwards, by this coroutine alone.
        val permits = Semaphore(PARALLEL_READS)
        val results = coroutineScope {
            entries.map { entry -> async { permits.withPermit { read(folder, entry) } } }.awaitAll()
        }
        results.forEach(::remember)
        return results.mapNotNull { it?.file as LibraryFile<T>? }
    }

    private fun remember(read: Read?) {
        if (read != null && read.file !is LibraryFile.Unreadable) cache[read.entry.handle] = read
    }

    private suspend fun read(folder: Folder, entry: FileEntry): Read? {
        val kind = when (folder) {
            Folder.EXERCISES -> DocumentKind.EXERCISE
            Folder.PLANS -> DocumentKind.PLAN
            Folder.HISTORY -> return null
        }
        return read(entry) { store.read(entry) { SafeImporter.read(it, kind, entry.name) } }
    }

    /** `null` if the file is gone by now. */
    private suspend fun read(entry: FileEntry, import: suspend () -> ImportResult?): Read? {
        cache[entry.handle]?.takeIf { it.isCurrent(entry) }?.let { return it }
        val result = try {
            import() ?: return null
        } catch (_: FileNotFoundException) {
            return null
        } catch (_: IOException) {
            return Read(entry, LibraryFile.Unreadable(entry.name, entry.lastModified))
        }
        val file = when (result) {
            is ImportResult.Accepted ->
                LibraryFile.Valid(entry.name, entry.lastModified, result.document, result.warnings)
            is ImportResult.Rejected -> LibraryFile.Invalid(entry.name, entry.lastModified, result.issues)
        }
        return Read(entry, file)
    }
}
