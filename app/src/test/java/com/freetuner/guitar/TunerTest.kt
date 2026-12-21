package com.freetuner.guitar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class TunerTest {
    private val detector = PitchDetector(SAMPLE_RATE)

    /** Like a plucked string: strong upper harmonics, slow fade, a little room noise. */
    private fun pluck(frequency: Double, noise: Double = 0.01): FloatArray {
        val random = Random(1)
        return FloatArray(4096) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val w = 2 * PI * frequency * t
            val tone = 0.3 * sin(w) + 0.35 * sin(2 * w + 1) + 0.15 * sin(3 * w + 2)
            (tone * exp(-2 * t) + noise * (random.nextDouble() * 2 - 1)).toFloat()
        }
    }

    @Test
    fun hearsEveryNoteACustomTuningCanUse() {
        for (note in ALL_NOTES) {
            for (offset in listOf(-30.0, 0.0, 30.0)) {
                val played = frequency(note) * Math.pow(2.0, offset / 1200)
                val heard = detector.detect(pluck(played))
                assertNotNull("$note $offset", heard)
                val error = cents(heard!!, played)
                assert(abs(error) < 4) { "$note $offset: heard $heard, $error cents out" }
            }
        }
    }

    @Test
    fun ignoresSilenceAndNoise() {
        assertNull(detector.detect(FloatArray(4096)))
        val random = Random(2)
        assertNull(detector.detect(FloatArray(4096) { random.nextFloat() - 0.5f }))
    }

    @Test
    fun frequenciesAreStandard() {
        assertEquals(440.0, frequency("A4"), 0.001)
        assertEquals(82.41, frequency("E2"), 0.01)
        assertEquals(329.63, frequency("E4"), 0.01)
    }

    @Test
    fun everyBuiltInTuningIsValidAndFindsItsStrings() {
        for (tuning in BUILT_IN) {
            assertEquals(tuning, Tuning.decode(tuning.encode()))
            // a string that is 40 cents out is still recognised as itself
            tuning.notes.forEach { note ->
                val string = tuning.closestString(frequency(note) * Math.pow(2.0, 40.0 / 1200))
                assertEquals("${tuning.name} $note", note, tuning.notes[string])
            }
        }
    }

    @Test
    fun warnsOnlyWhenAStringIsFarAboveStandard() {
        for (tuning in BUILT_IN.take(10)) assert(!mayBreakStrings(tuning.notes)) { tuning.name }
        assert(mayBreakStrings("E2 A2 D3 G3 B3 G4".split(" ")))
    }

    @Test
    fun brokenSavedTuningsAreDropped() {
        for (bad in listOf("", "name only", "x\tE2,A2", "x\tE2,A2,D3,G3,B3,H9", "\tE2,A2,D3,G3,B3,E4")) {
            assertNull(bad, Tuning.decode(bad))
        }
    }

    @Test
    fun movedTuningsLandOnTheRightNotes() {
        fun notes(name: String) = BUILT_IN.first { it.name == name }.notes.joinToString(" ")
        assertEquals("F2 A#2 D#3 G#3 C4 F4", notes("High F"))
        assertEquals("E3 A3 D4 G4 B4 E5", notes("Octave up"))
        assertEquals("C#2 F#2 B2 E3 G#3 C#4", notes("Low C#"))
        assertEquals("E1 A1 D2 G2 B2 E3", notes("Octave down"))
        assertEquals("B1 F#2 B2 E3 G#3 C#4", notes("Drop B"))
        assertEquals("D#1 A#1 D#2 G#2 C3 F3", notes("Drop D#"))
        assertEquals("C2 G2 C3 F3 A3 C4", notes("Double drop C"))
    }

    @Test
    fun everyBuiltInTuningIsUsable() {
        assertEquals(BUILT_IN.size, BUILT_IN.map { it.name }.toSet().size)
        for (tuning in BUILT_IN) {
            assertEquals(tuning.name, 6, tuning.notes.size)
            assertTrue(tuning.name, tuning.notes.all { it in ALL_NOTES })
            // thick to thin never goes down
            assertTrue(tuning.name, tuning.notes.map(::frequency).zipWithNext().all { (low, high) -> low <= high })
        }
    }
}
