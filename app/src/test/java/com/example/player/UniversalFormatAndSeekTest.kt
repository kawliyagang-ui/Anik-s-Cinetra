package com.example.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalFormatAndSeekTest {

    // -------------------------------------------------------------------------
    // Container magic-byte / MIME / extension identification
    // -------------------------------------------------------------------------

    private fun ftypBytes(brand: String): ByteArray {
        val b = ByteArray(16)
        b[3] = 0x18
        "ftyp".toByteArray().copyInto(b, 4)
        brand.padEnd(4, ' ').take(4).toByteArray().copyInto(b, 8)
        return b
    }

    private fun ebmlBytes(docType: String): ByteArray {
        val out = ByteArray(64)
        out[0] = 0x1A.toByte()
        out[1] = 0x45.toByte()
        out[2] = 0xDF.toByte()
        out[3] = 0xA3.toByte()
        out[4] = 0x42.toByte()
        out[5] = 0x82.toByte()
        docType.toByteArray(Charsets.US_ASCII).copyInto(out, 8)
        return out
    }

    private fun tsPackets(count: Int): ByteArray {
        val out = ByteArray(count * 188 + 4)
        for (i in 0 until count) out[i * 188] = 0x47.toByte()
        return out
    }

    private fun m2tsPackets(count: Int): ByteArray {
        val out = ByteArray(count * 192 + 8)
        for (i in 0 until count) out[i * 192 + 4] = 0x47.toByte()
        return out
    }

    @Test
    fun `sniffContainer identifies all supported container families by magic bytes`() {
        // ISO BMFF family
        assertEquals("MP4", MediaFormatCatalog.sniffContainer(ftypBytes("isom"))?.label)
        assertEquals("MOV", MediaFormatCatalog.sniffContainer(ftypBytes("qt  "))?.label)
        assertEquals("M4V", MediaFormatCatalog.sniffContainer(ftypBytes("M4V "))?.label)
        assertEquals("F4V", MediaFormatCatalog.sniffContainer(ftypBytes("f4v "))?.label)
        assertEquals("3GP", MediaFormatCatalog.sniffContainer(ftypBytes("3gp4"))?.label)

        // EBML: MKV vs WebM DocType
        assertEquals("MKV", MediaFormatCatalog.sniffContainer(ebmlBytes("matroska"))?.label)
        assertEquals("WebM", MediaFormatCatalog.sniffContainer(ebmlBytes("webm"))?.label)

        // AVI
        val avi = "RIFF\u0000\u0000\u0000\u0000AVI ".toByteArray(Charsets.ISO_8859_1)
        assertEquals("AVI", MediaFormatCatalog.sniffContainer(avi)?.label)

        // FLV
        val flv = byteArrayOf('F'.code.toByte(), 'L'.code.toByte(), 'V'.code.toByte(), 0x01, 0x05, 0x00, 0x00, 0x00, 0x09)
        assertEquals("FLV", MediaFormatCatalog.sniffContainer(flv)?.label)

        // ASF / WMV
        val asf = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75, 0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
            0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(), 0x00, 0x62, 0xCE.toByte(), 0x6C,
        )
        assertEquals("WMV", MediaFormatCatalog.sniffContainer(asf)?.label)
        assertEquals("ASF", MediaFormatCatalog.sniffContainer(asf, hintExtension = "asf")?.label)

        // RealMedia RM / RMVB
        val rm = ".RMF\u0000\u0000\u0000\u0012".toByteArray(Charsets.ISO_8859_1)
        assertEquals("RMVB", MediaFormatCatalog.sniffContainer(rm)?.label)
        assertEquals("RM", MediaFormatCatalog.sniffContainer(rm, hintExtension = "rm")?.label)

        // Ogg / OGV
        val ogg = "OggS\u0000\u0002\u0000\u0000\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals("OGV", MediaFormatCatalog.sniffContainer(ogg)?.label)
        assertEquals("OGG", MediaFormatCatalog.sniffContainer(ogg, hintExtension = "ogg")?.label)

        // MPEG-PS / VOB
        val mpegPs = byteArrayOf(0x00, 0x00, 0x01, 0xBA.toByte(), 0x44, 0x00, 0x04, 0x00)
        assertEquals("MPG", MediaFormatCatalog.sniffContainer(mpegPs)?.label)
        assertEquals("VOB", MediaFormatCatalog.sniffContainer(mpegPs, hintExtension = "vob")?.label)

        // MXF with run-in padding bytes
        val mxf = ByteArray(48)
        byteArrayOf(
            0x06, 0x0E, 0x2B, 0x34, 0x02, 0x05, 0x01, 0x01,
            0x0D, 0x01, 0x02, 0x01, 0x01, 0x02, 0x04, 0x00,
        ).copyInto(mxf, 16)
        assertEquals("MXF", MediaFormatCatalog.sniffContainer(mxf)?.label)

        // TS (188-byte) & M2TS/MTS (192-byte)
        assertEquals("TS", MediaFormatCatalog.sniffContainer(tsPackets(3))?.label)
        assertEquals("M2TS", MediaFormatCatalog.sniffContainer(m2tsPackets(3))?.label)
        assertEquals("MTS", MediaFormatCatalog.sniffContainer(m2tsPackets(3), hintExtension = "mts")?.label)

        // Raw DV
        val dv = byteArrayOf(0x1F, 0x07, 0x00, 0x00, 0x78, 0x78, 0x78, 0x78)
        assertEquals("DV", MediaFormatCatalog.sniffContainer(dv)?.label)

        // HTML / XML must be rejected as video signatures
        assertNull(MediaFormatCatalog.sniffContainer("<!DOCTYPE html><html><body>no</body></html>".toByteArray()))
        assertFalse(MediaFormatCatalog.isPlayableVideoSignature("<?xml version=\"1.0\"?><error/>".toByteArray()))
    }

    @Test
    fun `identifyContainer catches misnamed and extensionless files and flags unknown`() {
        // MKV file falsely named .mp4
        val misnamedMkv = MediaFormatCatalog.identifyContainer(
            headBytes = ebmlBytes("matroska"),
            mimeType = "video/mp4",
            fileNameOrUrl = "file:///downloads/movie.mp4",
        )
        assertEquals("MKV", misnamedMkv.label)
        assertEquals("mkv", misnamedMkv.extension)
        assertTrue(misnamedMkv.detectedByMagicBytes)
        assertTrue(misnamedMkv.isMisnamed)

        // Extensionless WebM file
        val extensionlessWebm = MediaFormatCatalog.identifyContainer(
            headBytes = ebmlBytes("webm"),
            mimeType = "application/octet-stream",
            fileNameOrUrl = "file:///downloads/clip_no_ext",
        )
        assertEquals("WebM", extensionlessWebm.label)
        assertEquals("webm", extensionlessWebm.extension)
        assertFalse(extensionlessWebm.isUnknown)
        assertFalse(extensionlessWebm.isMisnamed)

        // AVI disguised as .mp4
        val avi = "RIFF\u0000\u0000\u0000\u0000AVI ".toByteArray(Charsets.ISO_8859_1)
        val misnamedAvi = MediaFormatCatalog.identifyContainer(
            headBytes = avi,
            mimeType = "video/mp4",
            fileNameOrUrl = "movie.mp4",
        )
        assertEquals("AVI", misnamedAvi.label)
        assertTrue(misnamedAvi.isMisnamed)

        // Completely unrecognized binary without extension/MIME
        val unknown = MediaFormatCatalog.identifyContainer(
            headBytes = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(), 0x01, 0x02, 0x03, 0x04),
            mimeType = "application/octet-stream",
            fileNameOrUrl = "mystery",
        )
        assertEquals("Unknown", unknown.label)
        assertTrue(unknown.isUnknown)
    }

    // -------------------------------------------------------------------------
    // Engine-selection matrix
    // -------------------------------------------------------------------------

    @Test
    fun `auto engine matrix routes Media3-friendly vs LibVLC-first formats accurately`() {
        val media3First = listOf("MP4", "M4V", "MOV", "WebM", "3GP")
        for (container in media3First) {
            val insp = MediaFormatInspection(
                uriString = "file:///v.$container",
                containerLabel = container,
                primaryVideoMime = if (container == "WebM") "video/x-vnd.on2.vp9" else "video/avc",
                audioTracks = listOf(TrackCodecInfo(mimeType = if (container == "WebM") "audio/opus" else "audio/mp4a-latm")),
                exoMediaCodecSupported = true,
                exoHardwareSupported = true,
            )
            assertEquals(
                "Expected Media3 first for $container",
                PlaybackEngineType.MEDIA3_EXOPLAYER,
                CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, insp),
            )
        }

        val libVlcFirst = listOf("MKV", "AVI", "WMV", "ASF", "FLV", "TS", "M2TS", "RM", "RMVB", "VOB", "MXF", "OGV", "DV", "Unknown")
        for (container in libVlcFirst) {
            val insp = MediaFormatInspection(
                uriString = "file:///v.$container",
                containerLabel = container,
                primaryVideoMime = "video/avc",
                exoMediaCodecSupported = true,
                exoHardwareSupported = true,
            )
            assertEquals(
                "Expected LibVLC first for $container",
                PlaybackEngineType.LIBVLC,
                CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, insp),
            )
        }

        // MP4 with special audio codecs (AC-3 / E-AC-3 / DTS / TrueHD / WMA / AMR) -> LibVLC first
        val specialAudio = listOf("audio/ac3", "audio/eac3", "audio/vnd.dts", "audio/true-hd", "audio/x-ms-wma", "audio/3gpp-amr")
        for (audioMime in specialAudio) {
            val insp = MediaFormatInspection(
                uriString = "file:///v.mp4",
                containerLabel = "MP4",
                primaryVideoMime = "video/avc",
                audioTracks = listOf(TrackCodecInfo(mimeType = audioMime)),
                exoMediaCodecSupported = true,
            )
            assertEquals(
                "Expected LibVLC first for audio $audioMime",
                PlaybackEngineType.LIBVLC,
                CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, insp),
            )
        }

        // MP4 with ASS/PGS/VobSub embedded or external subtitles -> LibVLC first
        val assEmbedded = MediaFormatInspection(
            uriString = "file:///v.mp4",
            containerLabel = "MP4",
            primaryVideoMime = "video/avc",
            embeddedSubtitleMimes = listOf("text/x-ssa"),
            exoMediaCodecSupported = true,
        )
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, assEmbedded),
        )
        val pgsEmbedded = assEmbedded.copy(embeddedSubtitleMimes = listOf("application/pgs"))
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, pgsEmbedded),
        )
        val vobSubExternal = MediaFormatInspection(
            uriString = "file:///v.mp4",
            containerLabel = "MP4",
            primaryVideoMime = "video/avc",
            exoMediaCodecSupported = true,
        )
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(
                PlaybackEnginePreference.AUTO,
                DecoderPreference.AUTOMATIC,
                vobSubExternal,
                externalSubtitleNames = listOf("movie.sub"),
            ),
        )

        // Legacy/unusual video codec inside MP4 -> LibVLC first
        val divxMp4 = vobSubExternal.copy(primaryVideoMime = "video/x-xvid")
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, divxMp4),
        )

        // Misnamed file -> LibVLC first
        val misnamedMp4 = vobSubExternal.copy(isUnknownOrMisnamed = true)
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.AUTOMATIC, misnamedMp4),
        )

        // Software preference without Exo SW decoder -> LibVLC first
        val noExoSw = vobSubExternal.copy(exoSoftwareSupported = false)
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(PlaybackEnginePreference.AUTO, DecoderPreference.SOFTWARE, noExoSw),
        )
    }

    @Test
    fun `remembered per-file engine wins in Auto mode but manual pins always override`() {
        val mp4Insp = MediaFormatInspection(
            uriString = "file:///movie.mp4",
            containerLabel = "MP4",
            primaryVideoMime = "video/avc",
            exoMediaCodecSupported = true,
        )
        // Auto mode honors remembered LibVLC for this file even though MP4 defaults to Media3
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(
                enginePreference = PlaybackEnginePreference.AUTO,
                decoderPreference = DecoderPreference.AUTOMATIC,
                inspection = mp4Insp,
                rememberedEngineForFile = PlaybackEngineType.LIBVLC,
            ),
        )
        // Manual Media3 pin overrides remembered LibVLC
        assertEquals(
            PlaybackEngineType.MEDIA3_EXOPLAYER,
            CodecFallbackPolicy.chooseInitialEngine(
                enginePreference = PlaybackEnginePreference.MEDIA3_EXOPLAYER,
                decoderPreference = DecoderPreference.AUTOMATIC,
                inspection = mp4Insp,
                rememberedEngineForFile = PlaybackEngineType.LIBVLC,
            ),
        )
        // Manual LibVLC pin overrides MP4 default
        assertEquals(
            PlaybackEngineType.LIBVLC,
            CodecFallbackPolicy.chooseInitialEngine(
                enginePreference = PlaybackEnginePreference.LIBVLC,
                decoderPreference = DecoderPreference.AUTOMATIC,
                inspection = mp4Insp,
            ),
        )
    }

    // -------------------------------------------------------------------------
    // Bidirectional fallback decisions & formatted errors
    // -------------------------------------------------------------------------

    @Test
    fun `resolveFallbackEngine handles all fallback triggers bidirectionally without loops`() {
        val triggers = listOf(
            FallbackReason.DECODER_INIT_ERROR,
            FallbackReason.UNSUPPORTED_FORMAT,
            FallbackReason.AUDIO_ONLY_WITH_VIDEO,
            FallbackReason.NO_FIRST_FRAME_TIMEOUT,
            FallbackReason.FATAL_BUFFERING,
        )
        for (reason in triggers) {
            // Media3 -> LibVLC
            assertEquals(
                PlaybackEngineType.LIBVLC,
                CodecFallbackPolicy.resolveFallbackEngine(
                    enginePreference = PlaybackEnginePreference.AUTO,
                    currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
                    attemptedEngines = setOf(PlaybackEngineType.MEDIA3_EXOPLAYER),
                    reason = reason,
                ),
            )
            // LibVLC -> Media3 (bidirectional!)
            assertEquals(
                PlaybackEngineType.MEDIA3_EXOPLAYER,
                CodecFallbackPolicy.resolveFallbackEngine(
                    enginePreference = PlaybackEnginePreference.AUTO,
                    currentEngine = PlaybackEngineType.LIBVLC,
                    attemptedEngines = setOf(PlaybackEngineType.LIBVLC),
                    reason = reason,
                ),
            )
            // Both attempted -> null (no loop)
            assertNull(
                CodecFallbackPolicy.resolveFallbackEngine(
                    enginePreference = PlaybackEnginePreference.AUTO,
                    currentEngine = PlaybackEngineType.LIBVLC,
                    attemptedEngines = setOf(PlaybackEngineType.MEDIA3_EXOPLAYER, PlaybackEngineType.LIBVLC),
                    reason = reason,
                ),
            )
        }

        // Pure I/O errors must not trigger engine switch loop
        assertNull(
            CodecFallbackPolicy.resolveFallbackEngine(
                enginePreference = PlaybackEnginePreference.AUTO,
                currentEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
                attemptedEngines = setOf(PlaybackEngineType.MEDIA3_EXOPLAYER),
                reason = FallbackReason.ENGINE_ERROR,
                errorCode = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                errorMessage = "File not found",
            ),
        )

        // Manual pins never auto-fallback
        assertNull(
            CodecFallbackPolicy.resolveFallbackEngine(
                enginePreference = PlaybackEnginePreference.LIBVLC,
                currentEngine = PlaybackEngineType.LIBVLC,
                attemptedEngines = setOf(PlaybackEngineType.LIBVLC),
                reason = FallbackReason.AUDIO_ONLY_WITH_VIDEO,
            ),
        )
    }

    @Test
    fun `both engines failed detail includes container, video codec, and both error reasons`() {
        val insp = MediaFormatInspection(
            uriString = "file:///sample.rmvb",
            containerLabel = "RMVB",
            primaryVideoMime = "video/realvideo",
            videoProfileLabel = "RV40",
            exoMediaCodecSupported = false,
        )
        val detail = CodecFallbackPolicy.buildBothEnginesFailedDetail(
            inspection = insp,
            media3Error = "UnrecognizedInputFormatException",
            libVlcError = "Unsupported RV40 stream",
        )
        assertTrue(detail.contains("RMVB"))
        assertTrue(detail.contains("video/realvideo") || detail.contains("RV40"))
        assertTrue(detail.contains("Media3"))
        assertTrue(detail.contains("LibVLC"))
    }

    // -------------------------------------------------------------------------
    // State preservation across fallback / manual engine switch
    // -------------------------------------------------------------------------

    @Test
    fun `engine switch snapshot preserves pending seek, pause, mute, speed, aspect ratio, and tracks`() {
        val uiState = UnifiedPlayerUiState(
            activeEngine = PlaybackEngineType.MEDIA3_EXOPLAYER,
            currentPositionMs = 120_000L, // stale pre-seek pos
            durationMs = 3_600_000L,
            normalSpeed = 1.5f,
            isMuted = true,
            scaleMode = VideoScaleMode.ZOOM,
            audioBoostPercent = 25,
            audioDelayMs = 250L,
            subtitleDelayMs = -500L,
            audioTracks = listOf(
                UnifiedTrackInfo(id = "a1", index = 0, label = "Japanese 5.1", language = "jpn", isSelected = false),
                UnifiedTrackInfo(id = "a2", index = 1, label = "English AC-3", language = "eng", isSelected = true),
            ),
            subtitleTracks = listOf(
                UnifiedTrackInfo(id = "s1", index = 0, label = "English.srt", language = "eng", isSelected = true, isExternal = true),
            ),
        )
        val seekState = SeekCoordinatorState(pendingTargetMs = 600_000L, requestedAtMs = 1_000L)

        val snap = EngineSwitchPolicy.capture(
            uiState = uiState,
            seekState = seekState,
            playWhenReady = false,
        )
        assertEquals(600_000L, snap.positionMs)
        assertFalse(snap.playWhenReady)
        assertEquals(1.5f, snap.speed, 0.001f)
        assertTrue(snap.isMuted)
        assertEquals(VideoScaleMode.ZOOM, snap.scaleMode)
        assertEquals(25, snap.audioBoostPercent)
        assertEquals(250L, snap.audioDelayMs)
        assertEquals(-500L, snap.subtitleDelayMs)
        assertEquals("English AC-3", snap.audioTrackLabel)
        assertEquals("eng", snap.audioTrackLanguage)
        assertEquals("English.srt", snap.subtitleTrackLabel)
        assertTrue(snap.subtitleTrackIsExternal)
        assertFalse(snap.subtitleDisabled)
        assertTrue(EngineSwitchPolicy.positionWithinTolerance(600_000L, 601_500L))
        assertFalse(EngineSwitchPolicy.positionWithinTolerance(600_000L, 605_000L))

        // Disabled subtitles explicitly captured when tracks exist but none selected
        val subOffSnap = EngineSwitchPolicy.capture(
            uiState = uiState.copy(
                subtitleTracks = listOf(UnifiedTrackInfo(id = "s1", index = 0, label = "English", isSelected = false)),
            ),
            seekState = SeekCoordinatorState(),
            playWhenReady = true,
        )
        assertTrue(subOffSnap.subtitleDisabled)
        assertNull(subOffSnap.subtitleTrackLabel)
    }

    // -------------------------------------------------------------------------
    // Pending-seek settling edge cases
    // -------------------------------------------------------------------------

    @Test
    fun `pending seek ignores stale zero and pre-seek callbacks until near target`() {
        val target = 600_000L // 10:00
        val seekStart = PlaybackProgressPolicy.startSeek(targetMs = target, durationMs = 3_600_000L, nowMs = 10_000L)

        // Engine briefly reports 0 during rebuffer/fallback
        val afterZero = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 0L,
            isPreparing = false,
            seekState = seekStart,
            nowMs = 10_400L,
        )
        assertEquals(target, afterZero.effectivePositionMs)
        assertFalse(afterZero.acceptedEnginePosition)
        assertTrue(afterZero.nextSeekState.isSettling)

        // Engine reports stale pre-seek position 15s
        val afterStale = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 15_000L,
            isPreparing = false,
            seekState = afterZero.nextSeekState,
            nowMs = 10_900L,
        )
        assertEquals(target, afterStale.effectivePositionMs)
        assertFalse(afterStale.acceptedEnginePosition)

        // Engine finally settles near target (10:01)
        val afterSettled = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 601_000L,
            isPreparing = false,
            seekState = afterStale.nextSeekState,
            nowMs = 11_300L,
        )
        assertEquals(601_000L, afterSettled.effectivePositionMs)
        assertTrue(afterSettled.acceptedEnginePosition)
        assertFalse(afterSettled.nextSeekState.isSettling)
    }

    // -------------------------------------------------------------------------
    // Per-file successful-engine memory policy
    // -------------------------------------------------------------------------

    @Test
    fun `file engine memory records, updates, evicts oldest at max, and round-trips JSON`() {
        var map = emptyMap<String, PlaybackEngineType>()
        map = FileEngineMemoryPolicy.record(map, "movie:1", PlaybackEngineType.MEDIA3_EXOPLAYER, maxEntries = 3)
        map = FileEngineMemoryPolicy.record(map, "movie:2", PlaybackEngineType.LIBVLC, maxEntries = 3)
        map = FileEngineMemoryPolicy.record(map, "movie:3", PlaybackEngineType.MEDIA3_EXOPLAYER, maxEntries = 3)
        // Re-record movie:1 -> becomes most recent
        map = FileEngineMemoryPolicy.record(map, "movie:1", PlaybackEngineType.LIBVLC, maxEntries = 3)
        // Adding movie:4 evicts movie:2 (eldest)
        map = FileEngineMemoryPolicy.record(map, "movie:4", PlaybackEngineType.MEDIA3_EXOPLAYER, maxEntries = 3)

        assertEquals(3, map.size)
        assertNull(FileEngineMemoryPolicy.lookup(map, "movie:2"))
        assertEquals(PlaybackEngineType.LIBVLC, FileEngineMemoryPolicy.lookup(map, "movie:1"))
        assertEquals(PlaybackEngineType.MEDIA3_EXOPLAYER, FileEngineMemoryPolicy.lookup(map, "movie:4"))

        val encoded = FileEngineMemoryPolicy.encode(map)
        val decoded = FileEngineMemoryPolicy.decode(encoded)
        assertEquals(map, decoded)

        // Corrupt JSON gracefully returns empty map
        assertNotNull(FileEngineMemoryPolicy.decode("{broken json"))
        assertTrue(FileEngineMemoryPolicy.decode("{broken json").isEmpty())
    }
}
