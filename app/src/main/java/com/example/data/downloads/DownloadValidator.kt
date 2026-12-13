package com.example.data.downloads

import com.example.player.MediaFormatCatalog
import java.util.Locale

object DownloadValidator {

    val videoExtensions: Set<String>
        get() = MediaFormatCatalog.VIDEO_EXTENSIONS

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
            mime == "application/x-matroska" ||
            mime == "application/vnd.rn-realmedia" ||
            mime == "application/vnd.rn-realmedia-vbr" ||
            mime == "application/mxf" ||
            mime == "application/ogg" ||
            mime == "application/x-shockwave-flash" ||
            mime == "application/x-mpegurl" ||
            mime == "application/vnd.apple.mpegurl" ||
            mime == "application/dash+xml"
        ) {
            return true
        }
        val filename = extractFileNameFromDisposition(contentDisposition) ?: extractFileNameFromUrl(url)
        val ext = filename?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        return MediaFormatCatalog.isVideoExtension(ext)
    }

    fun isPlayableVideoSignature(headBytes: ByteArray): Boolean {
        if (isHtmlOrTextPayload(null, headBytes)) return false
        return MediaFormatCatalog.isPlayableVideoSignature(headBytes)
    }

    fun resolveExtension(
        contentType: String?,
        contentDisposition: String?,
        url: String,
        headBytes: ByteArray? = null,
    ): String {
        val filename = extractFileNameFromDisposition(contentDisposition) ?: extractFileNameFromUrl(url)
        val declaredExt = filename?.substringAfterLast('.', "")?.lowercase(Locale.US)
            ?.takeIf { MediaFormatCatalog.isVideoExtension(it) }
        val mimeExt = MediaFormatCatalog.extensionForMimeType(contentType)
        val sniffed = headBytes?.takeIf { it.isNotEmpty() }?.let { MediaFormatCatalog.sniffContainer(it) }
        val sniffedExt = sniffed?.extension?.takeIf { it.isNotBlank() && MediaFormatCatalog.isVideoExtension(it) }

        if (sniffedExt != null) {
            // Keep compatible declared/MIME extensions (e.g., m4v/mov/3gp/f4v inside ftyp or mts/m2ts)
            if (declaredExt != null && isCompatibleContainerExtension(declaredExt, sniffedExt)) {
                return declaredExt
            }
            if (mimeExt != null && isCompatibleContainerExtension(mimeExt, sniffedExt)) {
                return mimeExt
            }
            return sniffedExt
        }
        if (declaredExt != null && (mimeExt == null || isCompatibleContainerExtension(declaredExt, mimeExt))) {
            return declaredExt
        }
        if (mimeExt != null) return mimeExt
        if (declaredExt != null) return declaredExt
        return "mp4"
    }

    fun resolveMimeType(
        contentType: String?,
        contentDisposition: String?,
        url: String,
        headBytes: ByteArray? = null,
    ): String {
        val sniffed = headBytes?.takeIf { it.isNotEmpty() }?.let { MediaFormatCatalog.sniffContainer(it) }
        if (sniffed != null && sniffed.mimeType.isNotBlank()) {
            val rawMime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            val mimeExt = MediaFormatCatalog.extensionForMimeType(rawMime)
            if (rawMime.isBlank() ||
                rawMime == "application/octet-stream" ||
                rawMime == "binary/octet-stream" ||
                (mimeExt != null && !isCompatibleContainerExtension(mimeExt, sniffed.extension))
            ) {
                return sniffed.mimeType
            }
            return rawMime
        }
        val cleanMime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanMime.isNotBlank() &&
            cleanMime != "application/octet-stream" &&
            cleanMime != "binary/octet-stream"
        ) {
            return cleanMime
        }
        val ext = resolveExtension(contentType, contentDisposition, url, headBytes)
        return MediaFormatCatalog.mimeTypeForExtension(ext)
    }

    private fun isCompatibleContainerExtension(candidate: String, sniffed: String): Boolean {
        if (candidate == sniffed) return true
        val bmffFamily = setOf("mp4", "m4v", "mov", "3gp", "3gpp", "f4v")
        if (candidate in bmffFamily && sniffed in bmffFamily) return true
        val tsFamily = setOf("ts", "m2ts", "mts")
        if (candidate in tsFamily && sniffed in tsFamily) return true
        val mpegFamily = setOf("mpeg", "mpg", "mpe", "vob")
        if (candidate in mpegFamily && sniffed in mpegFamily) return true
        val asfFamily = setOf("wmv", "asf")
        if (candidate in asfFamily && sniffed in asfFamily) return true
        val rmFamily = setOf("rm", "rmvb")
        if (candidate in rmFamily && sniffed in rmFamily) return true
        val oggFamily = setOf("ogv", "ogg")
        if (candidate in oggFamily && sniffed in oggFamily) return true
        return false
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
