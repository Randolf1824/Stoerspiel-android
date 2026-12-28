// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.vm

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.model.HistoryEntry
import de.rholab.stoerspiel.core.model.HistoryExercise
import de.rholab.stoerspiel.core.model.Timestamp
import de.rholab.stoerspiel.core.model.Weekday
import de.rholab.stoerspiel.data.db.HistoryDatabase
import de.rholab.stoerspiel.data.repo.HistoryRepository
import de.rholab.stoerspiel.ui.screens.history.LogRow
import de.rholab.stoerspiel.ui.screens.history.LogStatus
import de.rholab.stoerspiel.ui.screens.history.LogUiState
import de.rholab.stoerspiel.ui.screens.history.MonthLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The tab with the saved trainings (SPEC 6.7). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS")
class HistoryViewModelTest {
    private val database = HistoryDatabase.open(ApplicationProvider.getApplicationContext<StoerspielApp>())
    private val history = HistoryRepository(database.history())
    private val locale = Locale.getDefault()
    private var now = "2026-12-24T10:00:00Z"

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
        Locale.setDefault(locale)
    }

    private fun uuid(number: Int) = "3f1c2a9e-7b4d-4e21-9c0a-" + number.toString().padStart(12, '0')

    private fun entry(number: Int, start: String, seconds: Int = 600, partner: String? = null) = HistoryEntry(
        uuid(number),
        assertNotNull(Timestamp.parse(start)),
        "basics",
        "Basics $number",
        Duration(seconds),
        aborted = false,
        listOf(HistoryExercise("a", "A", Duration(seconds), skipped = false)),
        partner,
    )

    private fun viewModel() =
        HistoryViewModel(history, SavedStateHandle()) { Clock.fixed(Instant.parse(now), ZoneOffset.UTC) }

    /** The log is read and prepared on other threads, so this waits in real time. */
    private suspend fun HistoryViewModel.shown(condition: (LogUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5000) { state.first(condition) } }

    private suspend fun HistoryViewModel.ready() = shown { it.status == LogStatus.READY }

    private fun execute(sql: String) = database.openHelper.writableDatabase.execSQL(sql)

    @Test
    fun anEmptyLogIsNotAFailure() = runTest {
        assertEquals(LogUiState(LogStatus.READY), viewModel().ready())
    }

    /** The time of the place it began at decides, also about the month, whatever the zone of the device is now. */
    @Test
    fun groupsByMonthNewestFirst() = runTest {
        history.import(
            listOf(
                entry(1, "2026-11-28T18:05:00+01:00"),
                entry(2, "2026-12-01T00:10:00+14:00", seconds = 41 * 60 + 20, partner = "Jonas"),
                entry(3, "2026-12-15T18:05:00-09:30", seconds = 3600 + 45),
            ),
        )

        val state = viewModel().ready()

        assertEquals(MonthLine("December", 2, 1, 42), state.summary)
        assertEquals(
            listOf("2026-12" to "December 2026", "2026-11" to "November 2026"),
            state.months.map { it.key to it.title },
        )
        assertEquals(
            listOf(
                LogRow(uuid(3), 15, Weekday.TUE, "Tuesday, December 15, 2026 at 18:05", "Basics 3", null, "60:45"),
                LogRow(uuid(2), 1, Weekday.TUE, "Tuesday, December 1, 2026 at 00:10", "Basics 2", "Jonas", "41:20"),
            ),
            state.months.first().rows,
        )
    }

    /** SPEC 6.7: an imported partner can consist of spaces. */
    @Test
    fun aPartnerOfSpacesIsNone() = runTest {
        val noBreakSpace = Char(0xA0)
        history.import(
            listOf(
                entry(1, "2026-12-01T10:00:00+00:00", partner = " $noBreakSpace "),
                entry(2, "2026-12-02T10:00:00+00:00", partner = " Lea "),
            ),
        )

        assertEquals(listOf("Lea", null), viewModel().ready().months.single().rows.map { it.partner })
    }

    /** The year is named as soon as it is over; the day is read again with every ON_START. */
    @Test
    fun theNewYearIsNoticedWhenTheAppComesBack() = runTest {
        history.add(entry(1, "2026-12-15T18:05:00+01:00"))
        val vm = viewModel()
        assertEquals("December", vm.ready().summary?.month)

        now = "2027-01-01T08:00:00Z"
        vm.refresh()

        assertEquals("December 2026", vm.shown { it.summary?.month != "December" }.summary?.month)
    }

    /** The view model outlives a change of the language, which only restarts the activity. */
    @Test
    fun aChangedLanguageIsNoticedWhenTheAppComesBack() = runTest {
        history.add(entry(1, "2026-12-15T18:05:00+01:00"))
        val vm = viewModel()
        vm.ready()

        Locale.setDefault(Locale.GERMANY)
        vm.refresh()

        assertEquals("Dezember 2026", vm.shown { it.summary?.month == "Dezember" }.months.single().title)
    }

    /** The app has no French texts, so there are no French dates between the English ones. */
    @Test
    fun aLanguageTheAppDoesNotSpeakGivesEnglishDates() = runTest {
        Locale.setDefault(Locale.FRANCE)
        history.add(entry(1, "2026-12-15T18:05:00+01:00"))

        assertEquals("December 2026", viewModel().ready().months.single().title)
    }

    @Test
    fun followsTheLog() = runTest {
        val vm = viewModel()
        vm.ready()

        history.add(entry(1, "2026-12-15T18:05:00+01:00"))
        vm.shown { it.months.isNotEmpty() }

        history.delete(uuid(1))
        assertEquals(LogUiState(LogStatus.READY), vm.shown { it.months.isEmpty() })
    }

    @Test
    fun aFailureIsSaidAndCanBeTriedAgain() = runTest {
        history.add(entry(1, "2026-12-15T18:05:00+01:00"))
        execute("ALTER TABLE logged_exercise RENAME TO hidden")
        val vm = viewModel()
        assertEquals(LogUiState(LogStatus.FAILED), vm.shown { it.status == LogStatus.FAILED })

        execute("ALTER TABLE hidden RENAME TO logged_exercise")
        vm.retry()

        assertEquals(1, vm.ready().months.single().rows.size)
    }

    @Test
    fun comingBackTriesAgainAfterAFailure() = runTest {
        execute("ALTER TABLE logged_exercise RENAME TO hidden")
        val vm = viewModel()
        vm.shown { it.status == LogStatus.FAILED }

        execute("ALTER TABLE hidden RENAME TO logged_exercise")
        vm.refresh()

        vm.ready()
    }
}
