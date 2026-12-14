package com.example.player

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.util.Locale

/**
 * Pure, unit-testable state transitions for [CinetraPlaybackState].
 */
object CinetraPlayerStateMachine {
    fun onPrepareStarted(): CinetraPlaybackState = CinetraPlaybackState.LOADING

    fun onFileLoaded(playWhenReady: Boolean): CinetraPlaybackState =
        if (playWhenReady) CinetraPlaybackState.BUFFERING else CinetraPlaybackState.PAUSED

    fun onBufferingChanged(
        current: CinetraPlaybackState,
        buffering: Boolean,
        isPaused: Boolean,
        isSeeking: Boolean,
    ): CinetraPlaybackState {
        if (current == CinetraPlaybackState.ERROR || current == CinetraPlaybackState.ENDED || current == CinetraPlaybackState.IDLE) {
            return current
        }
        if (isSeeking) return CinetraPlaybackState.SEEKING
        if (buffering) return CinetraPlaybackState.BUFFERING
        return if (isPaused) CinetraPlaybackState.PAUSED else CinetraPlaybackState.PLAYING
    }

    fun onPauseChanged(
        current: CinetraPlaybackState,
        paused: Boolean,
        buffering: Boolean,
        isSeeking: Boolean,
    ): CinetraPlaybackState {
        if (current == CinetraPlaybackState.ERROR || current == CinetraPlaybackState.ENDED || current == CinetraPlaybackState.IDLE) {
            return current
        }
        if (isSeeking) return CinetraPlaybackState.SEEKING
        if (buffering && !paused) return CinetraPlaybackState.BUFFERING
        return if (paused) CinetraPlaybackState.PAUSED else CinetraPlaybackState.PLAYING
    }

    fun onSeekStarted(current: CinetraPlaybackState): CinetraPlaybackState {
        if (current == CinetraPlaybackState.IDLE || current == CinetraPlaybackState.ERROR) {
            return current
        }
        return CinetraPlaybackState.SEEKING
    }

    fun onSeekSettled(paused: Boolean, buffering: Boolean): CinetraPlaybackState = when {
        buffering -> CinetraPlaybackState.BUFFERING
        paused -> CinetraPlaybackState.PAUSED
        else -> CinetraPlaybackState.PLAYING
    }

    fun onPlaybackEnded(): CinetraPlaybackState = CinetraPlaybackState.ENDED

    fun onFatalError(): CinetraPlaybackState = CinetraPlaybackState.ERROR
}

/**
 * Pure, unit-testable track matching & selection helpers for Cinetra Player.
 */
object CinetraTrackSelector {
    private val languageAliases: Map<String, Set<String>> = listOf(
        setOf("bn", "ben", "bengali", "bangla"),
        setOf("en", "eng", "english"),
        setOf("hi", "hin", "hindi"),
        setOf("ja", "jpn", "japanese"),
        setOf("ko", "kor", "korean"),
        setOf("zh", "zho", "chi", "chinese"),
        setOf("es", "spa", "spanish"),
        setOf("fr", "fra", "fre", "french"),
        setOf("de", "deu", "ger", "german"),
        setOf("it", "ita", "italian"),
        setOf("pt", "por", "portuguese"),
        setOf("ru", "rus", "russian"),
        setOf("ar", "ara", "arabic"),
        setOf("ta", "tam", "tamil"),
        setOf("te", "tel", "telugu"),
        setOf("ml", "mal", "malayalam"),
        setOf("ur", "urd", "urdu"),
        setOf("tr", "tur", "turkish"),
        setOf("id", "ind", "indonesian"),
        setOf("th", "tha", "thai"),
        setOf("vi", "vie", "vietnamese"),
    ).flatMap { group -> group.map { it to group } }.toMap()

