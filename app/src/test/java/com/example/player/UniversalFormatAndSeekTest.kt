package com.example.player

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
    // Pending-seek settling edge cases
    // -------------------------------------------------------------------------

    @Test
    fun `pending seek ignores stale zero and pre-seek callbacks until near target`() {
        val target = 600_000L // 10:00
        val seekStart = PlaybackProgressPolicy.startSeek(targetMs = target, durationMs = 3_600_000L, nowMs = 10_000L)

        // Engine briefly reports 0 during seek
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

    @Test
    fun `pending seek timeout guards against broken zero report wiping target`() {
        val target = 1_200_000L // 20:00
        val seekStart = PlaybackProgressPolicy.startSeek(targetMs = target, durationMs = 3_600_000L, nowMs = 1_000L)
        val timedOutZero = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 0L,
            isPreparing = false,
            seekState = seekStart,
            nowMs = 1_000L + PlaybackProgressPolicy.SEEK_SETTLE_TIMEOUT_MS + 100L,
        )
        assertEquals(target, timedOutZero.effectivePositionMs)
        assertFalse(timedOutZero.acceptedEnginePosition)
        assertFalse(timedOutZero.nextSeekState.isSettling)
    }

    @Test
    fun `per-file subtitle delay policy records, evicts oldest at max, removes zero, and round-trips JSON`() {
        var map = emptyMap<String, Long>()
        map = PerFileSubtitleDelayPolicy.record(map, "movie:1", 250L, maxEntries = 3)
        map = PerFileSubtitleDelayPolicy.record(map, "movie:2", -500L, maxEntries = 3)
        map = PerFileSubtitleDelayPolicy.record(map, "movie:3", 1200L, maxEntries = 3)
        // Update movie:1 -> moves to most recent
        map = PerFileSubtitleDelayPolicy.record(map, "movie:1", -100L, maxEntries = 3)
        // Adding movie:4 evicts movie:2 (eldest)
        map = PerFileSubtitleDelayPolicy.record(map, "movie:4", 300L, maxEntries = 3)

        assertEquals(3, map.size)
        assertEquals(0L, PerFileSubtitleDelayPolicy.lookup(map, "movie:2"))
        assertEquals(-100L, PerFileSubtitleDelayPolicy.lookup(map, "movie:1"))
        assertEquals(300L, PerFileSubtitleDelayPolicy.lookup(map, "movie:4"))

        // Setting delay to 0 removes the entry cleanly
        map = PerFileSubtitleDelayPolicy.record(map, "movie:1", 0L, maxEntries = 3)
        assertEquals(2, map.size)
        assertEquals(0L, PerFileSubtitleDelayPolicy.lookup(map, "movie:1"))

        val encoded = PerFileSubtitleDelayPolicy.encode(map)
        val decoded = PerFileSubtitleDelayPolicy.decode(encoded)
        assertEquals(map, decoded)

        // Corrupt JSON returns empty map safely
        assertNotNull(PerFileSubtitleDelayPolicy.decode("{broken json"))
        assertTrue(PerFileSubtitleDelayPolicy.decode("{broken json").isEmpty())
    }
}
