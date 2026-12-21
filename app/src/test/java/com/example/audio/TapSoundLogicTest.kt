package com.example.audio

import com.example.data.AppUiPreferencesState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TapSoundLogicTest {

    @Test
    fun `tap sound defaults ON and suppresses when disabled, silent, or debounced`() {
        assertTrue(TapSoundPolicy.DEFAULT_ENABLED)
        assertTrue(AppUiPreferencesState().tapSoundEnabled)

        assertTrue(
            TapSoundPolicy.shouldPlay(
                isTapGesture = true,
                enabled = true,
                isRingerNormal = true,
                elapsedSinceLastPlayMs = 100L,
            )
        )
        assertFalse(
            TapSoundPolicy.shouldPlay(
                isTapGesture = true,
                enabled = false,
                isRingerNormal = true,
                elapsedSinceLastPlayMs = 100L,
            )
        )
        assertFalse(
            TapSoundPolicy.shouldPlay(
                isTapGesture = true,
                enabled = true,
                isRingerNormal = false,
                elapsedSinceLastPlayMs = 100L,
            )
        )
        assertFalse(
            TapSoundPolicy.shouldPlay(
                isTapGesture = true,
                enabled = true,
                isRingerNormal = true,
                elapsedSinceLastPlayMs = 10L,
            )
        )
        assertFalse(
            TapSoundPolicy.shouldPlay(
                isTapGesture = false,
                enabled = true,
                isRingerNormal = true,
                elapsedSinceLastPlayMs = 100L,
            )
        )
    }

    @Test
    fun `gesture classifier distinguishes clean tap from scroll, long-press, cancel, and multi-touch`() {
        val classifier = TapGestureClassifier(touchSlopPx = 20f, longPressTimeoutMs = 500L)

        // Clean tap
        classifier.onDown(100f, 100f, 1_000L)
        classifier.onMove(108f, 106f) // distance 10 < 20
        assertTrue(classifier.onUp(108f, 106f, 1_120L))

        // Scroll / drag / seek
        classifier.onDown(100f, 100f, 2_000L)
        classifier.onMove(100f, 145f) // distance 45 > 20
        assertFalse(classifier.onUp(100f, 145f, 2_180L))

        // Long-press
        classifier.onDown(100f, 100f, 3_000L)
        assertFalse(classifier.onUp(101f, 101f, 3_650L))

        // Multi-touch pinch
        classifier.onDown(100f, 100f, 4_000L)
        classifier.onPointerDown()
        assertFalse(classifier.onUp(102f, 102f, 4_120L))

        // Cancelled gesture
        classifier.onDown(100f, 100f, 5_000L)
        classifier.onCancel()
        assertFalse(classifier.onUp(100f, 100f, 5_080L))
    }

    @Test
    fun `chime synthesizer generates valid low-volume two-note WAV asset`() {
        val wav = TapChimeSynthesizer.generateWavBytes()
        val pcm = TapChimeSynthesizer.generatePcmSamples()

        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals(44 + pcm.size * 2, wav.size)

        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected audible chime peak", peak > 500)
        assertTrue("Expected low soft volume", peak <= (Short.MAX_VALUE * 0.45).toInt())

        val secondStart = (TapChimeSynthesizer.SAMPLE_RATE_HZ * TapChimeSynthesizer.SECOND_NOTE_DELAY_MS) / 1000
        val secondNoteWindowPeak = pcm.slice(secondStart until (secondStart + 1000)).maxOf { abs(it.toInt()) }
        assertTrue("Expected second 1760Hz note energy after 70ms", secondNoteWindowPeak > 400)
    }
}