    private fun languagesMatch(trackLangRaw: String?, preferredLangRaw: String): Boolean {
        val lang = trackLangRaw.orEmpty().trim().lowercase(Locale.US)
        val pref = preferredLangRaw.trim().lowercase(Locale.US)
        if (lang.isBlank() || pref.isBlank()) return false
        if (lang == pref || lang.startsWith("$pref-") || lang.startsWith("${pref}_") || pref.startsWith("$lang-")) {
            return true
        }
        val langBase = lang.substringBefore('-').substringBefore('_')
        val prefBase = pref.substringBefore('-').substringBefore('_')
        if (langBase == prefBase) return true
        val prefGroup = languageAliases[prefBase]
        if (prefGroup != null && langBase in prefGroup) return true
        return langBase.startsWith(prefBase.take(2)) && prefBase.length >= 3 && langBase.length >= 3
    }

    fun choosePreferredAudioTrack(
        tracks: List<UnifiedTrackInfo>,
        preferredLanguage: String,
    ): UnifiedTrackInfo? {
        if (tracks.isEmpty()) return null
        val pref = preferredLanguage.trim().lowercase(Locale.US)
        if (pref.isNotBlank()) {
            val match = tracks.firstOrNull { track ->
                languagesMatch(track.language, pref)
            }
            if (match != null) return match
        }
        return tracks.firstOrNull { it.isSelected } ?: tracks.first()
    }

    fun findMatchingTrack(
        tracks: List<UnifiedTrackInfo>,
        targetLabel: String?,
        targetLanguage: String?,
        preferExternal: Boolean? = null,
    ): UnifiedTrackInfo? {
        if (tracks.isEmpty()) return null
        if (!targetLabel.isNullOrBlank()) {
            tracks.firstOrNull {
                it.label.equals(targetLabel, ignoreCase = true) &&
                    (preferExternal == null || it.isExternal == preferExternal)
            }?.let { return it }
        }
        if (!targetLanguage.isNullOrBlank()) {
            tracks.firstOrNull {
                languagesMatch(it.language, targetLanguage) &&
                    (preferExternal == null || it.isExternal == preferExternal)
            }?.let { return it }
        }
        return null
    }

    fun chooseInitialSubtitleTrack(
        tracks: List<UnifiedTrackInfo>,
        autoDetectSubtitles: Boolean,
    ): UnifiedTrackInfo? {
        if (!autoDetectSubtitles || tracks.isEmpty()) return null
        return tracks.firstOrNull { it.isExternal }
            ?: tracks.firstOrNull { it.isSelected }
            ?: tracks.firstOrNull()
    }

    val ORDERED_PLAYBACK_SPEEDS: List<Float> = PlayerSettingsState.ALLOWED_SPEEDS

    private val languageDisplayNames: Map<String, String> = mapOf(
        "bn" to "Bengali", "ben" to "Bengali", "bengali" to "Bengali", "bangla" to "Bengali",
        "en" to "English", "eng" to "English",
        "hi" to "Hindi", "hin" to "Hindi",
        "ja" to "Japanese", "jpn" to "Japanese",
        "ko" to "Korean", "kor" to "Korean",
        "zh" to "Chinese", "zho" to "Chinese", "chi" to "Chinese",
        "es" to "Spanish", "spa" to "Spanish",
        "fr" to "French", "fra" to "French", "fre" to "French",
        "de" to "German", "deu" to "German", "ger" to "German",
        "it" to "Italian", "ita" to "Italian",
        "pt" to "Portuguese", "por" to "Portuguese",
        "ru" to "Russian", "rus" to "Russian",
        "ar" to "Arabic", "ara" to "Arabic",
        "ta" to "Tamil", "tam" to "Tamil",
        "te" to "Telugu", "tel" to "Telugu",
        "ml" to "Malayalam", "mal" to "Malayalam",
        "ur" to "Urdu", "urd" to "Urdu",
        "tr" to "Turkish", "tur" to "Turkish",
        "id" to "Indonesian", "ind" to "Indonesian",
        "th" to "Thai", "tha" to "Thai",
        "vi" to "Vietnamese", "vie" to "Vietnamese",
    )

