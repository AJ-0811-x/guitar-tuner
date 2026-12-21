package com.freetuner.guitar

import kotlin.math.sqrt

/** Finds the pitch of one plucked string with the YIN method. Returns null for silence or noise. */
class PitchDetector(private val sampleRate: Int) {
    private val minLag = sampleRate / 1000 // 1000 Hz
    private val maxLag = sampleRate / 35 // 35 Hz, just under the lowest tuning note (D1)
    private val diff = DoubleArray(maxLag + 1)

    fun detect(samples: FloatArray): Double? {
        val window = samples.size - maxLag
        var energy = 0.0
        for (s in samples) energy += s * s
        if (sqrt(energy / samples.size) < SILENCE) return null

        var sum = 0.0
        diff[0] = 1.0
        for (lag in 1..maxLag) {
            var d = 0.0
            for (i in 0 until window) {
                val delta = samples[i] - samples[i + lag]
                d += delta * delta
            }
            sum += d
            diff[lag] = if (sum > 0) d * lag / sum else 1.0
        }

        var lag = minLag
        while (lag < maxLag && diff[lag] >= THRESHOLD) lag++
        if (lag >= maxLag) return null
        while (lag + 1 < maxLag && diff[lag + 1] < diff[lag]) lag++

        val a = diff[lag - 1]
        val b = diff[lag]
        val c = diff[lag + 1]
        val bend = a - 2 * b + c
        val shift = if (bend != 0.0) 0.5 * (a - c) / bend else 0.0
        return sampleRate / (lag + shift)
    }

    private companion object {
        // shortcut: fixed limits tuned on synthetic tones; adjust after tests with real guitars and phones
        const val SILENCE = 0.005
        const val THRESHOLD = 0.15
    }
}
