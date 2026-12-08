package com.example.player

import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineLogicTest {

    @Test
    fun `auto engine chooses Media3 ExoPlayer when format is MediaCodec supported`() {
        val inspection = MediaFormatInspection(
            uriString = "file:///downloads/movie.mp4",
            containerLabel = "MP4",
            primaryVideoMime = "video/avc",
            videoProfileLabel = "High",
            width = 1920,
            height = 1080,
            exoMediaCodecSupported = true,
            exoHardwareSupported = true,
            exoSoftwareSupported = true,
        )

        val engine = CodecFallbackPolicy.chooseInitialEngine(
            enginePreference = PlaybackEnginePreference.AUTO,
            decoderPreference = DecoderPreference.AUTOMATIC,
            inspection = inspection,
        )
        assertEquals(PlaybackEngineType.MEDIA3_EXOPLAYER, engine)
    }

    @Test
    fun `auto engine selects LibVLC directly when MediaCodec lacks HEVC Main10 or container support`() {
        val inspection = MediaFormatInspection(
            uriString = "file:///downloads/sample_hevc_1280x674.mkv",
            containerLabel = "MKV",
            primaryVideoMime = "video/hevc",
            videoProfileLabel = "Main10 10-bit",
            width = 1280,
            height = 674,
            exoMediaCodecSupported = false,
            exoHardwareSupported = false,
            exoSoftwareSupported = false,
            fallbackAdvisoryReason = "No MediaCodec decoder found for HEVC (H.265) (Main10 10-bit)",
        )

        val engine = CodecFallbackPolicy.chooseInitialEngine(
            enginePreference = PlaybackEnginePreference.AUTO,
            decoderPreference = DecoderPreference.AUTOMATIC,
            inspection = inspection,
        )
        assertEquals(PlaybackEngineType.LIBVLC, engine)
    }

    @Test
    fun `fallback switches Media3 to LibVLC once on decoder error and blocks endless loops`() {
        val shouldSwitch = CodecFallbackPolicy.shouldFallbackToLibVlc(
            enginePreference = PlaybackEnginePreference.AUTO,
            currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
            hasAttemptedAutoFallback = false,
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            errorMessage = "MediaCodecVideoRenderer error for hvc1.2.4 1280x674",
        )
        assertTrue(shouldSwitch)

        // After LibVLC attempt fails too, must NOT loop back
        val shouldLoop = CodecFallbackPolicy.shouldFallbackToLibVlc(
            enginePreference = PlaybackEnginePreference.AUTO,
            currentEngine = PlaybackEngineType.LIBVLC,
            hasAttemptedAutoFallback = true,
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            errorMessage = "Decoder failure",
        )
        assertFalse(shouldLoop)

        val shouldSwitchSecondAttempt = CodecFallbackPolicy.shouldFallbackToLibVlc(
            enginePreference = PlaybackEnginePreference.AUTO,
            currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
            hasAttemptedAutoFallback = true,
            errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            errorMessage = "Unsupported profile",
        )
        assertFalse(shouldSwitchSecondAttempt)
    }

    @Test
    fun `manual Media3 pin does not auto switch to LibVLC`() {
        val shouldSwitch = CodecFallbackPolicy.shouldFallbackToLibVlc(
            enginePreference = PlaybackEnginePreference.MEDIA3_EXOPLAYER,
            currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
            hasAttemptedAutoFallback = false,
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            errorMessage = "Decoder failed",
        )
        assertFalse(shouldSwitch)
    }

    @Test
    fun `subtitle extension mapping covers SRT ASS SSA and VTT`() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, ExoPlayerEngineAdapter.mimeTypeForSubtitleName("movie.en.srt"))
        assertEquals(MimeTypes.TEXT_SSA, ExoPlayerEngineAdapter.mimeTypeForSubtitleName("anime.ass"))
        assertEquals(MimeTypes.TEXT_SSA, ExoPlayerEngineAdapter.mimeTypeForSubtitleName("show.ssa"))
        assertEquals(MimeTypes.TEXT_VTT, ExoPlayerEngineAdapter.mimeTypeForSubtitleName("captions.vtt"))
    }

    @Test
    fun `default player settings have 2x long press speed and allowed speed bounds`() {
        val defaults = PlayerSettingsState()
        assertEquals(1.0f, defaults.defaultPlaybackSpeed, 0.001f)
        assertEquals(2.0f, defaults.longPressSpeed, 0.001f)
        assertTrue(0.25f in PlayerSettingsState.ALLOWED_SPEEDS)
        assertTrue(2.0f in PlayerSettingsState.ALLOWED_SPEEDS)
        assertEquals(listOf(1.5f, 2.0f, 2.5f, 3.0f), PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS)
    }

    @Test
    fun `fallback triggers on Media3 frame processing, container, and audio track error ranges`() {
        assertTrue(
            CodecFallbackPolicy.shouldFallbackToLibVlc(
                enginePreference = PlaybackEnginePreference.AUTO,
                currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
                hasAttemptedAutoFallback = false,
                errorCode = PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
                errorMessage = "Frame processor failed",
            )
        )
        assertTrue(
            CodecFallbackPolicy.shouldFallbackToLibVlc(
                enginePreference = PlaybackEnginePreference.AUTO,
                currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
                hasAttemptedAutoFallback = false,
                errorCode = PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
                errorMessage = "Audio offload failed",
            )
        )
        assertFalse(
            CodecFallbackPolicy.shouldFallbackToLibVlc(
                enginePreference = PlaybackEnginePreference.AUTO,
                currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
                hasAttemptedAutoFallback = false,
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                errorMessage = "Network unreachable",
            )
        )
    }
}
