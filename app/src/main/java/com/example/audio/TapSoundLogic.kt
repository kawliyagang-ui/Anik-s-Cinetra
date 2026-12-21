package com.example.audio

import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure tap-sound policy and gesture classification so tests run on the JVM without Android audio.
 */
object TapSoundPolicy {
    const val DEFAULT_ENABLED: Boolean = true
    const val MIN_INTERVAL_MS: Long = 45L
    const val DEFAULT_LONG_PRESS_TIMEOUT_MS: Long = 500L

    fun shouldPlay(
        isTapGesture: Boolean,
        enabled: Boolean,
        isRingerNormal: Boolean,
        elapsedSinceLastPlayMs: Long,
        minIntervalMs: Long = MIN_INTERVAL_MS,
    ): Boolean = isTapGesture && enabled && isRingerNormal && elapsedSinceLastPlayMs >= minIntervalMs
}

/**
 * Classifies a pointer gesture sequence into a single clean tap vs. scroll, drag, seek,
 * multi-touch pinch, or long-press.
 */
class TapGestureClassifier(
    private val touchSlopPx: Float,
    private val longPressTimeoutMs: Long = TapSoundPolicy.DEFAULT_LONG_PRESS_TIMEOUT_MS,
) {
    private var tracking = false
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var movedBeyondSlop = false
    private var multiTouch = false

    fun onDown(x: Float, y: Float, eventTimeMs: Long) {
        tracking = true
        downX = x
        downY = y
        downTimeMs = eventTimeMs
        movedBeyondSlop = false
        multiTouch = false
    }

    fun onPointerDown() {
        if (tracking) {
            multiTouch = true
        }
    }

    fun onMove(x: Float, y: Float) {
        if (!tracking || movedBeyondSlop) return
        val dist = hypot((x - downX).toDouble(), (y - downY).toDouble()).toFloat()
        if (dist > touchSlopPx) {
            movedBeyondSlop = true
        }
    }

    fun onCancel() {
        tracking = false
        movedBeyondSlop = false
        multiTouch = false
    }

    fun onUp(x: Float, y: Float, eventTimeMs: Long): Boolean {
        if (!tracking) return false
        onMove(x, y)
        val durationMs = (eventTimeMs - downTimeMs).coerceAtLeast(0L)
        val isCleanTap = !multiTouch && !movedBeyondSlop && durationMs < longPressTimeoutMs
        tracking = false
        movedBeyondSlop = false
        multiTouch = false
        return isCleanTap
    }
}

/**
 * Synthesizes an original, soft two-note chime WAV asset programmatically:
 * ~1320 Hz followed by ~1760 Hz starting ~70 ms later, short exponential decay, low volume.
 */
object TapChimeSynthesizer {
    const val SAMPLE_RATE_HZ: Int = 44_100
    const val FIRST_NOTE_HZ: Double = 1320.0
    const val SECOND_NOTE_HZ: Double = 1760.0
    const val SECOND_NOTE_DELAY_MS: Int = 70
    const val TOTAL_DURATION_MS: Int = 190
    const val MAX_AMPLITUDE: Double = 0.22

    fun generatePcmSamples(): ShortArray {
        val totalSamples = (SAMPLE_RATE_HZ * TOTAL_DURATION_MS) / 1000
        val secondStart = (SAMPLE_RATE_HZ * SECOND_NOTE_DELAY_MS) / 1000
        val firstLength = (SAMPLE_RATE_HZ * 95) / 1000
        val secondLength = totalSamples - secondStart
        val attackSamples = (SAMPLE_RATE_HZ * 3) / 1000

        val samples = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            var value = 0.0

            if (i < firstLength) {
                val t = i.toDouble() / SAMPLE_RATE_HZ
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val decay = exp(-t * 36.0)
                value += sin(2.0 * PI * FIRST_NOTE_HZ * t) * attack * decay * 0.85
            }

            if (i >= secondStart && i - secondStart < secondLength) {
                val j = i - secondStart
                val t = j.toDouble() / SAMPLE_RATE_HZ
                val attack = if (j < attackSamples) j.toDouble() / attackSamples else 1.0
                val decay = exp(-t * 30.0)
                value += sin(2.0 * PI * SECOND_NOTE_HZ * t) * attack * decay * 0.95
            }

            val clamped = (value * MAX_AMPLITUDE).coerceIn(-1.0, 1.0)
            samples[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }
        return samples
    }

    fun generateWavBytes(): ByteArray {
        val pcm = generatePcmSamples()
        val dataSize = pcm.size * 2
        val byteRate = SAMPLE_RATE_HZ * 2
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeAscii(text: String) {
            out.write(text.toByteArray(Charsets.US_ASCII))
        }

        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }

        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM chunk size
        writeShortLE(1) // PCM format
        writeShortLE(1) // Mono
        writeIntLE(SAMPLE_RATE_HZ)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeAscii("data")
        writeIntLE(dataSize)
        for (sample in pcm) {
            writeShortLE(sample.toInt())
        }
        return out.toByteArray()
    }
}
