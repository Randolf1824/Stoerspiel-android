// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.run

import android.media.AudioManager
import de.rholab.stoerspiel.core.audio.SoundStyle
import de.rholab.stoerspiel.core.audio.Tone

/** Plays one sound for the settings. The next one cuts off the last. */
class TonePreview(private val audio: AudioManager) {
    private var engine: ToneEngine? = null

    fun play(tone: Tone, style: SoundStyle, alarm: Boolean) {
        engine?.run {
            stop()
            release()
        }
        engine = ToneEngine(audio, alarm).also { it.play(tone, style) }
    }
}