    private val imageOrAttachmentCodecs: Set<String> = setOf(
        "mjpeg", "jpeg", "jpg", "png", "apng", "webp", "gif", "bmp", "tiff", "tif",
        "ico", "svg", "heic", "heif", "avif", "j2k", "jpeg2000", "ppm", "pgm", "pbm",
        "ttf", "otf", "woff", "woff2", "sfnt", "attachment", "bin_data", "unknown_data",
    )

    private val realVideoCodecPrefixes: Set<String> = setOf(
        "h264", "avc", "hevc", "h265", "hev1", "hvc1", "av1", "av01",
        "vp8", "vp9", "mpeg", "mp4v", "wmv", "vc1", "theora", "prores",
        "divx", "xvid", "h263", "flv", "rv", "dv",
    )

    private val imageOrAttachmentExtensions: Set<String> = setOf(
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".tiff", ".tif",
        ".ico", ".svg", ".heic", ".avif", ".ttf", ".otf", ".woff", ".woff2",
    )

    private val attachmentNameTokens: Set<String> = setOf(
        "logo-attachment", "albumart", "cover_art", "cover-art", "folder.jpg", "poster.jpg",
    )

    fun isAttachmentOrImageVideoTrack(
        codec: String?,
        title: String? = null,
        external: Boolean = false,
        albumArt: Boolean = false,
        image: Boolean = false,
        externalFileName: String? = null,
        fps: Float = 0f,
    ): Boolean {
        if (albumArt || image) return true
        val normCodec = codec.orEmpty().trim().lowercase(Locale.US)
        if (normCodec in imageOrAttachmentCodecs ||
            normCodec.startsWith("image/") ||
            normCodec.startsWith("font/") ||
            normCodec.contains("mjpeg") ||
            normCodec.contains("png") ||
            normCodec.contains("jpeg") ||
            normCodec.contains("attachment")
        ) {
            return true
        }
        val names = listOfNotNull(
            title?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() },
            externalFileName?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() },
        )
        if (names.any { name -> imageOrAttachmentExtensions.any { ext -> name.endsWith(ext) } }) {
            return true
        }
        val looksLikeRealVideoCodec = normCodec.isNotEmpty() &&
            realVideoCodecPrefixes.any { normCodec.startsWith(it) }
        if (!looksLikeRealVideoCodec) {
            if (names.any { name -> attachmentNameTokens.any { token -> name.contains(token) } }) {
                return true
            }
            if (external && normCodec.isEmpty() && fps <= 0f) {
                return true
            }
            if (names.any { name -> name.contains("attachment") } && fps <= 1f) {
                return true
            }
        }
        return false
    }

    fun filterSelectableVideoTracks(tracks: List<UnifiedTrackInfo>): List<UnifiedTrackInfo> =
        tracks.filterNot { track ->
            isAttachmentOrImageVideoTrack(
                codec = track.codec,
                title = track.rawTitle ?: track.label,
                external = track.isExternal,
                albumArt = track.isAlbumArt,
                image = track.isImageTrack,
                externalFileName = track.externalFileName,
            )
        }

    fun resolveLanguageDisplayName(langCode: String?): String? {
        val raw = langCode.orEmpty().trim()
        if (raw.isEmpty() || raw.equals("und", ignoreCase = true) || raw.equals("unknown", ignoreCase = true)) {
            return null
        }
        val base = raw.lowercase(Locale.US).substringBefore('-').substringBefore('_')
        languageDisplayNames[base]?.let { return it }
        languageDisplayNames[raw.lowercase(Locale.US)]?.let { return it }
        val fromLocale = runCatching {
            Locale(base).getDisplayLanguage(Locale.ENGLISH)
        }.getOrNull()?.takeIf { it.isNotBlank() && !it.equals(base, ignoreCase = true) }
        return fromLocale?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            ?: raw.uppercase(Locale.US)
    }

    private fun normalizeAudioCodecLabel(codec: String?): String? {
        val raw = codec.orEmpty().trim()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)
        return when {
            lower == "aac" || lower.contains("mp4a") -> "AAC"
            lower == "eac3" || lower == "e-ac-3" || lower == "ec-3" -> "EAC3"
            lower == "ac3" || lower == "ac-3" -> "AC3"
            lower.startsWith("truehd") -> "TrueHD"
            lower.startsWith("dts") -> "DTS"
            lower.startsWith("flac") -> "FLAC"
            lower.startsWith("opus") -> "Opus"
            lower.startsWith("vorbis") -> "Vorbis"
            lower.startsWith("mp3") || lower == "mpeg" -> "MP3"
            lower.startsWith("pcm") -> "PCM"
            else -> raw.uppercase(Locale.US)
        }
    }

    /**
     * Returns `(primary, secondary)` for audio track display:
     * - `primary` is language-first, e.g. `"Hindi • AAC 2ch"`, gracefully handling missing fields.
     * - `secondary` is the raw release/track title only when distinct from `primary`.
     */
    fun formatAudioTrackDisplay(track: UnifiedTrackInfo): Pair<String, String> {
        val langName = resolveLanguageDisplayName(track.language)
        val codecLabel = normalizeAudioCodecLabel(track.codec)
        val channelsLabel = if (track.channelCount > 0) "${track.channelCount}ch" else null
        val techSummary = listOfNotNull(codecLabel, channelsLabel).joinToString(" ")
            .takeIf { it.isNotBlank() }

        val rawCandidate = (track.rawTitle?.takeIf { it.isNotBlank() }
            ?: track.label.takeIf { it.isNotBlank() })?.trim()

        val primary = when {
            langName != null && techSummary != null -> "$langName • $techSummary"
            langName != null -> langName
            techSummary != null -> rawCandidate?.takeIf {
                !it.equals(techSummary, ignoreCase = true) && !it.startsWith("Track ", ignoreCase = true)
            }?.let { "$it • $techSummary" } ?: "Track ${track.index} • $techSummary"
            !rawCandidate.isNullOrBlank() -> rawCandidate
            else -> "Track ${track.index}"
        }

        val secondary = when {
            !track.rawTitle.isNullOrBlank() -> track.rawTitle.trim().takeIf { candidate ->
                !candidate.equals(primary, ignoreCase = true) &&
                    !primary.startsWith("$candidate •", ignoreCase = true)
            }.orEmpty()
            !rawCandidate.isNullOrBlank() &&
                !rawCandidate.equals(primary, ignoreCase = true) &&
                !primary.startsWith("$rawCandidate •", ignoreCase = true) &&
                !looksLikeGeneratedAudioLabel(rawCandidate, langName, codecLabel, channelsLabel) -> rawCandidate
            else -> ""
        }

        return primary to secondary
    }

    private fun looksLikeGeneratedAudioLabel(
        candidate: String,
        langName: String?,
        codecLabel: String?,
        channelsLabel: String?,
    ): Boolean {
        if (!candidate.contains(" • ")) return false
        val tokens = candidate.split(" • ").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val known = buildSet {
            langName?.let { add(it.lowercase(Locale.US)) }
            codecLabel?.let { add(it.lowercase(Locale.US)) }
            channelsLabel?.let { add(it.lowercase(Locale.US)) }
        }
        return tokens.all { it in known || it.startsWith("track ") }
    }

    fun formatVideoQualityLabel(track: UnifiedTrackInfo): String {
        val res = if (track.height > 0) "${track.height}p" else track.label.ifBlank { "Video ${track.index}" }
        val codec = track.codec?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        val bitrate = formatBitrateLabel(track.bitrateBps)
        return listOfNotNull(
            res,
            codec?.takeIf { !res.contains(it, ignoreCase = true) },
            bitrate,
        ).joinToString(" • ")
    }

    fun formatBitrateLabel(bitrateBps: Long): String? {
        if (bitrateBps <= 0L) return null
        return if (bitrateBps >= 1_000_000L) {
            String.format(Locale.US, "%.1f Mbps", bitrateBps / 1_000_000.0)
        } else {
            "${(bitrateBps / 1_000L).coerceAtLeast(1L)} kbps"
        }
    }
}

