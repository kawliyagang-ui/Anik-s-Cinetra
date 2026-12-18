package com.example.player

import com.example.data.ConnectionsPerFileOption
import com.example.data.DownloadLocationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerAndDownloadsPolicyTest {

    @Test
    fun `PlayerSettingsState defaults keep subtitles off and all 6 gestures enabled`() {
        val defaults = PlayerSettingsState()
        assertFalse("Subtitles must default to OFF", defaults.subtitlesDefaultEnabled)
        assertTrue(defaults.autoDetectSubtitles)
        assertTrue(defaults.autoplayNext)
        assertTrue(defaults.autoplayOnOpen)
        assertTrue(defaults.pipEnabled)
        assertFalse(defaults.backgroundPlayEnabled)
        assertFalse(defaults.miniPlayerEnabled)
        assertEquals(DefaultQualityOption.AUTO, defaults.defaultQuality)
        assertEquals(10, defaults.skipStepSeconds)
        assertEquals(0L, defaults.defaultAudioSyncMs)
        assertFalse(defaults.showTimeLeft)
        assertFalse(defaults.rotationLockEnabled)
        assertEquals(VideoScaleMode.FIT, defaults.defaultScaleMode)
        assertTrue(defaults.dataSaverEnabled)

        // All 6 gestures default ON
        assertTrue(defaults.gestureBrightnessEnabled)
        assertTrue(defaults.gestureVolumeEnabled)
        assertTrue(defaults.gestureSwipeSeekEnabled)
        assertTrue(defaults.gestureDoubleTapSkipEnabled)
        assertTrue(defaults.gestureHoldSpeedEnabled)
        assertTrue(defaults.gesturePinchZoomEnabled)
    }

    @Test
    fun `PlayerSettingsState allowed skip steps and speed lists match UI controls`() {
        assertEquals(listOf(5, 10, 15, 30), PlayerSettingsState.ALLOWED_SKIP_STEPS)
        assertTrue(PlayerSettingsState.ALLOWED_SPEEDS.containsAll(listOf(0.5f, 1.0f, 1.5f, 2.0f)))
        assertTrue(PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.containsAll(listOf(1.5f, 2.0f, 3.0f)))
    }

    @Test
    fun `DefaultQualityOption parses keys and falls back to AUTO`() {
        assertEquals(DefaultQualityOption.AUTO, DefaultQualityOption.fromKey("auto"))
        assertEquals(DefaultQualityOption.P1080, DefaultQualityOption.fromKey("1080p"))
        assertEquals(DefaultQualityOption.P720, DefaultQualityOption.fromKey("P720"))
        assertEquals(DefaultQualityOption.P480, DefaultQualityOption.fromKey("480p"))
        assertEquals(DefaultQualityOption.AUTO, DefaultQualityOption.fromKey("invalid"))
        assertEquals(DefaultQualityOption.AUTO, DefaultQualityOption.fromKey(null))
    }

    @Test
    fun `ConnectionsPerFileOption maps Auto 8 12 16 and host connection caps`() {
        assertEquals(ConnectionsPerFileOption.AUTO, ConnectionsPerFileOption.fromKey("auto"))
        assertEquals(12, ConnectionsPerFileOption.AUTO.maxPerHost)
        assertEquals(ConnectionsPerFileOption.EIGHT, ConnectionsPerFileOption.fromKey("8"))
        assertEquals(8, ConnectionsPerFileOption.EIGHT.maxPerHost)
        assertEquals(ConnectionsPerFileOption.TWELVE, ConnectionsPerFileOption.fromKey("12"))
        assertEquals(12, ConnectionsPerFileOption.TWELVE.maxPerHost)
        assertEquals(ConnectionsPerFileOption.SIXTEEN, ConnectionsPerFileOption.fromKey("16"))
        assertEquals(16, ConnectionsPerFileOption.SIXTEEN.maxPerHost)
        assertEquals(ConnectionsPerFileOption.AUTO, ConnectionsPerFileOption.fromKey(null))
    }

    @Test
    fun `DownloadLocationMode resolves both modes cleanly`() {
        assertEquals(
            DownloadLocationMode.APP_EXTERNAL_DOWNLOADS,
            DownloadLocationMode.fromKey("external_downloads"),
        )
        assertEquals(
            DownloadLocationMode.APP_INTERNAL_PRIVATE,
            DownloadLocationMode.fromKey("internal_private"),
        )
        assertEquals(
            DownloadLocationMode.APP_EXTERNAL_DOWNLOADS,
            DownloadLocationMode.fromKey("other"),
        )
    }
}
