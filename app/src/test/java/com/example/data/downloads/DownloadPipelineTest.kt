package com.example.data.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPipelineTest {

    @Test
    fun `html payloads are strictly rejected and never treated as video`() {
        val htmlDoc = "<!DOCTYPE html><html><head><title>StreamRip</title></head></html>".toByteArray()
        assertTrue(DownloadValidator.isHtmlOrTextPayload("text/html; charset=utf-8", htmlDoc))
        assertTrue(DownloadValidator.isHtmlOrTextPayload("application/octet-stream", htmlDoc))
        assertFalse(DownloadValidator.isPlayableVideoSignature(htmlDoc))

        val jsonErr = """{"error":"requires browser"}""".toByteArray()
        assertTrue(DownloadValidator.isHtmlOrTextPayload("application/json", jsonErr))
    }

    @Test
    fun `real mp4 and mkv container headers pass video signature validation`() {
        val mp4Head = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        )
        assertFalse(DownloadValidator.isHtmlOrTextPayload("video/mp4", mp4Head))
        assertTrue(DownloadValidator.isPlayableVideoSignature(mp4Head))

        val mkvHead = byteArrayOf(
            0x1A.toByte(), 0x45, 0xDF.toByte(), 0xA3.toByte(),
            0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte(),
            0x01, 0x42, 0xF7.toByte(), 0x81.toByte(),
        )
        assertFalse(DownloadValidator.isHtmlOrTextPayload("video/x-matroska", mkvHead))
        assertTrue(DownloadValidator.isPlayableVideoSignature(mkvHead))
    }

    @Test
    fun `extension resolution handles content type disposition and url`() {
        assertEquals("mkv", DownloadValidator.resolveExtension("video/x-matroska", null, "https://cdn.example.com/file"))
        assertEquals("mp4", DownloadValidator.resolveExtension("application/octet-stream", "attachment; filename=\"movie.mp4\"", "https://cdn.example.com/dl?id=1"))
        assertEquals("webm", DownloadValidator.resolveExtension(null, null, "https://cdn.example.com/clip.webm?token=abc"))
    }

    @Test
    fun `download entity tracks completion and progress accurately`() {
        val epId = DownloadValidator.buildDownloadIdForEpisode("tv_1396", 2, 5)
        assertEquals("ep_tv_1396_s2_e5", epId)

        val partial = DownloadedMediaEntity(
            id = epId,
            mediaType = "episode",
            contentId = "ep_2_5",
            seriesId = "tv_1396",
            seriesTitle = "Breaking Bad",
            seasonNumber = 2,
            episodeNumber = 5,
            title = "Breakage",
            sourceUrl = "https://cdn.example.com/s2e5.mp4",
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = 125_000_000L,
            totalBytes = 250_000_000L,
        )
        assertFalse(partial.isCompletedPlayable)
        assertEquals(0.5f, partial.progressFraction, 0.001f)

        val completed = partial.copy(
            status = DownloadStatus.COMPLETED,
            localFilePath = "/data/user/0/com.cinetra.app/files/s2e5.mp4",
            downloadedBytes = 250_000_000L,
        )
        assertTrue(completed.isCompletedPlayable)
        assertEquals(1.0f, completed.progressFraction, 0.001f)
    }

    @Test
    fun `queued entity retains persistent headers and final path for service resume`() {
        val queued = DownloadedMediaEntity(
            id = "mv_550",
            mediaType = "movie",
            contentId = "550",
            title = "Fight Club",
            sourceUrl = "https://cdn.example.com/fightclub.mp4",
            finalFilePath = "/storage/emulated/0/Android/data/com.cinetra.app/files/Download/Cinetra/movies/Fight_Club.mp4",
            tempFilePath = "/storage/emulated/0/Android/data/com.cinetra.app/files/Download/Cinetra/movies/Fight_Club.mp4.part",
            userAgent = "CinetraAgent/1.0",
            cookieHeader = "session=abc",
            referer = "https://streamrip.fun/",
            status = DownloadStatus.QUEUED,
            queuedAtMs = 1_700_000_000_000L,
        )
        assertEquals(DownloadStatus.QUEUED, queued.status)
        assertFalse(queued.isCompletedPlayable)
        assertEquals("CinetraAgent/1.0", queued.userAgent)
        assertEquals(1_700_000_000_000L, queued.queuedAtMs)
    }

    @Test
    fun `resolveExtension and resolveMimeType honor magic bytes for misnamed and extensionless downloads`() {
        val mkvHead = byteArrayOf(
            0x1A.toByte(), 0x45, 0xDF.toByte(), 0xA3.toByte(),
            0x42, 0x82.toByte(), 0x00, 0x00,
            'm'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'r'.code.toByte(),
            'o'.code.toByte(), 's'.code.toByte(), 'k'.code.toByte(), 'a'.code.toByte(),
        )
        // Server claimed .mp4 / video/mp4, actual payload is Matroska
        assertEquals(
            "mkv",
            DownloadValidator.resolveExtension("video/mp4", "attachment; filename=\"video.mp4\"", "https://cdn.example.com/video.mp4", mkvHead),
        )
        assertEquals(
            "video/x-matroska",
            DownloadValidator.resolveMimeType("video/mp4", "attachment; filename=\"video.mp4\"", "https://cdn.example.com/video.mp4", mkvHead),
        )

        // Extensionless octet-stream carrying AVI bytes
        val aviHead = "RIFF\u0000\u0000\u0000\u0000AVI ".toByteArray(Charsets.ISO_8859_1)
        assertEquals(
            "avi",
            DownloadValidator.resolveExtension("application/octet-stream", null, "https://cdn.example.com/stream", aviHead),
        )
        assertEquals(
            "video/x-msvideo",
            DownloadValidator.resolveMimeType("application/octet-stream", null, "https://cdn.example.com/stream", aviHead),
        )
        assertTrue(DownloadValidator.isPlayableVideoSignature(aviHead))
    }

    @Test
    fun `download validator recognizes full universal container extension list`() {
        val expected = listOf(
            "mp4", "m4v", "mov", "mkv", "webm", "avi",
            "ts", "m2ts", "mts", "flv", "f4v", "wmv", "asf",
            "3gp", "3gpp", "mpeg", "mpg", "mpe", "ogv", "ogg",
            "rm", "rmvb", "vob", "mxf", "dv",
        )
        for (ext in expected) {
            assertTrue(
                "Expected $ext to be supported",
                DownloadValidator.isSupportedDirectMediaType(null, null, "https://cdn.example.com/file.$ext"),
            )
            assertEquals(
                ext,
                DownloadValidator.resolveExtension("application/octet-stream", null, "https://cdn.example.com/file.$ext"),
            )
        }
    }
}
