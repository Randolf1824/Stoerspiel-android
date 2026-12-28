// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.audio

import de.rholab.stoerspiel.core.sequencer.TrainingEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

const val SAMPLE_RATE = 44_100

private const val LOW = 440
private const val HIGH = 880
private const val LOUDNESS = 0.9 * Short.MAX_VALUE
private const val ATTACK = SAMPLE_RATE * 4 / 1000
private const val RELEASE = SAMPLE_RATE * 12 / 1000

/** A note of [millis] followed by [silence], in hertz and milliseconds. */
private data class Note(val pitch: Int, val millis: Int, val silence: Int = 60)

/** The character of a sound (SPEC 6.5). All of them are computed, there are no audio files. */
enum class SoundStyle {
    /** A plain sine. */
    CLASSIC,

    /** Partials that do not fit each other, ringing out. */
    BELL,

    /** A short, dry knock like a wooden bar. */
    WOOD,

    /** High and trilling, like a referee. */
    WHISTLE,

    /** Many harmonics of two slightly different pitches. */
    HORN,
    ;

    /** The wave at [time] seconds of a note of [length] seconds, in any loudness. */
    internal fun wave(pitch: Int, time: Double, length: Double): Double {
        fun sine(frequency: Double) = sin(2 * PI * frequency * time)
        fun fade(after: Double) = exp(-time / after)
        return when (this) {
            CLASSIC -> sine(pitch.toDouble())
            BELL -> sine(pitch * 1.0) * fade(length * 0.6) +
                0.6 * sine(pitch * 2.0) * fade(length * 0.45) +
                0.45 * sine(pitch * 2.76) * fade(length * 0.3) +
                0.25 * sine(pitch * 5.4) * fade(length * 0.15)
            WOOD -> sine(pitch * 1.0) * fade(min(length * 0.5, 0.12)) +
                0.5 * sine(pitch * 3.93) * fade(0.03) +
                0.3 * sine(pitch * 9.2) * fade(0.008)
            WHISTLE -> {
                // The pea in the whistle: pitch and loudness waver quickly.
                val trill = sin(2 * PI * 34 * time)
                val phase = 2 * PI * pitch * 3 * time + 2.2 * sin(2 * PI * 34 * time)
                (sin(phase) + 0.15 * sin(2 * phase)) * (0.75 + 0.25 * trill)
            }
            HORN -> (1..6).sumOf { (sine(pitch * it.toDouble()) + sine(pitch * 1.012 * it)) / it }
        }
    }
}

/** The events of a training that are heard; the sequence of notes tells them apart. */
enum class Tone(val standard: SoundStyle, private vararg val notes: Note) {
    COUNTDOWN(SoundStyle.WOOD, Note(LOW, 180, 0)),
    START(SoundStyle.WHISTLE, Note(HIGH, 700, 0)),
    WARNING(SoundStyle.BELL, Note(660, 350, 0)),
    SWITCH(SoundStyle.HORN, Note(660, 200), Note(HIGH, 300, 0)),
    EXERCISE_END(SoundStyle.BELL, Note(HIGH, 200), Note(660, 200), Note(LOW, 500, 0)),
    PLAN_END(
        SoundStyle.BELL,
        Note(523, 180),
        Note(659, 180),
        Note(784, 180),
        Note(1047, 320),
        Note(784, 160),
        Note(1047, 700, 0),
    ),
    ;

    /** 16 bit mono at [SAMPLE_RATE]; every note fades in and out, so that nothing clicks. */
    fun samples(style: SoundStyle = standard): ShortArray {
        fun count(millis: Int) = SAMPLE_RATE * millis / 1000
        val result = ShortArray(notes.sumOf { count(it.millis) + count(it.silence) })
        var start = 0
        for (note in notes) {
            val length = count(note.millis)
            val wave = DoubleArray(length) { i ->
                val edge = min(1.0, min(i.toDouble() / ATTACK, (length - 1 - i).toDouble() / RELEASE))
                style.wave(note.pitch, i.toDouble() / SAMPLE_RATE, note.millis / 1000.0) * edge
            }
            // Every note as loud as the others.
            val scale = LOUDNESS / wave.maxOf { abs(it) }
            for (i in 0 until length) result[start + i] = (wave[i] * scale).toInt().toShort()
            start += length + count(note.silence)
        }
        return result
    }
}

/** The chosen sound of each event; without a choice the standard one. */
data class Sounds(private val chosen: Map<Tone, SoundStyle> = emptyMap()) {
    fun of(tone: Tone): SoundStyle = chosen[tone] ?: tone.standard

    fun with(tone: Tone, style: SoundStyle) =
        Sounds(if (style == tone.standard) chosen - tone else chosen + (tone to style))

    /** For the settings; see [decode]. */
    fun encode(): Set<String> = chosen.map { (tone, style) -> "${tone.name}=${style.name}" }.toSet()

    companion object {
        /** What is unknown is left out. */
        fun decode(entries: Set<String>): Sounds = entries.fold(Sounds()) { sounds, entry ->
            val tone = Tone.entries.firstOrNull { it.name == entry.substringBefore('=') }
            val style = SoundStyle.entries.firstOrNull { it.name == entry.substringAfter('=') }
            if (tone == null || style == null) sounds else sounds.with(tone, style)
        }
    }
}

fun TrainingEvent.tone(): Tone? = when (this) {
    TrainingEvent.PhaseStarted -> null
    TrainingEvent.CountdownBeep -> Tone.COUNTDOWN
    TrainingEvent.RunStarted -> Tone.START
    TrainingEvent.Warning -> Tone.WARNING
    TrainingEvent.PlayerSwitched -> Tone.SWITCH
    TrainingEvent.ExerciseEnded -> Tone.EXERCISE_END
    TrainingEvent.PlanFinished -> Tone.PLAN_END
}
