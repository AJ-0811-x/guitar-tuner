package com.freetuner.guitar

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val SAMPLE_RATE = 44100
private const val WINDOW = 4096
private const val HOP = 2048
const val TONE_MS = 1500L

/** Listens to the microphone on its own thread and reports each pitch (null = nothing clear). Sound never leaves the phone. */
class Microphone(private val onPitch: (Double?) -> Unit) {
    @Volatile private var running = false
    private var worker: Thread? = null

    /** The caller must hold the RECORD_AUDIO permission. Returns false if the microphone cannot be opened. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val size = max(
            AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
            WINDOW * 4,
        )
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size,
            )
        } catch (e: IllegalArgumentException) {
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        try {
            record.startRecording()
        } catch (e: IllegalStateException) {
            record.release()
            return false
        }
        running = true
        worker = thread {
            val detector = PitchDetector(SAMPLE_RATE)
            val raw = ShortArray(HOP)
            val window = FloatArray(WINDOW)
            while (running) {
                val read = record.read(raw, 0, HOP)
                if (read <= 0) break
                window.copyInto(window, 0, read, WINDOW)
                for (i in 0 until read) window[WINDOW - read + i] = raw[i] / 32768f
                onPitch(detector.detect(window))
            }
            record.release()
        }
        return true
    }

    fun stop() {
        running = false
        worker?.join(500)
        worker = null
    }
}

/** Plays the note of a string. Upper harmonics are added because small phone speakers cannot play low notes. */
class Tone {
    private var track: AudioTrack? = null

    fun play(frequency: Double) {
        stop()
        val count = (SAMPLE_RATE * TONE_MS / 1000).toInt()
        val fade = SAMPLE_RATE / 20
        val samples = ShortArray(count) { i ->
            val t = 2 * PI * frequency * i / SAMPLE_RATE
            val level = min(1.0, min(i, count - i).toDouble() / fade)
            ((0.4 * sin(t) + 0.25 * sin(2 * t) + 0.15 * sin(3 * t)) * level * Short.MAX_VALUE).toInt().toShort()
        }
        val made = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(SAMPLE_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(count * 2)
                .build()
        } catch (e: UnsupportedOperationException) {
            return // the phone cannot open a speaker now: stay silent rather than crash
        }
        made.write(samples, 0, count)
        if (made.state == AudioTrack.STATE_INITIALIZED) {
            made.play()
            track = made
        } else {
            made.release()
        }
    }

    fun stop() {
        track?.release()
        track = null
    }
}