object AudioDelayPolicy {
    const val MIN_MS: Long = -10_000L
    const val MAX_MS: Long = 10_000L
    const val STEP_MS: Long = 250L

    fun clamp(delayMs: Long): Long = delayMs.coerceIn(MIN_MS, MAX_MS)

    fun step(currentMs: Long, deltaMs: Long): Long = clamp(currentMs + deltaMs)

    fun reset(): Long = 0L

    fun formatMs(delayMs: Long): String = when {
        delayMs > 0L -> "+$delayMs ms"
        delayMs < 0L -> "$delayMs ms"
        else -> "0 ms"
    }
}

/**
 * Pure, unit-testable user-facing error mapping.
 * Never leaks local file paths, URIs, query strings, or personal data.
 */
data class FriendlyPlaybackError(
    val title: String,
    val detail: String,
    val isRetryableDecoderError: Boolean = false,
)

object CinetraErrorMapper {
    fun shouldRetryInSoftwareDecode(
        logPrefix: String,
        logText: String,
        currentDecoderPreference: DecoderPreference,
        alreadyRetriedInSoftware: Boolean,
    ): Boolean {
        if (alreadyRetriedInSoftware || currentDecoderPreference == DecoderPreference.SOFTWARE) {
            return false
        }
        val p = logPrefix.lowercase(Locale.US)
        val t = logText.lowercase(Locale.US)
        val isHwdecSource = p.contains("hwdec") || p.contains("mediacodec") || p.contains("vd") || p.contains("ffmpeg/video")
        if (!isHwdecSource) return false
        return t.contains("failed to initialize decoder") ||
            t.contains("mediacodec") && (t.contains("fail") || t.contains("error") || t.contains("unsupported")) ||
            t.contains("hardware decoding failed") ||
            t.contains("cannot configure codec") ||
            t.contains("error decoding") && t.contains("mediacodec")
    }

