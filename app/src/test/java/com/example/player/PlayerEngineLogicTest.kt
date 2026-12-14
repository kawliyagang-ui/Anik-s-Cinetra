package com.example.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineLogicTest {

    @Test
    fun `subtitle extension mapping covers SRT ASS SSA VTT and bitmap formats`() {
        assertEquals("application/x-subrip", MediaFormatCatalog.mimeTypeForSubtitleName("movie.en.srt"))
        assertEquals("text/x-ssa", MediaFormatCatalog.mimeTypeForSubtitleName("anime.ass"))
        assertEquals("text/x-ssa", MediaFormatCatalog.mimeTypeForSubtitleName("show.ssa"))
        assertEquals("text/vtt", MediaFormatCatalog.mimeTypeForSubtitleName("captions.vtt"))
        assertTrue(MediaFormatCatalog.isBitmapSubtitleMime("application/pgs"))
        assertTrue(MediaFormatCatalog.isBitmapSubtitleMime("application/vobsub"))
        assertTrue(MediaFormatCatalog.isStyledAssSubtitleMime("text/x-ssa"))
        assertTrue(MediaFormatCatalog.isStyledOrBitmapSubtitleExtension("movie.sup"))
        assertTrue(MediaFormatCatalog.isStyledOrBitmapSubtitleExtension("anime.ass"))
    }

    @Test
    fun `default player settings have 2x long press speed, resume on, and allowed speed bounds`() {
        val defaults = PlayerSettingsState()
        assertEquals(DecoderPreference.AUTOMATIC, defaults.decoderPreference)
        assertEquals(1.0f, defaults.defaultPlaybackSpeed, 0.001f)
        assertEquals(2.0f, defaults.longPressSpeed, 0.001f)
        assertTrue(defaults.resumePlayback)
        assertTrue(0.25f in PlayerSettingsState.ALLOWED_SPEEDS)
        assertTrue(2.0f in PlayerSettingsState.ALLOWED_SPEEDS)
        assertEquals(listOf(1.5f, 2.0f, 2.5f, 3.0f), PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS)
    }

    @Test
    fun `same-core HW to SW fallback triggers once on MediaCodec decode errors only`() {
        assertTrue(
            CinetraErrorMapper.shouldRetryInSoftwareDecode(
                logPrefix = "vd",
                logText = "Failed to initialize decoder mediacodec for hevc",
                currentDecoderPreference = DecoderPreference.AUTOMATIC,
                alreadyRetriedInSoftware = false,
            ),
        )
        assertTrue(
            CinetraErrorMapper.shouldRetryInSoftwareDecode(
                logPrefix = "ffmpeg/video",
                logText = "MediaCodec error decoding frame",
                currentDecoderPreference = DecoderPreference.HARDWARE,
                alreadyRetriedInSoftware = false,
            ),
        )
        // Must NOT retry a second time
        assertFalse(
            CinetraErrorMapper.shouldRetryInSoftwareDecode(
                logPrefix = "vd",
                logText = "Failed to initialize decoder mediacodec for hevc",
                currentDecoderPreference = DecoderPreference.AUTOMATIC,
                alreadyRetriedInSoftware = true,
            ),
        )
        // Must NOT trigger when already in software mode
        assertFalse(
            CinetraErrorMapper.shouldRetryInSoftwareDecode(
                logPrefix = "vd",
                logText = "Failed to initialize decoder",
                currentDecoderPreference = DecoderPreference.SOFTWARE,
                alreadyRetriedInSoftware = false,
            ),
        )
        // Unrelated audio/network log lines must NOT trigger decoder fallback
        assertFalse(
            CinetraErrorMapper.shouldRetryInSoftwareDecode(
                logPrefix = "stream",
                logText = "network connection reset",
                currentDecoderPreference = DecoderPreference.AUTOMATIC,
                alreadyRetriedInSoftware = false,
            ),
        )
    }
}
