// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.core.audio

import de.rholab.stoerspiel.core.sequencer.TrainingEvent
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TonesTest {
    private val all = Tone.entries.flatMap { tone -> SoundStyle.entries.map { tone to it } }

    private fun millis(samples: ShortArray) = samples.size * 1000 / SAMPLE_RATE

    /** Stretches of sound, told apart by 30 ms of silence. */
    private fun beeps(samples: ShortArray): Int {
        val gap = SAMPLE_RATE * 30 / 1000
        var quiet = gap
        var count = 0
        for (sample in samples) {
            if (abs(sample.toInt()) < 200) quiet++ else {
                if (quiet >= gap) count++
                quiet = 0
            }
        }
        return count
    }

    /** SPEC 6.5: whatever the sound, the events stay apart by their sequence. */
    @Test
    fun theNumberOfNotesOfEachEventInEverySound() = all.forEach { (tone, style) ->
        val expected = when (tone) {
            Tone.COUNTDOWN, Tone.START, Tone.WARNING -> 1
            Tone.SWITCH -> 2
            Tone.EXERCISE_END -> 3
            Tone.PLAN_END -> 6
        }
        assertEquals(expected, beeps(tone.samples(style)), "$tone $style")
    }

    /** The service stays 3 s for the last one. */
    @Test
    fun noneIsLongerThanTwoAndAHalfSeconds() = all.forEach { (tone, style) ->
        assertTrue(millis(tone.samples(style)) <= 2500, "$tone $style")
    }

    @Test
    fun loudWithoutClippingAndSilentAtTheEndsSoThatNothingClicks() = all.forEach { (tone, style) ->
        val samples = tone.samples(style)
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue(peak in (Short.MAX_VALUE * 8 / 10)..(Short.MAX_VALUE * 95 / 100), "$tone $style $peak")
        assertTrue(abs(samples.first().toInt()) < 100 && abs(samples.last().toInt()) < 100, "$tone $style")
    }

    @Test
    fun theSoundsSoundDifferent() = Tone.entries.forEach { tone ->
        SoundStyle.entries.forEach { one ->
            SoundStyle.entries.filter { it != one }.forEach { other ->
                assertFalse(tone.samples(one).contentEquals(tone.samples(other)), "$tone $one $other")
            }
        }
    }

    @Test
    fun withoutAChoiceEveryEventHasItsStandard() {
        assertEquals(
            listOf("WOOD", "WHISTLE", "BELL", "HORN", "BELL", "BELL"),
            Tone.entries.map { Sounds().of(it).name },
        )
        assertContentEquals(Tone.START.samples(SoundStyle.WHISTLE), Tone.START.samples())
    }

    @Test
    fun aChoiceCanBeKeptAndReadBack() {
        val sounds = Sounds().with(Tone.START, SoundStyle.HORN).with(Tone.PLAN_END, SoundStyle.WOOD)

        assertEquals(SoundStyle.HORN, sounds.of(Tone.START))
        assertEquals(sounds, Sounds.decode(sounds.encode()))
        assertEquals(Sounds(), sounds.with(Tone.START, SoundStyle.WHISTLE).with(Tone.PLAN_END, SoundStyle.BELL))
        assertEquals(Sounds(), Sounds.decode(setOf("START=NOPE", "NOPE=BELL", "junk")))
    }

    @Test
    fun eachEventHasItsSound() {
        assertEquals(
            listOf(null, Tone.COUNTDOWN, Tone.START, Tone.WARNING, Tone.SWITCH, Tone.EXERCISE_END, Tone.PLAN_END),
            TrainingEvent.entries.map { it.tone() },
        )
        assertNull(TrainingEvent.PhaseStarted.tone())
    }
}
