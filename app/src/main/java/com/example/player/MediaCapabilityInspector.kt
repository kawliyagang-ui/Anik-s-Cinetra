package com.example.player

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.PlaybackException
import java.io.File
import java.io.FileInputStream
import java.util.Locale

/**
 * Pure, unit-testable engine routing and bidirectional fallback policy for Auto / Media3 / LibVLC.
 */
object CodecFallbackPolicy {

    /**
     * Chooses the initial engine for playback:
     * - Manual MEDIA3_EXOPLAYER / LIBVLC preference is always honored.
     * - AUTO mode honors a remembered per-file successful engine first.
     * - Otherwise selects LibVLC first for MKV/AVI/WMV/ASF/FLV/TS/M2TS/RM/RMVB/VOB/MXF/OGV/DV/Unknown,
     *   AC-3/E-AC-3/DTS/TrueHD/WMA/AMR audio, ASS/SSA/PGS/VobSub subtitles, legacy/unusual video codecs,
     *   misnamed containers, or unsupported MediaCodec profiles; Media3 first for hardware-friendly
     *   MP4/M4V/MOV/WebM/3GP/HLS/DASH files.
     */
    fun chooseInitialEngine(
        enginePreference: PlaybackEnginePreference,
        decoderPreference: DecoderPreference,
        inspection: MediaFormatInspection?,
        rememberedEngineForFile: PlaybackEngineType? = null,
        externalSubtitleNames: List<String> = emptyList(),
    ): PlaybackEngineType {
        return when (enginePreference) {
            PlaybackEnginePreference.MEDIA3_EXOPLAYER -> PlaybackEngineType.MEDIA3_EXOPLAYER
            PlaybackEnginePreference.LIBVLC -> PlaybackEngineType.LIBVLC
            PlaybackEnginePreference.AUTO -> {
                if (rememberedEngineForFile != null) {
                    return rememberedEngineForFile
                }
                if (inspection == null) {
                    return PlaybackEngineType.MEDIA3_EXOPLAYER
                }
                if (shouldPreferLibVlcFirst(decoderPreference, inspection, externalSubtitleNames)) {
                    PlaybackEngineType.LIBVLC
                } else {
                    PlaybackEngineType.MEDIA3_EXOPLAYER
                }
            }
        }
    }

    fun shouldPreferLibVlcFirst(
        decoderPreference: DecoderPreference,
        inspection: MediaFormatInspection,
        externalSubtitleNames: List<String> = emptyList(),
    ): Boolean {
        if (decoderPreference == DecoderPreference.SOFTWARE && !inspection.exoSoftwareSupported) {
            return true
        }
        if (inspection.isUnknownOrMisnamed) {
            return true
        }
        if (inspection.containerLabel in MediaFormatCatalog.LIBVLC_FIRST_CONTAINERS) {
            return true
        }
        if (!inspection.exoMediaCodecSupported) {
            return true
        }
        if (inspection.primaryVideoMime.isNotBlank() &&
            MediaFormatCatalog.isLegacyOrUnusualVideoMime(inspection.primaryVideoMime)
        ) {
            return true
        }
        if (inspection.videoProfileLabel.contains("Dolby Vision", ignoreCase = true) &&
            !inspection.exoHardwareSupported
        ) {
            return true
        }
        if (inspection.audioTracks.any { MediaFormatCatalog.isLibVlcFirstAudioMime(it.mimeType) }) {
            return true
        }
        if (inspection.embeddedSubtitleMimes.any { MediaFormatCatalog.isLibVlcFirstSubtitleMime(it) }) {
            return true
        }
        if (externalSubtitleNames.any { MediaFormatCatalog.isLibVlcFirstSubtitleExtension(it) }) {
            return true
        }
        return false
    }

