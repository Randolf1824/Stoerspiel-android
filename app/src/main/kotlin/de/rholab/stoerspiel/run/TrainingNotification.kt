// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import de.rholab.stoerspiel.MainActivity
import de.rholab.stoerspiel.R
import de.rholab.stoerspiel.core.library.clockTime
import de.rholab.stoerspiel.core.model.Duration
import de.rholab.stoerspiel.core.sequencer.Phase
import de.rholab.stoerspiel.core.sequencer.Player

internal const val CHANNEL = "training"

internal fun createChannel(context: Context) {
    // No sound and no vibration of its own: the sounds come from the training.
    val channel = NotificationChannel(
        CHANNEL,
        context.getString(R.string.notification_channel),
        NotificationManager.IMPORTANCE_LOW,
    )
    channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

/** SPEC 6.5: exercise, player, progress, the remaining time as chronometer of the system, and three actions. */
internal fun trainingNotification(context: Context, training: RunningTraining?, wallClock: Long): Notification {
    val builder = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.notification_accent))
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setCategory(Notification.CATEGORY_PROGRESS)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    }
    val phase = training?.phases?.getOrNull(training.state.index)
    if (training == null || phase == null) return builder.setContentTitle(context.getString(R.string.app_name)).build()

    val entries = training.bundle.plan.entries
    val exercise = training.bundle.exercises.first { it.id == entries[phase.entry].exercise }.name
    val title = when (phase) {
        is Phase.Run -> context.getString(
            if (phase.player == Player.A) R.string.notification_player_a else R.string.notification_player_b,
            exercise,
        )
        is Phase.Countdown -> context.getString(R.string.notification_countdown, exercise)
        is Phase.Pause -> context.getString(R.string.notification_pause)
    }
    val progress = context.getString(R.string.notification_progress, phase.entry + 1, entries.size)
    builder.setContentTitle(title)
    if (training.state.paused) {
        val left = clockTime(Duration(((training.state.remainingMs + 999) / 1000).toInt()))
        builder.setContentText(context.getString(R.string.notification_paused, progress, left))
            .setShowWhen(false)
    } else {
        builder.setContentText(progress)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(wallClock + training.state.remainingMs)
    }

    fun action(action: String, label: Int, icon: Int) = Notification.Action.Builder(
        Icon.createWithResource(context, icon),
        context.getString(label),
        PendingIntent.getService(
            context,
            0,
            Intent(context, TrainingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE,
        ),
    ).build()

    val toggle = if (training.state.paused) {
        action(TrainingService.ACTION_RESUME, R.string.notification_resume, R.drawable.ic_notification)
    } else {
        action(TrainingService.ACTION_PAUSE, R.string.notification_pause, R.drawable.ic_notification)
    }
    return builder
        .addAction(toggle)
        .addAction(action(TrainingService.ACTION_SKIP, R.string.notification_skip, R.drawable.ic_notification))
        .addAction(action(TrainingService.ACTION_STOP, R.string.notification_stop, R.drawable.ic_notification))
        .build()
}
