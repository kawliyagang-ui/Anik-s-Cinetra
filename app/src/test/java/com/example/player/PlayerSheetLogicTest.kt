package com.example.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSheetLogicTest {

    // -------------------------------------------------------------------------
    // MKV attachment / cover-art / image track filtering
    // -------------------------------------------------------------------------

    @Test
    fun `excludes MKV logo attachment, album art, image codecs, and font attachments`() {
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = "png",
                title = "Logo-Attachment.png",
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = null,
                title = "Logo-Attachment.png",
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = "mjpeg",
                title = "Cover Art",
                albumArt = true,
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = "hevc",
                title = "Poster",
                image = true,
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = "webp",
                title = "thumbnail",
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = "ttf",
                title = "NotoSans.ttf",
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = null,
                title = "logo-attachment",
            ),
        )
        assertTrue(
            CinetraTrackSelector.isAttachmentOrImageVideoTrack(
                codec = null,
                external = true,
                externalFileName = "cover.jpg",
            ),
        )
    }

    @Test
    fun `keeps real video tracks and filters only attachment tracks from list`() {
        val tracks = listOf(
            UnifiedTrackInfo(id = "video:1", index = 1, label = "1080p • HEVC", codec = "hevc", width = 1920, height = 1080, bitrateBps = 4_200_000L, isSelected = true),
            UnifiedTrackInfo(id = "video:2", index = 2, label = "720p • H264", codec = "h264", width = 1280, height = 720, bitrateBps = 850_000L),
            UnifiedTrackInfo(id = "video:3", index = 3, label = "Logo-Attachment.png", codec = "png", rawTitle = "Logo-Attachment.png"),
            UnifiedTrackInfo(id = "video:4", index = 4, label = "Cover", codec = "mjpeg", isAlbumArt = true),
            UnifiedTrackInfo(id = "video:5", index = 5, label = "480p • AV1", codec = "av1", width = 854, height = 480),
            UnifiedTrackInfo(id = "video:6", index = 6, label = "1440p • VP9", codec = "vp9", width = 2560, height = 1440),
        )

        val filtered = CinetraTrackSelector.filterSelectableVideoTracks(tracks)
        assertEquals(listOf(1, 2, 5, 6), filtered.map { it.index })
        assertEquals("1080p • HEVC • 4.2 Mbps", CinetraTrackSelector.formatVideoQualityLabel(filtered[0]))
        assertEquals("720p • H264 • 850 kbps", CinetraTrackSelector.formatVideoQualityLabel(filtered[1]))
        assertEquals("480p • AV1", CinetraTrackSelector.formatVideoQualityLabel(filtered[2]))
    }

    // -------------------------------------------------------------------------
    // Audio track language-first label formatting
    // -------------------------------------------------------------------------

    @Test
    fun `formats audio tracks language-first with raw release title as secondary`() {
        val hindiTrack = UnifiedTrackInfo(
            id = "audio:1",
            index = 1,
            label = "HDHub4u.Hindi.AAC.2.0",
            rawTitle = "HDHub4u.Hindi.AAC.2.0",
            language = "hin",
            codec = "aac",
            channelCount = 2,
        )
        val (primary, secondary) = CinetraTrackSelector.formatAudioTrackDisplay(hindiTrack)
        assertEquals("Hindi • AAC 2ch", primary)
        assertEquals("HDHub4u.Hindi.AAC.2.0", secondary)

        val bengaliTrack = UnifiedTrackInfo(
            id = "audio:2",
            index = 2,
            label = "Bengali • 6ch • EAC3",
            language = "bn",
            codec = "eac3",
            channelCount = 6,
        )
        val (bnPrimary, bnSecondary) = CinetraTrackSelector.formatAudioTrackDisplay(bengaliTrack)
        assertEquals("Bengali • EAC3 6ch", bnPrimary)
        assertEquals("", bnSecondary)
    }

    @Test
    fun `handles missing audio language, codec, or channels gracefully without blank rows`() {
        val noLangWithTitle = UnifiedTrackInfo(
            id = "audio:1",
            index = 1,
            label = "Director Commentary",
            rawTitle = "Director Commentary",
            language = null,
            codec = "opus",
            channelCount = 2,
        )
        val (p1, s1) = CinetraTrackSelector.formatAudioTrackDisplay(noLangWithTitle)
        assertEquals("Director Commentary • Opus 2ch", p1)
        assertEquals("", s1)

        val undOnlyCodec = UnifiedTrackInfo(
            id = "audio:2",
            index = 2,
            label = "",
            language = "und",
            codec = "ac3",
            channelCount = 0,
        )
        val (p2, _) = CinetraTrackSelector.formatAudioTrackDisplay(undOnlyCodec)
        assertEquals("Track 2 • AC3", p2)

        val completelyBlank = UnifiedTrackInfo(
            id = "audio:3",
            index = 3,
            label = "",
            language = null,
            codec = null,
            channelCount = 0,
        )
        val (p3, s3) = CinetraTrackSelector.formatAudioTrackDisplay(completelyBlank)
        assertEquals("Track 3", p3)
        assertEquals("", s3)
        assertFalse(p3.isBlank())

        val langOnly = UnifiedTrackInfo(
            id = "audio:4",
            index = 4,
            label = "English",
            rawTitle = "English",
            language = "eng",
            codec = null,
            channelCount = 0,
        )
        val (p4, s4) = CinetraTrackSelector.formatAudioTrackDisplay(langOnly)
        assertEquals("English", p4)
        assertEquals("", s4)
    }

    // -------------------------------------------------------------------------
    // Playback speed chip ordering
    // -------------------------------------------------------------------------

    @Test
    fun `playback speed chip order matches exact required sequence`() {
        val expected = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        assertEquals(expected, CinetraTrackSelector.ORDERED_PLAYBACK_SPEEDS)
        assertEquals(expected, PlayerSettingsState.ALLOWED_SPEEDS)
    }

    // -------------------------------------------------------------------------
    // Audio lip-sync delay stepper / clamp / reset
    // -------------------------------------------------------------------------

    @Test
    fun `audio delay policy steps, clamps to plus or minus 10s, resets to 0, and formats ms`() {
        assertEquals(250L, AudioDelayPolicy.step(0L, AudioDelayPolicy.STEP_MS))
        assertEquals(-250L, AudioDelayPolicy.step(0L, -AudioDelayPolicy.STEP_MS))
        assertEquals(AudioDelayPolicy.MAX_MS, AudioDelayPolicy.step(9_900L, AudioDelayPolicy.STEP_MS))
        assertEquals(AudioDelayPolicy.MIN_MS, AudioDelayPolicy.step(-9_900L, -AudioDelayPolicy.STEP_MS))
        assertEquals(0L, AudioDelayPolicy.reset())
        assertEquals("0 ms", AudioDelayPolicy.formatMs(0L))
        assertEquals("+250 ms", AudioDelayPolicy.formatMs(250L))
        assertEquals("-500 ms", AudioDelayPolicy.formatMs(-500L))
    }
}