    fun map(
        errorCode: Int,
        rawMessage: String?,
        inspection: MediaFormatInspection? = null,
        isLocalOffline: Boolean = true,
        decoderFallbackAttempted: Boolean = false,
    ): FriendlyPlaybackError {
        val msg = sanitizeMessage(rawMessage)
        val lower = msg.lowercase(Locale.US)
        val formatInfo = formatContextLine(inspection)

        val (title, reason) = when {
            lower.contains("could not open") || lower.contains("loading failed") || lower.contains("no such file") || lower.contains("not found") -> {
                if (isLocalOffline) {
                    "File unavailable" to "This media file could not be opened. It may have been moved, deleted, or storage access expired."
                } else {
                    "Stream unavailable" to "This media link could not be opened or is no longer reachable."
                }
            }
            lower.contains("permission") || lower.contains("denied") -> {
                "Access denied" to "Cinetra Player does not have permission to read this file. Re-select it from your device library."
            }
            lower.contains("timeout") || lower.contains("timed out") -> {
                "Connection timed out" to "The media server took too long to respond. Check your connection and try again."
            }
            lower.contains("network") || lower.contains("resolve host") || lower.contains("connection") || lower.contains("http error") || lower.contains("403") || lower.contains("404") -> {
                "Unable to stream media" to "The server rejected or interrupted the stream. Check your network connection or try again later."
            }
            lower.contains("drm") || lower.contains("encrypted") -> {
                "Protected media" to "This file appears to be DRM-protected or encrypted and cannot be played."
            }
            lower.contains("unrecognized") || lower.contains("unknown format") || lower.contains("invalid data") || lower.contains("corrupt") || lower.contains("truncated") -> {
                "Corrupt or unsupported file" to "The container or stream data appears incomplete, damaged, or uses an unsupported format."
            }
            lower.contains("codec") || lower.contains("decoder") -> {
                val note = if (decoderFallbackAttempted) {
                    "Both hardware and software decoding inside Cinetra Player failed for this stream."
                } else {
                    "This video or audio codec could not be decoded on this device."
                }
                "Decoder error" to note
            }
            else -> {
                val fallback = if (decoderFallbackAttempted) {
                    "Playback could not continue after switching to software decoding."
                } else {
                    "Cinetra Player could not play this media item."
                }
                "Playback error" to fallback
            }
        }

        val detail = buildString {
            append(reason)
            if (formatInfo.isNotBlank()) {
                append("\n\n")
                append(formatInfo)
            }
            if (inspection?.hasHdrMetadata == true) {
                append("\nNote: HDR/10-bit content may be limited by device GPU drivers.")
            }
            if (errorCode < 0 && lower.isNotBlank() && !containsPathLikeText(msg)) {
                append("\nDetails: ")
                append(msg.take(140))
            }
        }.trim()

        return FriendlyPlaybackError(
            title = title,
            detail = detail,
            isRetryableDecoderError = lower.contains("decoder") || lower.contains("codec"),
        )
    }

