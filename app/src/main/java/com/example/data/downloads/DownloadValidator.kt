package com.example.data.downloads

import java.util.Locale

object DownloadValidator {

    private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts")

    fun buildDownloadIdForMovie(movieId: String): String =
        "movie_${sanitizeFileName(movieId)}"

    fun buildDownloadIdForEpisode(seriesId: String, seasonNumber: Int, episodeNumber: Int): String =
        "ep_${sanitizeFileName(seriesId)}_s${seasonNumber}_e${episodeNumber}"

    fun sanitizeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "media" }

    fun isHtmlOrTextPayload(contentType: String?, headBytes: ByteArray): Boolean {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (mime == "text/html" || mime == "application/xhtml+xml" || mime == "application/json") {
            return true
        }
        val preview = headBytes
            .take(256)
            .toByteArray()
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase(Locale.US)
        if (preview.startsWith("<!doctype") ||
            preview.startsWith("<html") ||
            preview.startsWith("<head") ||
            preview.startsWith("<body") ||
            preview.startsWith("<script") ||
            preview.startsWith("<?xml")
        ) {
            return true
        }
        if (mime.startsWith("text/") && !preview.startsWith("#extm3u")) {
            return true
        }
        return false
    }

    fun isSupportedDirectMediaType(
        contentType: String?,
        contentDisposition: String?,
        url: String,
    ): Boolean {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (mime.startsWith("video/")) return true
        if (mime == "application/octet-stream" ||
            mime == "binary/octet-stream" ||
            mime == "application/mp4" ||
            mime == "application/x-matroska"
        ) {
            return true
        }
        val filename = extractFileNameFromDisposition(contentDisposition) ?: extractFileNameFromUrl(url)
        val ext = filename?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        return ext in videoExtensions
    }

    fun isPlayableVideoSignature(headBytes: ByteArray): Boolean {
        if (headBytes.size < 12) return false
        if (isHtmlOrTextPayload(null, headBytes)) return false

        // ISO BMFF / MP4 / M4V / MOV: bytes 4..7 == "ftyp"
        if (headBytes[4] == 'f'.code.toByte() &&
            headBytes[5] == 't'.code.toByte() &&
            headBytes[6] == 'y'.code.toByte() &&
            headBytes[7] == 'p'.code.toByte()
        ) {
            return true
        }
        // Matroska / WebM EBML header: 1A 45 DF A3
        if (headBytes[0] == 0x1A.toByte() &&
            headBytes[1] == 0x45.toByte() &&
            headBytes[2] == 0xDF.toByte() &&
            headBytes[3] == 0xA3.toByte()
        ) {
            return true
        }
        // AVI: RIFF....AVI
        if (headBytes[0] == 'R'.code.toByte() &&
            headBytes[1] == 'I'.code.toByte() &&
            headBytes[2] == 'F'.code.toByte() &&
            headBytes[3] == 'F'.code.toByte() &&
            headBytes[8] == 'A'.code.toByte() &&
            headBytes[9] == 'V'.code.toByte() &&
            headBytes[10] == 'I'.code.toByte()
        ) {
            return true
        }
        // FLV
        if (headBytes[0] == 'F'.code.toByte() &&
            headBytes[1] == 'L'.code.toByte() &&
            headBytes[2] == 'V'.code.toByte()
        ) {
            return true
        }
        // Ogg
        if (headBytes[0] == 'O'.code.toByte() &&
            headBytes[1] == 'g'.code.toByte() &&
            headBytes[2] == 'g'.code.toByte() &&
            headBytes[3] == 'S'.code.toByte()
        ) {
            return true
        }
        // MPEG-TS sync byte 0x47
        if (headBytes[0] == 0x47.toByte()) {
            return true
        }
        return false
    }

    fun resolveExtension(contentType: String?, contentDisposition: String?, url: String): String {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        when (mime) {
            "video/mp4", "application/mp4" -> return "mp4"
            "video/x-matroska", "application/x-matroska" -> return "mkv"
            "video/webm" -> return "webm"
            "video/quicktime" -> return "mov"
            "video/x-m4v" -> return "m4v"
            "video/x-msvideo" -> return "avi"
        }
        val filename = extractFileNameFromDisposition(contentDisposition) ?: extractFileNameFromUrl(url)
        val ext = filename?.substringAfterLast('.', "")?.lowercase(Locale.US)
        if (ext != null && ext in videoExtensions) return ext
        return "mp4"
    }

    private fun extractFileNameFromDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
            .find(disposition)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractFileNameFromUrl(url: String): String? {
        val path = url.substringBefore('?').substringBefore('#')
        return path.substringAfterLast('/', "").takeIf { it.contains('.') }
    }
}
