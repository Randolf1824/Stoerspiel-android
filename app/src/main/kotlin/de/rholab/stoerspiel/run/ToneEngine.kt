// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import de.rholab.stoerspiel.core.audio.SAMPLE_RATE
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Sounds
import de.rholab.stoerspiel.core.audio.Tone

private const val TAG = "Stoerspiel"

/**
 * Plays the sounds. A training computes all of its own at the start ([prepare]), so that they begin without delay in
 * the background. Each one takes the audio focus for a moment, so that music of other apps gets quieter and goes on (SPEC 6.5).
 */
class ToneEngine(private val audio: AudioManager, alarm: Boolean) {
    private val attributes = AudioAttributes.Builder()
        .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private val handler = Handler(Looper.getMainLooper())
    private val giveBack = Runnable { audio.abandonAudioFocusRequest(focus) }

    private val tracks = mutableMapOf<Pair<Tone, SoundStyle>, Pair<AudioTrack, Long>>()

    fun prepare(sounds: Sounds) = Tone.entries.forEach { track(it, sounds.of(it)) }

    private fun track(tone: Tone, style: SoundStyle) = tracks.getOrPut(tone to style) {
        val samples = tone.samples(style)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build()
        track.write(samples, 0, samples.size)
        track to samples.size * 1000L / SAMPLE_RATE
    }

    fun play(tone: Tone, style: SoundStyle) {
        val (track, millis) = track(tone, style)
        handler.removeCallbacks(giveBack)
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.w(TAG, "audio focus refused for $tone")
        }
        try {
            track.stop()
            track.reloadStaticData()
            track.play()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "cannot play $tone", e)
        }
        handler.postDelayed(giveBack, millis)
    }

    /** Cuts off what is playing. */
    fun stop() = tracks.values.forEach { (track, _) ->
        try {
            track.stop()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "cannot stop", e)
        }
    }

    /** Frees the tracks once the longest sound is over. */
    fun release() {
        handler.postDelayed(
            {
                tracks.values.forEach { it.first.release() }
                audio.abandonAudioFocusRequest(focus)
            },
            tracks.values.maxOfOrNull { it.second } ?: 0,
        )
    }
}
