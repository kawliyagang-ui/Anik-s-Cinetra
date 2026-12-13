package com.example.player

import java.util.Locale

/**
 * Result of container identification using magic-byte sniffing, MIME type, and filename/URL extension.
 */
data class ContainerIdentity(
    val label: String,
    val extension: String,
    val mimeType: String,
    val detectedByMagicBytes: Boolean = false,
    val isUnknown: Boolean = false,
    val isMisnamed: Boolean = false,
)

/**
 * Single source of truth for video/subtitle extensions, MIME mappings, magic-byte container sniffing,
 * and codec/container engine-routing sets shared across the player, downloads, and local library scanner.
 */
object MediaFormatCatalog {

    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "m4v", "mov",
        "mkv", "webm",
        "avi",
        "ts", "m2ts", "mts",
        "flv", "f4v",
        "wmv", "asf",
        "3gp", "3gpp",
        "mpeg", "mpg", "mpe",
        "ogv", "ogg",
        "rm", "rmvb",
        "vob",
        "mxf",
        "dv",
    )

    val SUBTITLE_EXTENSIONS: Set<String> = setOf("srt", "ass", "ssa", "vtt", "sub", "sup")

    /**
     * Containers routed to Media3 first in Auto mode when codecs/tracks are MediaCodec-friendly.
     */
    val MEDIA3_PREFERRED_CONTAINERS: Set<String> = setOf(
        "MP4", "M4V", "MOV", "WebM", "3GP", "HLS", "DASH",
    )

    /**
     * Containers routed to LibVLC first in Auto mode for broad demuxer/codec/subtitle compatibility.
     */
    val LIBVLC_FIRST_CONTAINERS: Set<String> = setOf(
        "MKV", "AVI", "WMV", "ASF", "FLV", "F4V",
        "TS", "M2TS", "MTS", "RM", "RMVB", "VOB",
        "MXF", "OGV", "OGG", "MPEG", "MPG", "MPE", "DV",
        "Unknown",
    )

    private val EXTENSION_TO_LABEL: Map<String, String> = mapOf(
        "mp4" to "MP4",
        "m4v" to "M4V",
        "mov" to "MOV",
        "mkv" to "MKV",
        "webm" to "WebM",
        "avi" to "AVI",
        "ts" to "TS",
        "m2ts" to "M2TS",
        "mts" to "MTS",
        "flv" to "FLV",
        "f4v" to "F4V",
        "wmv" to "WMV",
        "asf" to "ASF",
        "3gp" to "3GP",
        "3gpp" to "3GP",
        "mpeg" to "MPEG",
        "mpg" to "MPG",
        "mpe" to "MPE",
        "ogv" to "OGV",
        "ogg" to "OGG",
        "rm" to "RM",
        "rmvb" to "RMVB",
        "vob" to "VOB",
        "mxf" to "MXF",
        "dv" to "DV",
        "m3u8" to "HLS",
        "mpd" to "DASH",
    )

    private val EXTENSION_TO_MIME: Map<String, String> = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/x-m4v",
        "mov" to "video/quicktime",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "avi" to "video/x-msvideo",
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "flv" to "video/x-flv",
        "f4v" to "video/x-f4v",
        "wmv" to "video/x-ms-wmv",
        "asf" to "video/x-ms-asf",
        "3gp" to "video/3gpp",
        "3gpp" to "video/3gpp",
        "mpeg" to "video/mpeg",
        "mpg" to "video/mpeg",
        "mpe" to "video/mpeg",
        "ogv" to "video/ogg",
        "ogg" to "video/ogg",
        "rm" to "application/vnd.rn-realmedia",
        "rmvb" to "application/vnd.rn-realmedia-vbr",
        "vob" to "video/mpeg",
        "mxf" to "application/mxf",
        "dv" to "video/x-dv",
        "m3u8" to "application/x-mpegURL",
        "mpd" to "application/dash+xml",
    )

    // ASF/WMV header GUID: 30 26 B2 75 8E 66 CF 11 A6 D9 00 AA 00 62 CE 6C
    private val ASF_GUID_PREFIX = byteArrayOf(
        0x30, 0x26, 0xB2.toByte(), 0x75,
        0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
        0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(),
        0x00, 0x62, 0xCE.toByte(), 0x6C,
    )

    // MXF Partition Pack SMPTE Universal Label prefix: 06 0E 2B 34 02 05 01 01 0D 01 02 01 01 02
    private val MXF_UL_PREFIX = byteArrayOf(
        0x06, 0x0E, 0x2B, 0x34,
        0x02, 0x05, 0x01, 0x01,
        0x0D, 0x01, 0x02, 0x01,
        0x01, 0x02,
    )

    fun isVideoExtension(ext: String?): Boolean =
        !ext.isNullOrBlank() && ext.trim().removePrefix(".").lowercase(Locale.US) in VIDEO_EXTENSIONS

    fun isSubtitleExtension(ext: String?): Boolean =
        !ext.isNullOrBlank() && ext.trim().removePrefix(".").lowercase(Locale.US) in SUBTITLE_EXTENSIONS

    fun mimeTypeForExtension(ext: String): String =
        EXTENSION_TO_MIME[ext.trim().removePrefix(".").lowercase(Locale.US)] ?: "application/octet-stream"

    fun extensionForMimeType(contentType: String?): String? {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (mime.isBlank()) return null
        return when {
            mime == "video/mp4" || mime == "application/mp4" -> "mp4"
            mime == "video/x-m4v" || mime == "video/m4v" -> "m4v"
            mime == "video/quicktime" -> "mov"
            mime == "video/x-matroska" || mime == "application/x-matroska" || mime.contains("matroska") -> "mkv"
            mime == "video/webm" || mime.contains("webm") -> "webm"
            mime == "video/x-msvideo" || mime == "video/avi" || mime == "video/msvideo" -> "avi"
            mime == "video/mp2t" || mime == "video/mpeg2-ts" -> "ts"
            mime == "video/x-m2ts" -> "m2ts"
            mime == "video/x-flv" || mime == "video/flv" -> "flv"
            mime == "video/x-f4v" -> "f4v"
            mime == "video/x-ms-wmv" || mime == "video/wmv" -> "wmv"
            mime == "video/x-ms-asf" || mime == "application/vnd.ms-asf" -> "asf"
            mime == "video/3gpp" || mime == "video/3gpp2" -> "3gp"
            mime == "video/mpeg" || mime == "video/mpg" -> "mpg"
            mime == "video/ogg" || mime == "application/ogg" -> "ogv"
            mime == "application/vnd.rn-realmedia-vbr" -> "rmvb"
            mime == "application/vnd.rn-realmedia" -> "rm"
            mime == "video/x-ms-vob" || mime == "video/dvd" -> "vob"
            mime == "application/mxf" || mime == "video/mxf" -> "mxf"
            mime == "video/x-dv" || mime == "video/dv" -> "dv"
            mime == "application/x-mpegurl" || mime == "application/vnd.apple.mpegurl" -> "m3u8"
            mime == "application/dash+xml" -> "mpd"
            else -> null
        }
    }

    fun labelForExtension(ext: String): String =
        EXTENSION_TO_LABEL[ext.trim().removePrefix(".").lowercase(Locale.US)] ?: "Unknown"

    fun extractExtension(fileNameOrUrl: String?): String? {
        if (fileNameOrUrl.isNullOrBlank()) return null
        val path = fileNameOrUrl.substringBefore('?').substringBefore('#')
        val last = path.substringAfterLast('/')
        if (!last.contains('.')) return null
        val ext = last.substringAfterLast('.').lowercase(Locale.US)
        return ext.takeIf { it.isNotBlank() && it.length <= 5 && it.all { ch -> ch.isLetterOrDigit() } }
    }

    fun extractFileNameFromDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
            .find(disposition)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    /**
     * Checks whether raw leading bytes match any known video container signature
     * (never treats HTML/XML/JSON text payloads as video).
     */
    fun isPlayableVideoSignature(headBytes: ByteArray): Boolean {
        if (headBytes.size < 4) return false
        if (looksLikeTextDocument(headBytes)) return false
        val sniffed = sniffContainer(headBytes) ?: return false
        return sniffed.label != "HLS" && sniffed.label != "DASH"
    }

    fun looksLikeTextDocument(headBytes: ByteArray): Boolean {
        if (headBytes.isEmpty()) return false
        val preview = headBytes
            .take(256)
            .toByteArray()
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase(Locale.US)
        return preview.startsWith("<!doctype") ||
            preview.startsWith("<html") ||
            preview.startsWith("<head") ||
            preview.startsWith("<body") ||
            preview.startsWith("<script") ||
            preview.startsWith("<?xml")
    }

    /**
     * Inspects magic bytes/container signatures without trusting filename or MIME type.
     */
    fun sniffContainer(
        headBytes: ByteArray,
        hintExtension: String? = null,
        hintMimeType: String? = null,
    ): ContainerIdentity? {
        if (headBytes.size < 4) return null
        val normExt = hintExtension?.trim()?.removePrefix(".")?.lowercase(Locale.US).orEmpty()
        val normMime = hintMimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()

        // Text-based streaming manifests (check before binary sync heuristics)
        val asciiPrefix = headBytes.take(128).toByteArray().toString(Charsets.US_ASCII)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase(Locale.US)
        if (asciiPrefix.startsWith("#extm3u")) {
            return ContainerIdentity("HLS", "m3u8", "application/x-mpegURL", detectedByMagicBytes = true)
        }
        if (asciiPrefix.startsWith("<mpd") || (asciiPrefix.startsWith("<?xml") && "<mpd" in asciiPrefix)) {
            return ContainerIdentity("DASH", "mpd", "application/dash+xml", detectedByMagicBytes = true)
        }
        if (looksLikeTextDocument(headBytes)) {
            return null
        }

        // 1. ISO BMFF (MP4 / MOV / M4V / F4V / 3GP): "ftyp" at offset 4
        if (headBytes.size >= 12 &&
            headBytes[4] == 'f'.code.toByte() &&
            headBytes[5] == 't'.code.toByte() &&
            headBytes[6] == 'y'.code.toByte() &&
            headBytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(headBytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            return when {
                brand.startsWith("qt") -> ContainerIdentity("MOV", "mov", "video/quicktime", true)
                brand.startsWith("m4v") -> ContainerIdentity("M4V", "m4v", "video/x-m4v", true)
                brand.startsWith("f4v") || brand.startsWith("f4p") || brand.startsWith("f4a") || brand.startsWith("f4b") ->
                    ContainerIdentity("F4V", "f4v", "video/x-f4v", true)
                brand.startsWith("3g") -> ContainerIdentity("3GP", "3gp", "video/3gpp", true)
                normExt == "m4v" || normMime == "video/x-m4v" ->
                    ContainerIdentity("M4V", "m4v", "video/x-m4v", true)
                normExt == "f4v" || normMime == "video/x-f4v" ->
                    ContainerIdentity("F4V", "f4v", "video/x-f4v", true)
                normExt == "mov" || normMime == "video/quicktime" ->
                    ContainerIdentity("MOV", "mov", "video/quicktime", true)
                else -> ContainerIdentity("MP4", "mp4", "video/mp4", true)
            }
        }

        // 2. EBML (Matroska MKV / WebM): 1A 45 DF A3
        if (headBytes[0] == 0x1A.toByte() &&
            headBytes[1] == 0x45.toByte() &&
            headBytes[2] == 0xDF.toByte() &&
            headBytes[3] == 0xA3.toByte()
        ) {
            val headerAscii = headBytes.take(128).toByteArray().toString(Charsets.ISO_8859_1).lowercase(Locale.US)
            return when {
                "webm" in headerAscii -> ContainerIdentity("WebM", "webm", "video/webm", true)
                "matroska" in headerAscii -> ContainerIdentity("MKV", "mkv", "video/x-matroska", true)
                normExt == "webm" || normMime.contains("webm") ->
                    ContainerIdentity("WebM", "webm", "video/webm", true)
                else -> ContainerIdentity("MKV", "mkv", "video/x-matroska", true)
            }
        }

        // 3. RIFF .... AVI
        if (headBytes.size >= 12 &&
            headBytes[0] == 'R'.code.toByte() &&
            headBytes[1] == 'I'.code.toByte() &&
            headBytes[2] == 'F'.code.toByte() &&
            headBytes[3] == 'F'.code.toByte() &&
            headBytes[8] == 'A'.code.toByte() &&
            headBytes[9] == 'V'.code.toByte() &&
            headBytes[10] == 'I'.code.toByte() &&
            headBytes[11] == ' '.code.toByte()
        ) {
            return ContainerIdentity("AVI", "avi", "video/x-msvideo", true)
        }

        // 4. FLV ("FLV" + version byte)
        if (headBytes[0] == 'F'.code.toByte() &&
            headBytes[1] == 'L'.code.toByte() &&
            headBytes[2] == 'V'.code.toByte() &&
            headBytes[3] in 0x01..0x09
        ) {
            return ContainerIdentity("FLV", "flv", "video/x-flv", true)
        }

        // 5. ASF / WMV GUID (check full 16 bytes when available, else first 8 bytes)
        if (headBytes.size >= 8 && startsWithBytes(headBytes, ASF_GUID_PREFIX, minOf(headBytes.size, ASF_GUID_PREFIX.size))) {
            return if (normExt == "asf" || normMime.contains("asf")) {
                ContainerIdentity("ASF", "asf", "video/x-ms-asf", true)
            } else {
                ContainerIdentity("WMV", "wmv", "video/x-ms-wmv", true)
            }
        }

        // 6. RealMedia RM / RMVB (".RMF")
        if (headBytes[0] == '.'.code.toByte() &&
            headBytes[1] == 'R'.code.toByte() &&
            headBytes[2] == 'M'.code.toByte() &&
            headBytes[3] == 'F'.code.toByte()
        ) {
            return if (normExt == "rm" || normMime == "application/vnd.rn-realmedia") {
                ContainerIdentity("RM", "rm", "application/vnd.rn-realmedia", true)
            } else {
                ContainerIdentity("RMVB", "rmvb", "application/vnd.rn-realmedia-vbr", true)
            }
        }

        // 7. Ogg / OGV ("OggS")
        if (headBytes[0] == 'O'.code.toByte() &&
            headBytes[1] == 'g'.code.toByte() &&
            headBytes[2] == 'g'.code.toByte() &&
            headBytes[3] == 'S'.code.toByte()
        ) {
            return if (normExt == "ogg") {
                ContainerIdentity("OGG", "ogg", "video/ogg", true)
            } else {
                ContainerIdentity("OGV", "ogv", "video/ogg", true)
            }
        }

        // 8. MPEG-PS / VOB (Pack Start Code 00 00 01 BA)
        if (headBytes[0] == 0x00.toByte() &&
            headBytes[1] == 0x00.toByte() &&
            headBytes[2] == 0x01.toByte() &&
            headBytes[3] == 0xBA.toByte()
        ) {
            return when (normExt) {
                "vob" -> ContainerIdentity("VOB", "vob", "video/mpeg", true)
                "mpeg" -> ContainerIdentity("MPEG", "mpeg", "video/mpeg", true)
                "mpe" -> ContainerIdentity("MPE", "mpe", "video/mpeg", true)
                else -> ContainerIdentity("MPG", "mpg", "video/mpeg", true)
            }
        }

        // 9. MXF (SMPTE UL prefix, allowing optional run-in within first 256 bytes)
        if (containsSubarray(headBytes, MXF_UL_PREFIX, maxScanOffset = minOf(headBytes.size - MXF_UL_PREFIX.size, 256))) {
            return ContainerIdentity("MXF", "mxf", "application/mxf", true)
        }

        // 10. BDAV M2TS / MTS (192-byte packets: 4-byte timestamp + 0x47 sync byte)
        if (headBytes.size >= 389 &&
            headBytes[4] == 0x47.toByte() &&
            headBytes[196] == 0x47.toByte() &&
            headBytes[388] == 0x47.toByte()
        ) {
            return if (normExt == "mts") {
                ContainerIdentity("MTS", "mts", "video/mp2t", true)
            } else {
                ContainerIdentity("M2TS", "m2ts", "video/mp2t", true)
            }
        }
        if (headBytes.size in 197..388 &&
            headBytes[4] == 0x47.toByte() &&
            headBytes[196] == 0x47.toByte()
        ) {
            return if (normExt == "mts") {
                ContainerIdentity("MTS", "mts", "video/mp2t", true)
            } else {
                ContainerIdentity("M2TS", "m2ts", "video/mp2t", true)
            }
        }

        // 11. MPEG-TS (188-byte packets starting with 0x47 sync byte)
        if (headBytes.size >= 377 &&
            headBytes[0] == 0x47.toByte() &&
            headBytes[188] == 0x47.toByte() &&
            headBytes[376] == 0x47.toByte()
        ) {
            return ContainerIdentity("TS", "ts", "video/mp2t", true)
        }
        if (headBytes.size >= 189 &&
            headBytes[0] == 0x47.toByte() &&
            headBytes[188] == 0x47.toByte()
        ) {
            return ContainerIdentity("TS", "ts", "video/mp2t", true)
        }
        if (headBytes.size in 12..188 && headBytes[0] == 0x47.toByte() &&
            (normExt == "ts" || normMime.contains("mp2t"))
        ) {
            return ContainerIdentity("TS", "ts", "video/mp2t", true)
        }

        // 12. Raw DV (DIF sequence header: 0x1F 0x07 0x00, or 0x1F 0x07 0x01)
        if (headBytes.size >= 8 &&
            headBytes[0] == 0x1F.toByte() &&
            headBytes[1] == 0x07.toByte() &&
            headBytes[2] == 0x00.toByte()
        ) {
            return ContainerIdentity("DV", "dv", "video/x-dv", true)
        }

        return null
    }

    /**
     * Full identification combining magic bytes, MIME type, Content-Disposition, and URI/filename extension.
     * Magic bytes take highest priority so misnamed and extensionless files are routed accurately.
     */
    fun identifyContainer(
        headBytes: ByteArray?,
        mimeType: String? = null,
        fileNameOrUrl: String? = null,
        contentDisposition: String? = null,
    ): ContainerIdentity {
        val dispositionName = extractFileNameFromDisposition(contentDisposition)
        val claimedExt = extractExtension(dispositionName) ?: extractExtension(fileNameOrUrl)
        val claimedKnownExt = claimedExt?.takeIf { it in VIDEO_EXTENSIONS || it == "m3u8" || it == "mpd" }
        val mimeExt = extensionForMimeType(mimeType)

        if (headBytes != null && headBytes.isNotEmpty()) {
            val sniffed = sniffContainer(
                headBytes = headBytes,
                hintExtension = claimedKnownExt ?: mimeExt,
                hintMimeType = mimeType,
            )
            if (sniffed != null) {
                val misnamed = claimedKnownExt != null && !areEquivalentExtensions(claimedKnownExt, sniffed.extension)
                return sniffed.copy(isMisnamed = misnamed)
            }
        }

        if (mimeExt != null) {
            val label = labelForExtension(mimeExt)
            val misnamed = claimedKnownExt != null && !areEquivalentExtensions(claimedKnownExt, mimeExt)
            return ContainerIdentity(
                label = label,
                extension = mimeExt,
                mimeType = mimeTypeForExtension(mimeExt),
                detectedByMagicBytes = false,
                isUnknown = false,
                isMisnamed = misnamed,
            )
        }

        if (claimedKnownExt != null) {
            return ContainerIdentity(
                label = labelForExtension(claimedKnownExt),
                extension = claimedKnownExt,
                mimeType = mimeTypeForExtension(claimedKnownExt),
                detectedByMagicBytes = false,
                isUnknown = false,
            )
        }

        return ContainerIdentity(
            label = "Unknown",
            extension = "bin",
            mimeType = mimeType?.substringBefore(';')?.trim()?.ifBlank { "application/octet-stream" }
                ?: "application/octet-stream",
            detectedByMagicBytes = false,
            isUnknown = true,
        )
    }

    private fun areEquivalentExtensions(a: String, b: String): Boolean {
        val na = a.lowercase(Locale.US)
        val nb = b.lowercase(Locale.US)
        if (na == nb) return true
        val groups = listOf(
            setOf("ts", "m2ts", "mts"),
            setOf("mpeg", "mpg", "mpe"),
            setOf("3gp", "3gpp"),
            setOf("ogv", "ogg"),
            setOf("rm", "rmvb"),
            setOf("mp4", "m4v"),
            setOf("wmv", "asf"),
            setOf("flv", "f4v"),
        )
        return groups.any { na in it && nb in it }
    }

    fun isLibVlcFirstAudioMime(mime: String?): Boolean {
        val m = mime?.lowercase(Locale.US).orEmpty()
        return m.contains("ac3") ||
            m.contains("ac-3") ||
            m.contains("eac3") ||
            m.contains("ec-3") ||
            m.contains("dts") ||
            m.contains("true-hd") ||
            m.contains("truehd") ||
            m.contains("mlp") ||
            m.contains("wma") ||
            m.contains("x-ms-wma") ||
            m.contains("amr") ||
            m.contains("realaudio") ||
            m.contains("ra_") ||
            m.contains("cook")
    }

    fun isLibVlcFirstSubtitleMime(mime: String?): Boolean {
        val m = mime?.lowercase(Locale.US).orEmpty()
        return m.contains("ssa") ||
            m.contains("ass") ||
            m.contains("pgs") ||
            m.contains("hdmv") ||
            m.contains("vobsub") ||
            m.contains("dvd") ||
            m.contains("x-sub") ||
            m.contains("subpicture")
    }

    fun isLibVlcFirstSubtitleExtension(nameOrUri: String?): Boolean {
        val ext = extractExtension(nameOrUri)?.lowercase(Locale.US) ?: return false
        return ext in setOf("ass", "ssa", "sub", "sup", "idx")
    }

    fun isLegacyOrUnusualVideoMime(mime: String?): Boolean {
        val m = mime?.lowercase(Locale.US).orEmpty()
        return m.contains("mpeg2") ||
            m.contains("mpeg1") ||
            m.contains("video/mpeg") ||
            m.contains("divx") ||
            m.contains("xvid") ||
            m.contains("wmv") ||
            m.contains("vc1") ||
            m.contains("vc-1") ||
            m.contains("theora") ||
            m.contains("realvideo") ||
            m.contains("rv40") ||
            m.contains("rv30") ||
            m.contains("prores") ||
            m.contains("mjpeg") ||
            m.contains("motion-jpeg") ||
            m.contains("x-dv") ||
            m.contains("video/dv") ||
            m.contains("flv") ||
            m.contains("sorenson") ||
            m.contains("h263") ||
            m.contains("3gpp")
    }

    private fun startsWithBytes(data: ByteArray, prefix: ByteArray, length: Int): Boolean {
        if (data.size < length) return false
        for (i in 0 until length) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }

    private fun containsSubarray(data: ByteArray, target: ByteArray, maxScanOffset: Int): Boolean {
        if (maxScanOffset < 0 || data.size < target.size) return false
        for (offset in 0..maxScanOffset) {
            var match = true
            for (i in target.indices) {
                if (data[offset + i] != target[i]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}
