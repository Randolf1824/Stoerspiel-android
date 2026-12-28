// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import de.rholab.stoerspiel.StoerspielApp
import de.rholab.stoerspiel.core.model.History
import de.rholab.stoerspiel.data.settings.chosenLanguage
import de.rholab.stoerspiel.data.settings.inLanguage

private const val NOTIFICATION = 1
private const val TICK_MS = 100L

/** Longer than the melody at the end of a plan. */
private const val LAST_SOUND_MS = 3000L

/**
 * Owns a running training (ADR 0008): sequencer, sounds, wake lock and notification. Screens see it through
 * [TrainingSession] and command it with intents. Everything runs on the main thread, one call after the other.
 *
 * It must be started from the visible app and is never restarted by the system: a service started from the background
 * is silent on Android 17.
 */
class TrainingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var controller: TrainingController? = null
    private var tones: ToneEngine? = null
    private var wakeLock: PowerManager.WakeLock? = null

    /** Phase and pause as shown in the notification. */
    private var shown: Pair<Int, Boolean>? = null

    /** Only the last sound is left of the training. */
    private var lingering = false

    /** The result of the training is on its way to the disk. */
    private var writing = false
    private var destroyed = false

    private val ender = Runnable {
        lingering = false
        endWhenDone()
    }

    private val ticker = object : Runnable {
        override fun run() {
            controller?.tick()
            if (controller != null) handler.postDelayed(this, TICK_MS)
        }
    }

    private val container get() = (application as StoerspielApp).container

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.inLanguage(base.chosenLanguage()))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> begin()
            ACTION_PAUSE -> controller?.pause()
            ACTION_RESUME -> controller?.resume()
            ACTION_SKIP -> controller?.skip()
            ACTION_RESTART -> {
                controller?.restartPhase()
                // Same phase, but the countdown of the notification starts again.
                repost()
            }
            ACTION_REFRESH -> repost()
            ACTION_STOP -> controller?.stop()
        }
        if (controller == null && !lingering && !writing) stopSelf()
        return START_NOT_STICKY
    }

    private fun begin() {
        // Every start of a foreground service has to be answered with startForeground.
        createChannel(this)
        startInForeground()
        val request = container.training.pending ?: return
        container.training.pending = null
        // One training at a time.
        if (controller != null) return
        // Not before the last one is saved or discarded (SPEC 6.7).
        if (container.sessions.result.value is PendingResult.Waiting) return
        // A new one right after the last: its sounds are not needed any more.
        handler.removeCallbacks(ender)
        lingering = false
        tones?.release()

        val engine = ToneEngine(getSystemService(AudioManager::class.java), request.options.alarmSounds)
        engine.prepare(request.options.sounds)
        tones = engine
        val training = TrainingController(
            request,
            clock = SystemClock::elapsedRealtime,
            play = { engine.play(it, request.options.sounds.of(it)) },
            awake = ::hold,
            publish = ::publish,
            save = container.sessions::save,
            finish = ::finish,
        )
        // Before it starts: a restored one can be at its end already, which removes it again.
        controller = training
        training.start()
        if (controller != null) handler.postDelayed(ticker, TICK_MS)
    }

    private fun startInForeground() {
        val notification = trainingNotification(this, container.training.running.value, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION, notification)
        }
    }

    private fun publish(training: RunningTraining) {
        container.training.running.value = training
        if (training.state.finished) {
            linger()
        } else if (shown != training.state.index to training.state.paused) {
            repost()
        }
    }

    /** Also after the permission for notifications was granted. */
    private fun repost() {
        val training = container.training.running.value ?: return
        if (training.state.finished) return
        shown = training.state.index to training.state.paused
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION, trainingNotification(this, training, System.currentTimeMillis()))
    }

    private fun hold(millis: Long?) {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        if (millis == null) return
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stoerspiel:training")
            .apply {
                setReferenceCounted(false)
                acquire(millis)
            }
    }

    /** The training is over. Its screen stays until the result is written; the form covers it before that. */
    private fun finish(result: History) {
        controller = null
        shown = null
        handler.removeCallbacks(ticker)
        // The device must not fall asleep while writing.
        hold(LAST_SOUND_MS)
        writing = true
        container.sessions.finish(result).invokeOnCompletion { handler.post(::written) }
    }

    /** Also if it could not be written. */
    private fun written() {
        if (destroyed) return
        writing = false
        // Unless the next training runs already.
        if (controller == null) container.training.running.value = null
        endWhenDone()
    }

    private fun endWhenDone() {
        if (controller == null && !lingering && !writing) end()
    }

    /**
     * The plan is done. The service stays in the foreground and awake until the last sound is over: Android 17 silences
     * what comes from the background.
     */
    private fun linger() {
        lingering = true
        handler.postDelayed(ender, LAST_SOUND_MS)
    }

    private fun end() {
        hold(null)
        // The last sound still plays.
        tones?.release()
        tones = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Also when the system ends the service; the saved state stays then. */
    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(ender)
        // Ended by the system: nothing runs any more, and the saved state offers to go on at the next start.
        if (controller != null || writing) container.training.running.value = null
        controller = null
        hold(null)
        tones?.release()
        tones = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "de.rholab.stoerspiel.START"
        const val ACTION_PAUSE = "de.rholab.stoerspiel.PAUSE"
        const val ACTION_RESUME = "de.rholab.stoerspiel.RESUME"
        const val ACTION_SKIP = "de.rholab.stoerspiel.SKIP"
        const val ACTION_RESTART = "de.rholab.stoerspiel.RESTART"
        const val ACTION_REFRESH = "de.rholab.stoerspiel.REFRESH"
        const val ACTION_STOP = "de.rholab.stoerspiel.STOP"

        fun send(context: Context, action: String) {
            val intent = Intent(context, TrainingService::class.java).setAction(action)
            if (action == ACTION_START) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
