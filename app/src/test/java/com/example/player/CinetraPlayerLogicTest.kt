package com.example.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CinetraPlayerLogicTest {

    // -------------------------------------------------------------------------
    // Controller state machine
    // -------------------------------------------------------------------------

    @Test
    fun `state machine transitions cleanly across prepare, load, buffer, play, pause, seek, end, error`() {
        var state = CinetraPlaybackState.IDLE
        state = CinetraPlayerStateMachine.onPrepareStarted()
        assertEquals(CinetraPlaybackState.LOADING, state)

        state = CinetraPlayerStateMachine.onFileLoaded(playWhenReady = true)
        assertEquals(CinetraPlaybackState.BUFFERING, state)

        state = CinetraPlayerStateMachine.onBufferingChanged(state, buffering = false, isPaused = false, isSeeking = false)
        assertEquals(CinetraPlaybackState.PLAYING, state)

        state = CinetraPlayerStateMachine.onSeekStarted(state)
        assertEquals(CinetraPlaybackState.SEEKING, state)

        // Buffering while seeking stays SEEKING
        state = CinetraPlayerStateMachine.onBufferingChanged(state, buffering = true, isPaused = false, isSeeking = true)
        assertEquals(CinetraPlaybackState.SEEKING, state)

        state = CinetraPlayerStateMachine.onSeekSettled(paused = false, buffering = false)
        assertEquals(CinetraPlaybackState.PLAYING, state)

        state = CinetraPlayerStateMachine.onPauseChanged(state, paused = true, buffering = false, isSeeking = false)
        assertEquals(CinetraPlaybackState.PAUSED, state)

        state = CinetraPlayerStateMachine.onPlaybackEnded()
        assertEquals(CinetraPlaybackState.ENDED, state)

        // Terminal ENDED / ERROR states must not flip back to PLAYING on stray buffering callbacks
        assertEquals(
            CinetraPlaybackState.ENDED,
            CinetraPlayerStateMachine.onBufferingChanged(CinetraPlaybackState.ENDED, buffering = false, isPaused = false, isSeeking = false),
        )
        assertEquals(
            CinetraPlaybackState.ERROR,
            CinetraPlayerStateMachine.onPauseChanged(CinetraPlaybackState.ERROR, paused = false, buffering = false, isSeeking = false),
        )

        assertEquals(CinetraPlaybackState.ERROR, CinetraPlayerStateMachine.onFatalError())
    }

    // -------------------------------------------------------------------------
    // Track selection
    // -------------------------------------------------------------------------

    @Test
    fun `track selector picks preferred audio language, external subtitle, and formats quality labels`() {
        val audioTracks = listOf(
            UnifiedTrackInfo(id = "audio:1", index = 1, label = "Japanese • 2ch • AAC", language = "jpn", isSelected = true),
            UnifiedTrackInfo(id = "audio:2", index = 2, label = "English • 6ch • AC3", language = "eng", isSelected = false),
            UnifiedTrackInfo(id = "audio:3", index = 3, label = "Bengali • 2ch • AAC", language = "ben", isSelected = false),
        )
        assertEquals(2, CinetraTrackSelector.choosePreferredAudioTrack(audioTracks, "eng")?.index)
        assertEquals(3, CinetraTrackSelector.choosePreferredAudioTrack(audioTracks, "bn")?.index)
        assertEquals(1, CinetraTrackSelector.choosePreferredAudioTrack(audioTracks, "spa")?.index)
        assertNull(CinetraTrackSelector.choosePreferredAudioTrack(emptyList(), "eng"))

        val subTracks = listOf(
            UnifiedTrackInfo(id = "sub:1", index = 1, label = "English • SRT", language = "eng", isSelected = false, isExternal = false),
            UnifiedTrackInfo(id = "sub:2", index = 2, label = "Bangla.srt", language = "ben", isSelected = false, isExternal = true),
        )
        assertEquals(2, CinetraTrackSelector.chooseInitialSubtitleTrack(subTracks, autoDetectSubtitles = true)?.index)
        assertNull(CinetraTrackSelector.chooseInitialSubtitleTrack(subTracks, autoDetectSubtitles = false))

        val vTrack = UnifiedTrackInfo(id = "video:1", index = 1, label = "1080p", codec = "hevc", height = 1080)
        assertEquals("1080p • HEVC", CinetraTrackSelector.formatVideoQualityLabel(vTrack))
    }

    // -------------------------------------------------------------------------
    // Error mapping & path privacy
    // -------------------------------------------------------------------------

    @Test
    fun `error mapper strips local paths and maps corrupt, permission, network, and decoder errors`() {
        val mkvInspection = MediaFormatInspection(
            uriString = "file:///storage/emulated/0/Download/secret_movie.mkv",
            containerLabel = "MKV",
            capabilitySummary = "MKV • HEVC (Main10 10-bit) • 1920x1080",
            hasHdrMetadata = true,
        )

        val missing = CinetraErrorMapper.map(
            errorCode = -1,
            rawMessage = "Could not open /storage/emulated/0/Download/secret_movie.mkv",
            inspection = mkvInspection,
            isLocalOffline = true,
        )
        assertEquals("File unavailable", missing.title)
        assertFalse(missing.detail.contains("/storage/"))
        assertFalse(missing.detail.contains("secret_movie"))
        assertTrue(missing.detail.contains("MKV"))
        assertTrue(missing.detail.contains("HDR"))

        val corrupt = CinetraErrorMapper.map(
            errorCode = -1094995529,
            rawMessage = "Invalid data found when processing input",
            inspection = mkvInspection,
        )
        assertEquals("Corrupt or unsupported file", corrupt.title)

        val net = CinetraErrorMapper.map(
            errorCode = -5,
            rawMessage = "HTTP error 403 for https://example.com/private?token=abc",
            isLocalOffline = false,
        )
        assertEquals("Unable to stream media", net.title)
        assertFalse(net.detail.contains("token=abc"))

        val decoder = CinetraErrorMapper.map(
            errorCode = -1,
            rawMessage = "Decoder initialization failed",
            decoderFallbackAttempted = true,
        )
        assertEquals("Decoder error", decoder.title)
        assertTrue(decoder.isRetryableDecoderError)
        assertTrue(decoder.detail.contains("software decoding", ignoreCase = true))
    }

    // -------------------------------------------------------------------------
    // Progress, resume & completion
    // -------------------------------------------------------------------------

    @Test
    fun `progress resume and completion rules preserve exact episode progress and reset on completion`() {
        val dur = 3_600_000L // 1 hour
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(savedPositionMs = 4_000L, durationMs = dur, resumeEnabled = true))
        assertEquals(598_000L, PlaybackProgressPolicy.resolveResumePosition(savedPositionMs = 600_000L, durationMs = dur, resumeEnabled = true))
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(savedPositionMs = 600_000L, durationMs = dur, resumeEnabled = false))
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(savedPositionMs = 3_580_000L, durationMs = dur, resumeEnabled = true))

        assertTrue(PlaybackProgressPolicy.isCompleted(positionMs = 3_420_000L, durationMs = dur)) // 95%
        assertTrue(PlaybackProgressPolicy.isCompleted(positionMs = 3_575_000L, durationMs = dur)) // <= 30s left
        assertFalse(PlaybackProgressPolicy.isCompleted(positionMs = 1_800_000L, durationMs = dur))

        val guardZero = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 600_000L,
            existingDurationMs = dur,
            newPositionMs = 0L,
            newDurationMs = dur,
            explicitSeekToStart = false,
        )
        assertFalse(guardZero.shouldWrite)
        assertEquals(600_000L, guardZero.positionToSaveMs)

        val explicitStart = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 600_000L,
            existingDurationMs = dur,
            newPositionMs = 0L,
            newDurationMs = dur,
            explicitSeekToStart = true,
        )
        assertTrue(explicitStart.shouldWrite)
        assertEquals(0L, explicitStart.positionToSaveMs)

        val completed = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 600_000L,
            existingDurationMs = dur,
            newPositionMs = dur,
            newDurationMs = dur,
            completedEvent = true,
        )
        assertTrue(completed.markedCompleted)
        assertEquals(0L, completed.positionToSaveMs)
    }

    // -------------------------------------------------------------------------
    // Subtitle customization, sanitization, delay bounds, mpv mapping & ASS/PGS
    // -------------------------------------------------------------------------

    @Test
    fun `subtitle style sanitization clamps out-of-range values and delay bounds clamp at 15s`() {
        val messy = SubtitleStyleSettings(
            fontSizeSp = 99f,
            textOpacity = -1f,
            backgroundOpacity = 5f,
            outlineThickness = 20f,
            shadowStrength = -4f,
            bottomOffsetFraction = 0.99f,
        ).sanitized()
        assertEquals(SubtitleStyleSettings.MAX_FONT_SIZE_SP, messy.fontSizeSp, 0.001f)
        assertEquals(0.25f, messy.textOpacity, 0.001f)
        assertEquals(1.0f, messy.backgroundOpacity, 0.001f)
        assertEquals(SubtitleStyleSettings.MAX_OUTLINE_THICKNESS, messy.outlineThickness, 0.001f)
        assertEquals(0f, messy.shadowStrength, 0.001f)
        assertEquals(SubtitleStyleSettings.MAX_BOTTOM_OFFSET, messy.bottomOffsetFraction, 0.001f)

        assertEquals(SubtitleStyleSettings.MIN_DELAY_MS, CinetraSubtitleMapper.clampDelayMs(-99_000L))
        assertEquals(SubtitleStyleSettings.MAX_DELAY_MS, CinetraSubtitleMapper.clampDelayMs(99_000L))
        assertEquals(SubtitleStyleSettings.MAX_DELAY_MS, CinetraSubtitleMapper.adjustDelayMs(14_800L, 500L))
        assertEquals("0 ms", CinetraSubtitleMapper.formatDelayDisplay(0L))
        assertEquals("+1.0 s", CinetraSubtitleMapper.formatDelayDisplay(1_000L))
        assertEquals("-250 ms", CinetraSubtitleMapper.formatDelayDisplay(-250L))
        assertEquals("-1.250", CinetraSubtitleMapper.formatDelaySeconds(-1_250L))
    }

    @Test
    fun `subtitle mapper emits exact libmpv sub properties for SRT, respects ASS, overrides ASS, and limits PGS`() {
        val custom = SubtitleStyleSettings(
            fontSizeSp = 24f,
            bold = true,
            fontFamily = SubtitleFontFamily.BENGALI,
            textColorArgb = 0xFFFFD54FL,
            textOpacity = 0.90f,
            backgroundEnabled = true,
            backgroundColorArgb = 0xFF000000L,
            backgroundOpacity = 0.60f,
            outlineThickness = 3.0f,
            shadowEnabled = true,
            shadowStrength = 2.0f,
            verticalPlacement = SubtitleVerticalPlacement.BOTTOM,
            bottomOffsetFraction = 0.10f,
            horizontalAlignment = SubtitleHorizontalAlign.LEFT,
            assRespectOriginalStyle = true,
        )

        // Plain SRT: full custom text style properties emitted
        val srtProps = CinetraSubtitleMapper.buildMpvProperties(
            settings = custom,
            controlsInsetActive = true,
            subtitleDelayMs = 500L,
            activeTrackCodec = "subrip",
        )
        assertEquals("0.500", srtProps["sub-delay"])
        assertEquals("Noto Sans Bengali", srtProps["sub-font"])
        assertEquals("yes", srtProps["sub-bold"])
        assertEquals("left", srtProps["sub-align-x"])
        assertEquals("bottom", srtProps["sub-align-y"])
        assertEquals("opaque-box", srtProps["sub-border-style"])
        assertTrue(srtProps["sub-color"]?.endsWith("FFD54F") == true)
        assertEquals("no", srtProps["sub-ass-override"])
        val marginWithHud = srtProps["sub-margin-y"]!!.toInt()
        val marginWithoutHud = CinetraSubtitleMapper.buildMpvProperties(
            settings = custom,
            controlsInsetActive = false,
            subtitleDelayMs = 500L,
            activeTrackCodec = "subrip",
        )["sub-margin-y"]!!.toInt()
        assertTrue(marginWithHud > marginWithoutHud)

        // ASS with respectOriginalStyle = true -> keeps original ASS styling, omits overrides
        val assRespect = CinetraSubtitleMapper.buildMpvProperties(
            settings = custom.copy(assRespectOriginalStyle = true),
            controlsInsetActive = false,
            subtitleDelayMs = 0L,
            activeTrackCodec = "ass",
        )
        assertEquals("no", assRespect["sub-ass-override"])
        assertEquals("no", assRespect["sub-ass-force-margins"])
        assertNull(assRespect["sub-font"])
        assertNull(assRespect["sub-color"])

        // ASS with respectOriginalStyle = false -> forces user custom style
        val assOverride = CinetraSubtitleMapper.buildMpvProperties(
            settings = custom.copy(assRespectOriginalStyle = false),
            controlsInsetActive = false,
            subtitleDelayMs = 0L,
            activeTrackCodec = "ass",
        )
        assertEquals("force", assOverride["sub-ass-override"])
        assertEquals("yes", assOverride["sub-ass-force-margins"])
        assertEquals("Noto Sans Bengali", assOverride["sub-font"])
        assertNotNull(assOverride["sub-color"])

        // Bitmap subtitle (PGS / VobSub) -> delay and vertical pos kept, text styling skipped
        val pgsProps = CinetraSubtitleMapper.buildMpvProperties(
            settings = custom,
            controlsInsetActive = true,
            subtitleDelayMs = -750L,
            activeTrackCodec = "hdmv_pgs_subtitle",
        )
        assertEquals("-0.750", pgsProps["sub-delay"])
        assertNotNull(pgsProps["sub-pos"])
        assertNotNull(pgsProps["sub-margin-y"])
        assertNull(pgsProps["sub-font"])
        assertNull(pgsProps["sub-color"])
        assertNull(pgsProps["sub-back-color"])
        assertTrue(CinetraSubtitleMapper.isImageSubtitleCodec("hdmv_pgs_subtitle"))
        assertTrue(CinetraSubtitleMapper.isImageSubtitleCodec("dvd_subtitle"))
    }
}