    /**
     * Explains why Auto mode selected LibVLC first, or null when Media3 was chosen first.
     */
    fun autoSelectionReason(
        decoderPreference: DecoderPreference,
        inspection: MediaFormatInspection,
        rememberedEngineForFile: PlaybackEngineType? = null,
        externalSubtitleNames: List<String> = emptyList(),
    ): String? {
        if (rememberedEngineForFile != null) {
            return "Remembered working engine (${rememberedEngineForFile.displayName}) for this file"
        }
        if (!shouldPreferLibVlcFirst(decoderPreference, inspection, externalSubtitleNames)) {
            return null
        }
        return inspection.fallbackAdvisoryReason
            ?: when {
                inspection.isUnknownOrMisnamed ->
                    "Unknown or misnamed container (${inspection.containerLabel}) routed to LibVLC"
                inspection.containerLabel in MediaFormatCatalog.LIBVLC_FIRST_CONTAINERS ->
                    "${inspection.containerLabel} container routed to LibVLC"
                inspection.audioTracks.any { MediaFormatCatalog.isLibVlcFirstAudioMime(it.mimeType) } ->
                    "Audio codec requires LibVLC decoder"
                inspection.embeddedSubtitleMimes.any { MediaFormatCatalog.isLibVlcFirstSubtitleMime(it) } ||
                    externalSubtitleNames.any { MediaFormatCatalog.isLibVlcFirstSubtitleExtension(it) } ->
                    "Styled/bitmap subtitles (ASS/PGS/VobSub) routed to LibVLC"
                inspection.primaryVideoMime.isNotBlank() &&
                    MediaFormatCatalog.isLegacyOrUnusualVideoMime(inspection.primaryVideoMime) ->
                    "Legacy video codec routed to LibVLC"
                !inspection.exoMediaCodecSupported ->
                    "No compatible MediaCodec decoder detected"
                decoderPreference == DecoderPreference.SOFTWARE && !inspection.exoSoftwareSupported ->
                    "Software decoding requested via LibVLC"
                else -> "Universal format support via LibVLC"
            }
    }

    /**
     * Bidirectional single-pass fallback between Media3 and LibVLC in Auto mode.
     * Returns the engine to fall back to, or null if no fallback should occur (prevents retry loops).
     */
    fun resolveFallbackEngine(
        enginePreference: PlaybackEnginePreference,
        currentEngine: PlaybackEngineType,
        attemptedEngines: Set<PlaybackEngineType>,
        reason: FallbackReason = FallbackReason.ENGINE_ERROR,
        errorCode: Int = PlaybackException.ERROR_CODE_UNSPECIFIED,
        errorMessage: String? = null,
    ): PlaybackEngineType? {
        if (enginePreference != PlaybackEnginePreference.AUTO) return null
        if (reason == FallbackReason.NONE) return null

        val candidate = if (currentEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
            PlaybackEngineType.LIBVLC
        } else {
            PlaybackEngineType.MEDIA3_EXOPLAYER
        }
        if (candidate in attemptedEngines) return null

        // Never retry endlessly for pure I/O / permission / missing-file failures.
        if (errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
            errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        ) {
            return null
        }

        if (reason == FallbackReason.AUDIO_ONLY_WITH_VIDEO ||
            reason == FallbackReason.NO_FIRST_FRAME_TIMEOUT ||
            reason == FallbackReason.FATAL_BUFFERING ||
            reason == FallbackReason.DECODER_INIT_ERROR ||
            reason == FallbackReason.UNSUPPORTED_FORMAT
        ) {
            return candidate
        }

        if (currentEngine == PlaybackEngineType.LIBVLC) {
            return candidate
        }

        return if (isMedia3FallbackError(errorCode, errorMessage)) candidate else null
    }

    fun classifyMedia3Error(errorCode: Int, errorMessage: String?): FallbackReason {
        return when {
            errorCode in 4001..4006 -> FallbackReason.DECODER_INIT_ERROR
            errorCode in 3001..3999 -> FallbackReason.UNSUPPORTED_FORMAT
            errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                FallbackReason.UNSUPPORTED_FORMAT
            errorCode in 4007..4999 || errorCode in 7000..7999 -> FallbackReason.DECODER_INIT_ERROR
            errorCode in 5001..5005 -> FallbackReason.ENGINE_ERROR
            else -> {
                val msg = errorMessage.orEmpty().lowercase(Locale.US)
                when {
                    msg.contains("unsupported") || msg.contains("unrecognized") || msg.contains("malformed") ->
                        FallbackReason.UNSUPPORTED_FORMAT
                    msg.contains("decoder") || msg.contains("codec") || msg.contains("renderer") ->
                        FallbackReason.DECODER_INIT_ERROR
                    msg.contains("no first frame") || msg.contains("audio without video") ->
                        FallbackReason.AUDIO_ONLY_WITH_VIDEO
                    msg.contains("buffering") -> FallbackReason.FATAL_BUFFERING
                    else -> FallbackReason.ENGINE_ERROR
                }
            }
        }
    }

