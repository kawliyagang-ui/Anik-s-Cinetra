package com.example.player

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.media3.common.PlaybackException
import java.io.File
import java.io.FileInputStream
import java.util.Locale

object CodecFallbackPolicy {

    fun chooseInitialEngine(
        enginePreference: PlaybackEnginePreference,
        decoderPreference: DecoderPreference,
        inspection: MediaFormatInspection?,
    ): PlaybackEngineType {
        return when (enginePreference) {
            PlaybackEnginePreference.MEDIA3_EXOPLAYER -> PlaybackEngineType.MEDIA3_EXOPLAYER
            PlaybackEnginePreference.LIBVLC -> PlaybackEngineType.LIBVLC
            PlaybackEnginePreference.AUTO -> {
                // Requirement 2: Try Media3 ExoPlayer first when device/Media3 can attempt it,
                // switching automatically to LibVLC if Media3 reports decoder/container incompatibility
                // or fails at initialization/rendering. If inspection explicitly proves Media3 has no
                // decoder at all (e.g. DTS audio, AVI container, or unsupported HEVC Main10 profile),
                // we still either try Media3 once if borderline or start with Media3 -> fallback seamlessly,
                // except when container/codec is strictly unsupported in MediaCodec (e.g. AVI/MPEG2 without SW codec).
                if (decoderPreference == DecoderPreference.SOFTWARE &&
                    inspection != null &&
                    !inspection.exoSoftwareSupported
                ) {
                    PlaybackEngineType.LIBVLC
                } else if (inspection != null && !inspection.exoMediaCodecSupported && inspection.fallbackAdvisoryReason != null) {
                    PlaybackEngineType.LIBVLC
                } else {
                    PlaybackEngineType.MEDIA3_EXOPLAYER
                }
            }
        }
    }

    fun shouldFallbackToLibVlc(
        enginePreference: PlaybackEnginePreference,
        currentEngine: PlaybackEngineType,
        hasAttemptedAutoFallback: Boolean,
        errorCode: Int,
        errorMessage: String?,
    ): Boolean {
        if (enginePreference != PlaybackEnginePreference.AUTO) return false
        if (currentEngine != PlaybackEngineType.MEDIA3_EXOPLAYER) return false
        if (hasAttemptedAutoFallback) return false

        return when (errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_UNSPECIFIED -> true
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
                    msg.contains("unsupported")
            }
        }
    }
}

object MediaCapabilityInspector {