    private fun formatContextLine(inspection: MediaFormatInspection?): String {
        if (inspection == null) return ""
        val summary = inspection.capabilitySummary.ifBlank { inspection.containerLabel }
        return if (summary.isNotBlank() && !summary.equals("Unknown", ignoreCase = true)) {
            "Detected format: $summary"
        } else {
            ""
        }
    }

    private fun sanitizeMessage(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        // Strip file/content URIs and Unix filesystem paths so personal info never reaches UI
        return trimmed
            .replace(Regex("(content|file|https?)://\\S+"), "[media]")
            .replace(Regex("(/storage/|/sdcard/|/data/|/mnt/)\\S+"), "[file]")
            .replace(Regex("fdclose://\\d+"), "[file]")
            .trim()
    }

    private fun containsPathLikeText(text: String): Boolean =
        text.contains("/storage/", ignoreCase = true) ||
            text.contains("/sdcard/", ignoreCase = true) ||
            text.contains("/data/", ignoreCase = true) ||
            text.contains("content://", ignoreCase = true) ||
            text.contains("file://", ignoreCase = true)
}

object MediaCapabilityInspector {

    private const val HEADER_SNIFF_BYTES = 8192

    fun inspect(context: Context, uri: Uri, knownMimeType: String? = null): MediaFormatInspection {
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        if (scheme == "http" || scheme == "https") {
            val identity = MediaFormatCatalog.identifyContainer(
                headBytes = null,
                mimeType = knownMimeType,
                fileNameOrUrl = uri.toString(),
            )
            return MediaFormatInspection(
                uriString = uri.toString(),
                containerLabel = identity.label,
                containerExtension = identity.extension,
                detectedMimeType = identity.mimeType,
                isUnknownOrMisnamed = identity.isUnknown || identity.isMisnamed,
                capabilitySummary = "Network stream (${identity.label})",
            )
        }

        val headerBytes = readHeaderBytes(context, uri)
        val resolverMime = knownMimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val containerId = MediaFormatCatalog.identifyContainer(
            headBytes = headerBytes,
            mimeType = resolverMime,
            fileNameOrUrl = uri.toString(),
        )

        val extractor = MediaExtractor()
        val videoTracks = mutableListOf<TrackCodecInfo>()
        val audioTracks = mutableListOf<TrackCodecInfo>()
        val subtitleMimes = mutableListOf<String>()
        var textCount = 0
        var width = 0
        var height = 0
        var durationMs = 0L
        var hasHdr = false

        try {
            if (scheme == "file") {
                val path = uri.path
                if (!path.isNullOrBlank() && File(path).exists()) {
                    extractor.setDataSource(path)
                } else {
                    extractor.setDataSource(context, uri, null)
                }
            } else {
                extractor.setDataSource(context, uri, null)
            }

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.US)
                val lang = runCatching { fmt.getString(MediaFormat.KEY_LANGUAGE) }.getOrNull()
                when {
                    mime.startsWith("video/") -> {
                        val w = fmt.getIntOrDefault(MediaFormat.KEY_WIDTH, 0)
                        val h = fmt.getIntOrDefault(MediaFormat.KEY_HEIGHT, 0)
                        val fps = runCatching {
                            if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                                fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                            } else 0f
                        }.getOrDefault(0f)
                        val durUs = fmt.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
                        if (durUs > 0L && durationMs == 0L) durationMs = durUs / 1000L
                        val profile = fmt.getIntOrDefault(MediaFormat.KEY_PROFILE, -1)
                        val colorTransfer = fmt.getIntOrDefault(MediaFormat.KEY_COLOR_TRANSFER, -1)
                        if (colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                            colorTransfer == MediaFormat.COLOR_TRANSFER_HLG
                        ) {
                            hasHdr = true
                        }
                        val profileLabel = mapVideoProfileLabel(mime, profile, colorTransfer)
                        if (profileLabel.contains("10-bit") || profileLabel.contains("HDR") || profileLabel.contains("Dolby")) {
                            hasHdr = true
                        }
                        if (width == 0 && height == 0) {
                            width = w
                            height = h
                        }
                        videoTracks += TrackCodecInfo(
                            mimeType = mime,
                            codecTag = friendlyCodecName(mime),
                            profileLabel = profileLabel,
                            width = w,
                            height = h,
                            frameRate = fps,
                            language = lang,
                        )
                    }

                    mime.startsWith("audio/") -> {
                        val ch = fmt.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 0)
                        val sr = fmt.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 0)
                        val durUs = fmt.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
                        if (durUs > 0L && durationMs == 0L) durationMs = durUs / 1000L
                        audioTracks += TrackCodecInfo(
                            mimeType = mime,
                            codecTag = friendlyCodecName(mime),
                            channelCount = ch,
                            sampleRate = sr,
                            language = lang,
                        )
                    }

                    mime.startsWith("text/") || mime.startsWith("application/") || mime.startsWith("subtitle/") -> {
                        textCount++
                        subtitleMimes += mime
                    }
                }
            }
        } catch (_: Throwable) {
            // Android MediaExtractor does not demux all containers (AVI, WMV, RMVB, VOB, MXF, DV, etc.).
            // Magic-byte sniffing above preserves container identity; libmpv/FFmpeg probes full metadata directly.
        } finally {
            runCatching { extractor.release() }
        }

        val retriever = MediaMetadataRetriever()
        try {
            if (scheme == "file" && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            if (width <= 0) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            }
            if (height <= 0) {
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            }
            if (durationMs <= 0L) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }

        val container = containerId.label
        val primaryVideo = videoTracks.firstOrNull()
        val primaryMime = primaryVideo?.mimeType.orEmpty()
        val profileLabel = primaryVideo?.profileLabel.orEmpty()

        val summary = buildString {
            append(container)
            if (containerId.isMisnamed) append(" (sniffed)")
            if (primaryVideo != null) {
                append(" • ${primaryVideo.codecTag}")
                if (primaryVideo.profileLabel.isNotBlank()) append(" (${primaryVideo.profileLabel})")
            }
            if (width > 0 && height > 0) append(" • ${width}x${height}")
            if (audioTracks.isNotEmpty()) {
                append(" • Audio: ${audioTracks.joinToString("/") { it.codecTag }}")
            }
            if (textCount > 0) {
                append(" • $textCount sub")
            }
        }

        return MediaFormatInspection(
            uriString = uri.toString(),
            containerLabel = container,
            containerExtension = containerId.extension,
            detectedMimeType = containerId.mimeType,
            isUnknownOrMisnamed = containerId.isUnknown || containerId.isMisnamed,
            primaryVideoMime = primaryMime,
            videoProfileLabel = profileLabel,
            hasHdrMetadata = hasHdr,
            width = width,
            height = height,
            durationMs = durationMs,
            videoTracks = videoTracks,
            audioTracks = audioTracks,
            embeddedTextTrackCount = textCount,
            embeddedSubtitleMimes = subtitleMimes,
            capabilitySummary = summary,
        )
    }

    private fun readHeaderBytes(context: Context, uri: Uri): ByteArray {
        val buffer = ByteArray(HEADER_SNIFF_BYTES)
        val count = runCatching {
            if (uri.scheme.equals("file", true) && !uri.path.isNullOrBlank()) {
                FileInputStream(File(uri.path!!)).use { it.read(buffer) }
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.read(buffer) } ?: 0
            }
        }.getOrDefault(0).coerceAtLeast(0)
        return if (count == buffer.size) buffer else buffer.copyOf(count)
    }

    private fun friendlyCodecName(mime: String): String = when (mime.lowercase(Locale.US)) {
        "video/hevc" -> "HEVC (H.265)"
        "video/avc" -> "AVC (H.264)"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/mp4v-es" -> "MPEG-4"
        "video/mpeg2" -> "MPEG-2"
        "video/mpeg" -> "MPEG-1/2"
        "video/x-ms-wmv" -> "WMV"
        "video/x-ms-vc1", "video/wvc1" -> "VC-1"
        "video/x-theora" -> "Theora"
        "video/x-divx" -> "DivX"
        "video/x-xvid" -> "Xvid"
        "video/dolby-vision" -> "Dolby Vision"
        "video/3gpp" -> "H.263"
        "video/mjpeg", "video/x-motion-jpeg" -> "MJPEG"
        "video/prores" -> "ProRes"
        "video/x-dv", "video/dv" -> "DV"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/ac3" -> "AC-3"
        "audio/eac3", "audio/eac3-joc" -> "E-AC-3"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/alac" -> "ALAC"
        "audio/raw", "audio/pcm" -> "PCM"
        "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
        "audio/true-hd" -> "TrueHD"
        "audio/x-ms-wma" -> "WMA"
        "audio/3gpp", "audio/amr-wb" -> "AMR"
        else -> mime.substringAfter('/').uppercase(Locale.US)
    }

    private fun mapVideoProfileLabel(mime: String, profile: Int, colorTransfer: Int): String {
        val hdrSuffix = when (colorTransfer) {
            MediaFormat.COLOR_TRANSFER_ST2084 -> " HDR10"
            MediaFormat.COLOR_TRANSFER_HLG -> " HLG"
            else -> ""
        }
        if (mime == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION) return "Dolby Vision"
        if (profile < 0) return hdrSuffix.trim()
        val base = when (mime) {
            MediaFormat.MIMETYPE_VIDEO_HEVC -> when (profile) {
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain -> "Main 8-bit"
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 -> "Main10 10-bit"
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 -> "Main10 HDR10"
                MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus -> "Main10 HDR10+"
                else -> "Profile $profile"
            }

            MediaFormat.MIMETYPE_VIDEO_AVC -> when (profile) {
                MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline -> "Baseline"
                MediaCodecInfo.CodecProfileLevel.AVCProfileMain -> "Main"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh -> "High"
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10 -> "High10"
                else -> "Profile $profile"
            }

            MediaFormat.MIMETYPE_VIDEO_AV1 -> when (profile) {
                MediaCodecInfo.CodecProfileLevel.AV1ProfileMain8 -> "Main 8-bit"
                MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 -> "Main 10-bit"
                MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 -> "Main10 HDR10"
                MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus -> "Main10 HDR10+"
                else -> "Profile $profile"
            }

            MediaFormat.MIMETYPE_VIDEO_VP9 -> when (profile) {
                MediaCodecInfo.CodecProfileLevel.VP9Profile0 -> "Profile 0 (8-bit)"
                MediaCodecInfo.CodecProfileLevel.VP9Profile2 -> "Profile 2 (10-bit)"
                MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR -> "Profile 2 HDR10"
                MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR10Plus -> "Profile 2 HDR10+"
                else -> "Profile $profile"
            }

            else -> "Profile $profile"
        }
        return if (hdrSuffix.isNotBlank() && !base.contains("HDR") && !base.contains("HLG")) {
            "$base$hdrSuffix"
        } else {
            base
        }
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
        runCatching { if (containsKey(key)) getInteger(key) else default }.getOrDefault(default)

    private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
        runCatching { if (containsKey(key)) getLong(key) else default }.getOrDefault(default)
}