    private fun isMedia3FallbackError(errorCode: Int, errorMessage: String?): Boolean {
        return when {
            errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED -> true
            errorCode in 3001..3999 -> true // Parsing container / manifest unsupported or malformed
            errorCode in 4001..4999 -> true // MediaCodec decoder init / query / decode / format unsupported
            errorCode in 5001..5005 -> true // AudioTrack init / write / offload decoder failures
            errorCode in 7000..7999 -> true // Video frame processor init / processing failures
            else -> {
                val msg = errorMessage.orEmpty().lowercase(Locale.US)
                msg.contains("decoder") ||
                    msg.contains("codec") ||
                    msg.contains("format") ||
                    msg.contains("hevc") ||
                    msg.contains("hvc1") ||
                    msg.contains("av1") ||
                    msg.contains("dts") ||
                    msg.contains("ac3") ||
                    msg.contains("eac3") ||
                    msg.contains("truehd") ||
                    msg.contains("wma") ||
                    msg.contains("xvid") ||
                    msg.contains("divx") ||
                    msg.contains("unsupported") ||
                    msg.contains("unrecognized") ||
                    msg.contains("renderer") ||
                    msg.contains("track") ||
                    msg.contains("subtitle")
            }
        }
    }

    /**
     * Kept for backwards compatibility with existing callers/tests.
     */
    fun shouldFallbackToLibVlc(
        enginePreference: PlaybackEnginePreference,
        currentEngine: PlaybackEngineType,
        hasAttemptedAutoFallback: Boolean,
        errorCode: Int,
        errorMessage: String?,
    ): Boolean {
        if (currentEngine != PlaybackEngineType.MEDIA3_EXOPLAYER) return false
        val attempted = if (hasAttemptedAutoFallback) {
            setOf(PlaybackEngineType.MEDIA3_EXOPLAYER, PlaybackEngineType.LIBVLC)
        } else {
            setOf(PlaybackEngineType.MEDIA3_EXOPLAYER)
        }
        return resolveFallbackEngine(
            enginePreference = enginePreference,
            currentEngine = currentEngine,
            attemptedEngines = attempted,
            reason = FallbackReason.ENGINE_ERROR,
            errorCode = errorCode,
            errorMessage = errorMessage,
        ) == PlaybackEngineType.LIBVLC
    }