    fun inspect(context: Context, uri: Uri): MediaFormatInspection {
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        if (scheme == "http" || scheme == "https") {
            val container = detectContainerFromUri(context, uri)
            return MediaFormatInspection(
                uriString = uri.toString(),
                containerLabel = container,
                capabilitySummary = "Adaptive / Network stream ($container)",
                exoMediaCodecSupported = true,
                exoHardwareSupported = true,
                exoSoftwareSupported = true,
            )
        }

        val extractor = MediaExtractor()
        val videoTracks = mutableListOf<TrackCodecInfo>()
        val audioTracks = mutableListOf<TrackCodecInfo>()
        var textCount = 0
        var primaryVideoFormat: MediaFormat? = null
        var width = 0
        var height = 0
        var durationMs = 0L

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
                        val profileLabel = mapVideoProfileLabel(mime, profile)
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

                    mime.startsWith("text/") || mime.startsWith("application/") -> {
                        textCount++
                    }
                }
            }
        } catch (_: Throwable) {
            // MediaExtractor does not demux some containers (e.g. AVI / certain TS / VOB streams);
            // fall back cleanly to container sniffing + MediaMetadataRetriever, recommending LibVLC if needed.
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

        val container = detectContainerByHeaderOrUri(context, uri)
        val primaryVideo = videoTracks.firstOrNull()
        val primaryMime = primaryVideo?.mimeType.orEmpty()
        val profileLabel = primaryVideo?.profileLabel.orEmpty()

        val videoCaps = if (primaryMime.isNotBlank()) {
            evaluateCodecSupport(primaryMime, primaryVideoFormat)
        } else {
            CodecSupportStatus(hardware = false, software = false, detail = "Container not indexed by Android MediaExtractor")
        }

        val audioNeedsLibVlc = audioTracks.any { track ->
            val m = track.mimeType
            m.contains("dts") || m.contains("ac3") || m.contains("eac3") || !evaluateCodecSupport(m, null).anySupported
        }

        val exoSupported = videoCaps.anySupported && !audioNeedsLibVlc &&
            container !in setOf("AVI", "MPEG-TS/VOB")

        val advisoryReason = when {
            primaryMime.isBlank() && container in setOf("AVI", "MKV", "TS", "MOV") ->
                "$container container requires LibVLC demuxer"
            !videoCaps.anySupported && primaryMime.isNotBlank() ->
                "No MediaCodec decoder found for ${friendlyCodecName(primaryMime)} ($profileLabel)"
            audioNeedsLibVlc ->
                "Audio codec requires LibVLC software decoder"
            else -> null
        }

        val summary = buildString {
            append(container)
            if (primaryVideo != null) {
                append(" • ${primaryVideo.codecTag}")
                if (primaryVideo.profileLabel.isNotBlank()) append(" (${primaryVideo.profileLabel})")
            }
            if (width > 0 && height > 0) append(" • ${width}x${height}")
            if (audioTracks.isNotEmpty()) {
                append(" • Audio: ${audioTracks.joinToString("/") { it.codecTag }}")
            }
        }

        return MediaFormatInspection(
            uriString = uri.toString(),
            containerLabel = container,
            primaryVideoMime = primaryMime,
            videoProfileLabel = profileLabel,
            width = width,
            height = height,
            durationMs = durationMs,
            videoTracks = videoTracks,
            audioTracks = audioTracks,
            embeddedTextTrackCount = textCount,
            exoMediaCodecSupported = exoSupported,
            exoHardwareSupported = videoCaps.hardware,
            exoSoftwareSupported = videoCaps.software,
            capabilitySummary = summary,
            fallbackAdvisoryReason = advisoryReason,
        )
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
                    // Some devices return false strictly on missing optional keys; fall back to profile check below.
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

    private fun detectContainerByHeaderOrUri(context: Context, uri: Uri): String {
        val header = ByteArray(16)
        val readCount = runCatching {
            if (uri.scheme.equals("file", true) && !uri.path.isNullOrBlank()) {
                FileInputStream(File(uri.path!!)).use { it.read(header) }
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
            }
        }.getOrDefault(0)

        if (readCount >= 12) {
            // MP4 / MOV / M4V / 3GP: "ftyp" at offset 4
            if (header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
            ) {
                val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
                return when {
                    brand.startsWith("qt") -> "MOV"
                    brand.startsWith("m4v") -> "M4V"
                    brand.startsWith("3g") -> "3GP"
                    else -> "MP4"
                }
            }
            // EBML header -> MKV / WebM
            if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
                header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
            ) {
                val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString()).lowercase(Locale.US)
                return if (ext == "webm") "WebM" else "MKV"
            }
            // RIFF .... AVI
            if (header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[8] == 'A'.code.toByte() && header[9] == 'V'.code.toByte() &&
                header[10] == 'I'.code.toByte()
            ) {
                return "AVI"
            }
            // MPEG-TS sync byte 0x47
            if (header[0] == 0x47.toByte()) {
                return "TS"
            }
        }
        return detectContainerFromUri(context, uri)
    }

    private fun detectContainerFromUri(context: Context, uri: Uri): String {
        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase(Locale.US)
        if (resolverMime.contains("matroska")) return "MKV"
        if (resolverMime.contains("webm")) return "WebM"
        if (resolverMime.contains("quicktime")) return "MOV"
        if (resolverMime.contains("msvideo") || resolverMime.contains("avi")) return "AVI"
        if (resolverMime.contains("mp2t")) return "TS"
        if (resolverMime.contains("3gpp")) return "3GP"
        if (resolverMime.contains("mp4")) return "MP4"

        val lower = uri.toString().lowercase(Locale.US)
        return when {
            ".mkv" in lower -> "MKV"
            ".webm" in lower -> "WebM"
            ".avi" in lower -> "AVI"
            ".mov" in lower -> "MOV"
            ".m4v" in lower -> "M4V"
            ".3gp" in lower -> "3GP"
            ".ts" in lower -> "TS"
            ".m3u8" in lower -> "HLS"
            ".mpd" in lower -> "DASH"
            else -> "MP4"
        }
    }

    private fun friendlyCodecName(mime: String): String = when (mime.lowercase(Locale.US)) {
        "video/hevc" -> "HEVC (H.265)"
        "video/avc" -> "AVC (H.264)"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/mp4v-es" -> "MPEG-4"
        "video/mpeg2" -> "MPEG-2"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/ac3" -> "AC3"
        "audio/eac3", "audio/eac3-joc" -> "E-AC3"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
        else -> mime.substringAfter('/')
            .uppercase(Locale.US)
    }

    private fun mapVideoProfileLabel(mime: String, profile: Int): String {
        if (profile < 0) return ""
        return when (mime) {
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

            else -> "Profile $profile"
        }
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
        runCatching { if (containsKey(key)) getInteger(key) else default }.getOrDefault(default)

    private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
        runCatching { if (containsKey(key)) getLong(key) else default }.getOrDefault(default)
}
