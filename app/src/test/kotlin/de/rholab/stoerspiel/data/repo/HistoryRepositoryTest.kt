// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.repo

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.data.db.HistoryDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** The training log in the database (SPEC 5.2, 6.7). */
@RunWith(AndroidJUnit4::class)
class HistoryRepositoryTest {
    private val app = ApplicationProvider.getApplicationContext<StoerspielApp>()
    private var database = HistoryDatabase.open(app)
    private var repository = HistoryRepository(database.history())

    @After
    fun tearDown() = database.close()

    private fun uuid(number: Int) = "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0')

    private fun entry(
        number: Int,
        startedAt: String = "2026-10-21T18:05:00+02:00",
        exercises: List<HistoryExercise> = listOf(HistoryExercise("a", "A", Duration(60), skipped = false)),
        partner: String? = null,
        note: String? = null,
    ) = HistoryEntry(
        uuid(number),
        assertNotNull(Timestamp.parse(startedAt)),
        "basics",
        "Basics",
        Duration(60),
        aborted = false,
        exercises,
        partner,
        note,
    )

    private fun trainings(state: HistoryState) = (state as HistoryState.Loaded).entries

    private suspend fun stored() = trainings(repository.state.first()).sortedBy { it.uuid }

    private fun execute(sql: String) = database.openHelper.writableDatabase.execSQL(sql)

    private fun count(table: String) =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test
    fun givesBackExactlyWhatWasSaved() = runTest {
        val emoji = String(Character.toChars(0x1F3D3))
        val entries = listOf(
            entry(
                1,
                "2026-10-21T18:05:09-09:30",
                // The same exercise twice, in the order of the plan and not of the names.
                listOf(
                    HistoryExercise("b", "B", Duration(600), skipped = false),
                    HistoryExercise("a", "A \"quoted\"", Duration(0), skipped = true),
                    HistoryExercise("b", "B", Duration(12), skipped = true),
                ),
                partner = "Jörg $emoji",
                note = "one\n\ttwo $emoji",
            ).copy(aborted = true, totalDuration = Duration(24 * 60 * 60)),
            entry(2, "2026-01-01T00:00:00+00:00"),
            entry(3, "2026-10-25T02:30:00+01:00", note = "after the clock change"),
        )

        entries.forEach { assertTrue(repository.add(it)) }

        assertEquals(entries, stored())
    }

    @Test
    fun keepsTheOrderOfManyExercises() = runTest {
        val entry = entry(1, exercises = List(100) { HistoryExercise("e", "$it", Duration(it), skipped = it % 2 == 0) })

        repository.add(entry)

        assertEquals(listOf(entry), stored())
    }

    @Test
    fun isStillThereAfterARestart() = runTest {
        repository.add(entry(1, note = "note"))
        database.close()

        database = HistoryDatabase.open(app)
        repository = HistoryRepository(database.history())

        assertEquals(listOf(entry(1, note = "note")), stored())
    }

    /** After a death of the process the same result may be saved again (ADR 0018). */
    @Test
    fun savingTwiceKeepsOneTraining() = runTest {
        assertFalse(repository.exists(uuid(1)))

        assertTrue(repository.add(entry(1)))
        assertTrue(repository.exists(uuid(1)))
        assertTrue(repository.add(entry(1)))

        assertEquals(listOf(entry(1)), stored())
        assertFalse(repository.exists(uuid(2)))
    }

    @Test
    fun changesOnlyPartnerAndNote() = runTest {
        repository.add(entry(1, partner = "Jonas"))
        repository.add(entry(2, partner = "Jonas"))

        assertTrue(repository.edit(uuid(1), partner = null, note = "good"))

        assertEquals(listOf(entry(1, note = "good"), entry(2, partner = "Jonas")), stored())
        assertFalse(repository.edit(uuid(3), "x", "y"))
    }

    @Test
    fun deletesATrainingWithItsExercises() = runTest {
        repository.add(entry(1))
        repository.add(entry(2))

        assertTrue(repository.delete(uuid(1)))

        assertEquals(listOf(entry(2)), stored())
        assertEquals(1, count("logged_exercise"))
    }

    /** SPEC 5.2: the local training stays, even if the file differs from it. */
    @Test
    fun anImportOnlyAddsWhatIsNew() = runTest {
        val local = entry(1, note = "mine")
        repository.add(local)
        val exercises = List(3) { HistoryExercise("x", "X", Duration(1), skipped = true) }
        val other = entry(1, exercises = exercises, note = "its")

        assertEquals(1, repository.import(listOf(other, entry(2))))

        assertEquals(listOf(local, entry(2)), stored())
        assertEquals(2, count("logged_exercise"))
        assertEquals(0, repository.import(listOf(other, entry(2))))
    }

    @Test
    fun aFailedImportLeavesNothingBehind() = runTest {
        repository.add(entry(1))
        execute(
            "CREATE TRIGGER fail BEFORE INSERT ON logged_exercise WHEN NEW.exercise_id = 'bad' " +
                "BEGIN SELECT RAISE(ABORT, 'no space'); END",
        )
        val bad = entry(3, exercises = listOf(HistoryExercise("bad", "Bad", Duration(1), skipped = false)))

        assertNull(repository.import(listOf(entry(2), bad)))
        assertFalse(repository.add(bad))

        assertEquals(listOf(entry(1)), stored())
        assertEquals(1, count("training_log"))
    }

    /** More than the variables a statement may have, and as many as one import may bring (SPEC 4.9). */
    @Test
    fun holdsTenThousandTrainings() = runTest(timeout = 2.minutes) {
        val entries = List(10_000) { entry(it) }

        assertEquals(10_000, repository.import(entries))

        assertEquals(entries, stored())
        assertEquals(0, repository.import(entries))
    }

    /** Four bytes per character, 24 MB in all: far more than the 2 MB window through which Android reads. */
    @Test
    fun holdsManyLongNotes() = runTest(timeout = 2.minutes) {
        val note = String(Character.toChars(0x1F3D3)).repeat(2000)
        val entries = List(3000) { entry(it, note = note) }

        assertEquals(3000, repository.import(entries))

        assertEquals(entries, stored())
    }

    @Test
    fun tellsAboutEveryChange() = runTest {
        repository.state.map(::trainings).test(timeout = 1.minutes) {
            assertEquals(emptyList(), awaitItem())

            repository.add(entry(1))
            assertEquals(listOf(entry(1)), awaitItem())

            repository.edit(uuid(1), "Jonas", null)
            assertEquals(listOf(entry(1, partner = "Jonas")), awaitItem())

            repository.delete(uuid(1))
            assertEquals(emptyList(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Not an exception for the screens, and not an empty log either. */
    @Test
    fun aLogThatCannotBeReadIsAFailure() = runTest {
        repository.add(entry(1))
        execute("DROP TABLE logged_exercise")

        assertEquals(listOf<HistoryState>(HistoryState.Failed), repository.state.toList())
    }

    @Test
    fun theAppHasOneLog() = runTest {
        app.container.history.add(entry(1))

        assertEquals(listOf(entry(1)), stored())
    }
}