    /**
     * Formats an honest user-facing error detail when both engines fail to play a file.
     */
    fun buildBothEnginesFailedDetail(
        inspection: MediaFormatInspection?,
        media3Error: String?,
        libVlcError: String?,
    ): String = buildString {
        if (inspection != null) {
            val summary = inspection.capabilitySummary.ifBlank { inspection.containerLabel }
            if (summary.isNotBlank()) {
                append("Detected Format: $summary\n")
            }
            if (inspection.hasHdrMetadata) {
                append("Note: File includes HDR/10-bit metadata; device hardware may limit decoding.\n")
            }
            append("\n")
        }
        media3Error?.takeIf { it.isNotBlank() }?.let { append("Media3 ExoPlayer: $it\n") }
        libVlcError?.takeIf { it.isNotBlank() }?.let { append("LibVLC: $it\n") }
        append("\nIf this file is DRM-protected, corrupted, or uses a codec unsupported on this device, it may not play. You can try the other player or go back.")
    }.trim()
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
                capabilitySummary = "Adaptive / Network stream (${identity.label})",
                exoMediaCodecSupported = true,
                exoHardwareSupported = true,
                exoSoftwareSupported = true,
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
        var primaryVideoFormat: MediaFormat? = null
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
                        if (primaryVideoFormat == null) {
                            primaryVideoFormat = fmt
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
            // MediaExtractor cannot demux some containers (AVI, WMV, RMVB, VOB, MXF, FLV, DV, etc.).
            // Magic-byte sniffing above + MediaMetadataRetriever below preserve enough identity for LibVLC routing.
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

        val videoCaps = if (primaryMime.isNotBlank()) {
            evaluateCodecSupport(primaryMime, primaryVideoFormat)
        } else {
            CodecSupportStatus(
                hardware = false,
                software = false,
                detail = "Container not indexed by Android MediaExtractor",
            )
        }

        val audioNeedsLibVlc = audioTracks.any { track ->
            MediaFormatCatalog.isLibVlcFirstAudioMime(track.mimeType) ||
                !evaluateCodecSupport(track.mimeType, null).anySupported
        }
        val subtitleNeedsLibVlc = subtitleMimes.any { MediaFormatCatalog.isLibVlcFirstSubtitleMime(it) }
        val legacyVideo = primaryMime.isNotBlank() && MediaFormatCatalog.isLegacyOrUnusualVideoMime(primaryMime)

        val exoSupported = videoCaps.anySupported &&
            !audioNeedsLibVlc &&
            !subtitleNeedsLibVlc &&
            !legacyVideo &&
            !containerId.isUnknown &&
            container !in MediaFormatCatalog.LIBVLC_FIRST_CONTAINERS

        val advisoryReason = when {
            containerId.isMisnamed ->
                "Misnamed file sniffed as $container; routed to LibVLC"
            containerId.isUnknown ->
                "Unknown/extensionless container routed to LibVLC"
            container in MediaFormatCatalog.LIBVLC_FIRST_CONTAINERS && primaryMime.isBlank() ->
                "$container container requires LibVLC demuxer"
            container in MediaFormatCatalog.LIBVLC_FIRST_CONTAINERS ->
                "$container container prefers LibVLC"
            !videoCaps.anySupported && primaryMime.isNotBlank() ->
                "No MediaCodec decoder found for ${friendlyCodecName(primaryMime)}" +
                    if (profileLabel.isNotBlank()) " ($profileLabel)" else ""
            legacyVideo ->
                "Legacy video codec (${friendlyCodecName(primaryMime)}) prefers LibVLC"
            audioNeedsLibVlc ->
                "Audio codec (${audioTracks.firstOrNull { MediaFormatCatalog.isLibVlcFirstAudioMime(it.mimeType) }?.codecTag ?: "unsupported"}) prefers LibVLC"
            subtitleNeedsLibVlc ->
                "Embedded ASS/PGS/VobSub subtitles prefer LibVLC"
            else -> null
        }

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
            exoMediaCodecSupported = exoSupported,
            exoHardwareSupported = videoCaps.hardware,
            exoSoftwareSupported = videoCaps.software,
            capabilitySummary = summary,
            fallbackAdvisoryReason = advisoryReason,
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

    private data class CodecSupportStatus(
        val hardware: Boolean,
        val software: Boolean,
        val detail: String = "",
    ) {
        val anySupported: Boolean get() = hardware || software
    }

    private fun evaluateCodecSupport(mime: String, format: MediaFormat?): CodecSupportStatus {
        var hw = false
        var sw = false
        val infos = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrNull().orEmpty()
        for (info in infos) {
            if (info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue

            val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
            val supportsFmt = if (format != null) {
                runCatching { caps.isFormatSupported(format) }.getOrElse {
                    val profile = format.getIntOrDefault(MediaFormat.KEY_PROFILE, -1)
                    profile <= 0 || caps.profileLevels.any { it.profile == profile }
                }
            } else {
                true
            }
            if (!supportsFmt) continue

            val isSw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isSoftwareOnly
            } else {
                val n = info.name.lowercase(Locale.US)
                n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains("sw")
            }
            val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated
            } else {
                !isSw
            }

            if (isHw) hw = true
            if (isSw) sw = true
            if (!isHw && !isSw) hw = true
        }
        return CodecSupportStatus(hardware = hw, software = sw)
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
