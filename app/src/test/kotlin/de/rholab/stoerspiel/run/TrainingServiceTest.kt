// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import android.os.LocaleList
import de.rholab.stoerspiel.ui.screens.settings.AppLanguage
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import de.rholab.stoerspiel.StoerspielApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class TrainingServiceTest {
    private val app = ApplicationProvider.getApplicationContext<StoerspielApp>()
    private val session = app.container.training
    private val service = Robolectric.buildService(TrainingService::class.java).create().get()

    private fun send(action: String) {
        service.onStartCommand(Intent(app, TrainingService::class.java).setAction(action), 0, 1)
    }

    private fun notification(): Notification =
        shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()

    private fun start() {
        session.pending = TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 0, ZoneOffset.UTC)
        send(TrainingService.ACTION_START)
    }

    /** The result is written on another thread. */
    private fun waitUntil(condition: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("timed out")
    }

    private fun waiting() = (app.container.sessions.result.value as? PendingResult.Waiting)?.entry

    private fun stopped() = shadowOf(service).isStoppedBySelf

    private fun titles() = notification().actions.map { it.title.toString() }

    /** SPEC 6.10: the notification speaks the chosen language. */
    @Test
    @Config(sdk = [26])
    fun theNotificationSpeaksTheChosenLanguage() {
        val locales = LocaleList.getDefault()
        runBlocking { app.container.settings.setLanguage(AppLanguage.GERMAN) }
        try {
            val german = Robolectric.buildService(TrainingService::class.java).create().get()
            session.pending = TrainingRequest(SAMPLE_BUNDLE, TrainingOptions(), 0, ZoneOffset.UTC)
            german.onStartCommand(Intent(app, TrainingService::class.java).setAction(TrainingService.ACTION_START), 0, 1)

            assertEquals(listOf("Pause", "Überspringen", "Beenden"), titles())
        } finally {
            runBlocking { app.container.settings.setLanguage(AppLanguage.SYSTEM) }
            LocaleList.setDefault(locales)
        }
    }

    @Test
    fun runsInTheForegroundWithItsNotification() {
        start()

        assertNotNull(session.running.value)
        val notification = notification()
        assertEquals("Get ready: A", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Exercise 1 of 2", notification.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals(listOf("Pause", "Skip", "Stop"), titles())
    }

    @Test
    fun followsTheCommands() {
        start()
        send(TrainingService.ACTION_SKIP)
        assertEquals("A · Player A", notification().extras.getString(Notification.EXTRA_TITLE))

        send(TrainingService.ACTION_PAUSE)
        assertEquals(listOf("Resume", "Skip", "Stop"), titles())

        send(TrainingService.ACTION_STOP)
        waitUntil { stopped() }
        assertNull(session.running.value)
        assertEquals(true, shadowOf(service).isForegroundStopped)
    }

    /** SPEC 6.5, 6.7: "Stop" in the notification leaves the result, which waits for the app to be opened. */
    @Test
    fun endingLeavesTheResultAndEndsOnlyWhenItIsWritten() = runBlocking {
        start()
        send(TrainingService.ACTION_SKIP)

        send(TrainingService.ACTION_STOP)

        assertEquals(true, assertNotNull(waiting()).aborted)
        // The main thread has not heard of the writing yet.
        assertEquals(false, stopped())
        waitUntil { stopped() }
        assertNull(app.container.sessions.snapshot.first())
    }

    /** SPEC 6.7: there is never more than one result. */
    @Test
    fun nothingStartsWhileAResultWaits() {
        start()
        send(TrainingService.ACTION_STOP)
        waitUntil { stopped() }
        val result = assertNotNull(waiting())

        start()

        assertNull(session.running.value)
        assertNull(session.pending)
        assertEquals(result, waiting())
    }

    /** Saved at once and on with the next one, while the last sound of the first still plays. */
    @Test
    fun theNextTrainingCanFollowTheLastSound() {
        start()
        repeat(10) { send(TrainingService.ACTION_SKIP) }
        waitUntil { session.running.value == null }
        app.container.sessions.settle(waiting()!!.uuid)

        start()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

        assertNotNull(session.running.value)
        assertEquals(false, stopped())
    }

    /** The countdown on the lock screen starts again with the phase. */
    @Test
    fun aRestartedPhaseCountsFromTheBeginningInTheNotification() {
        start()
        send(TrainingService.ACTION_SKIP)
        val before = notification().`when`

        Thread.sleep(20)
        send(TrainingService.ACTION_RESTART)

        assertEquals(true, notification().`when` > before)
    }

    /** The last sound plays from the foreground, or Android 17 would silence it. */
    @Test
    fun staysForTheLastSoundAndThenEnds() {
        start()
        // Countdowns, exercises and the pause: more skips than there are phases.
        repeat(10) { send(TrainingService.ACTION_SKIP) }

        val result = assertNotNull(waiting())
        assertEquals(false, result.aborted)
        waitUntil { session.running.value == null }
        assertEquals(false, stopped())

        // SPEC 6.5: ending changes nothing any more.
        send(TrainingService.ACTION_STOP)
        assertEquals(false, stopped())
        assertEquals(result, waiting())

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))

        assertEquals(true, stopped())
        assertEquals(true, shadowOf(service).isForegroundStopped)
        // The result stays until the user has dealt with it.
        service.onDestroy()
        assertEquals(result, waiting())
    }
}
