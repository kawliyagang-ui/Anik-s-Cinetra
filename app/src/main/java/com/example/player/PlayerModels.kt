package com.example.player

import android.net.Uri
import android.os.Environment

enum class PlaybackEnginePreference(val label: String, val subtitle: String) {
    AUTO("Auto", "Smart selection with automatic Media3 ↔ LibVLC fallback"),
    MEDIA3_EXOPLAYER("Media3", "Android hardware-accelerated ExoPlayer engine"),
    LIBVLC("LibVLC", "Universal engine with broad codec & subtitle support"),
}

enum class PlaybackEngineType(val displayName: String) {
    MEDIA3_EXOPLAYER("Media3 ExoPlayer"),
    LIBVLC("LibVLC"),
}

enum class FallbackReason(val userSummary: String) {
    NONE(""),
    DECODER_INIT_ERROR("decoder initialization failed"),
    UNSUPPORTED_FORMAT("unsupported container, codec, or track"),
    AUDIO_ONLY_WITH_VIDEO("no video frame rendered while audio played"),
    NO_FIRST_FRAME_TIMEOUT("no first video frame within timeout"),
    FATAL_BUFFERING("repeated buffering stall"),
    ENGINE_ERROR("playback engine error"),
}

enum class DecoderPreference(val label: String) {
    AUTOMATIC("Automatic"),
    HARDWARE("Hardware decoding"),
    SOFTWARE("Software decoding"),
}

enum class VideoScaleMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom"),
    FILL("Fill"),
    STRETCH("Stretch"),
}

enum class ScreenOrientationPref(val label: String) {
    AUTO_SENSOR("Auto Rotate"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
}

data class PlayerSettingsState(
    val enginePreference: PlaybackEnginePreference = PlaybackEnginePreference.AUTO,
    val decoderPreference: DecoderPreference = DecoderPreference.AUTOMATIC,
    val defaultPlaybackSpeed: Float = 1.0f,
    val longPressSpeed: Float = 2.0f,
    val resumePlayback: Boolean = true,
    val autoFullscreen: Boolean = true,
    val orientationPreference: ScreenOrientationPref = ScreenOrientationPref.AUTO_SENSOR,
    val subtitleSizeSp: Float = 18f,
    val subtitleColorArgb: Long = 0xFFFFFFFFL,
    val subtitleBottomFraction: Float = 0.08f,
    val autoDetectSubtitles: Boolean = true,
    val preferredAudioLanguage: String = "eng",
    val safeAudioBoostPercent: Int = 0, // 0..50% safe capped boost
    val autoplayNext: Boolean = true,
) {
    companion object {
        val ALLOWED_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val ALLOWED_LONG_PRESS_SPEEDS = listOf(1.5f, 2.0f, 2.5f, 3.0f)
        val SUBTITLE_COLORS = listOf(
            "White" to 0xFFFFFFFFL,
            "Cinema Yellow" to 0xFFFFD54FL,
            "Cyan" to 0xFF4DD0E1L,
            "Soft Green" to 0xFF81C784L,
        )
    }
}

data class TrackCodecInfo(
    val mimeType: String,
    val codecTag: String = "",
    val profileLabel: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val channelCount: Int = 0,
    val sampleRate: Int = 0,
    val language: String? = null,
)

data class MediaFormatInspection(
    val uriString: String,
    val containerLabel: String = "Unknown",
    val containerExtension: String = "",
    val detectedMimeType: String = "",
    val isUnknownOrMisnamed: Boolean = false,
    val primaryVideoMime: String = "",
    val videoProfileLabel: String = "",
    val hasHdrMetadata: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val videoTracks: List<TrackCodecInfo> = emptyList(),
    val audioTracks: List<TrackCodecInfo> = emptyList(),
    val embeddedTextTrackCount: Int = 0,
    val embeddedSubtitleMimes: List<String> = emptyList(),
    val exoMediaCodecSupported: Boolean = true,
    val exoHardwareSupported: Boolean = true,
    val exoSoftwareSupported: Boolean = false,
    val capabilitySummary: String = "",
    val fallbackAdvisoryReason: String? = null,
)

data class UnifiedTrackInfo(
    val id: String,
    val index: Int,
    val groupIndex: Int = -1,
    val label: String,
    val language: String? = null,
    val codec: String? = null,
    val isSelected: Boolean = false,
    val isExternal: Boolean = false,
)

data class ExternalSubtitleSpec(
    val uri: Uri,
    val label: String,
    val mimeType: String,
)

data class UniversalPlaybackItem(
    val playbackId: String,
    val uri: Uri,
    val title: String,
    val subtitle: String = "",
    val posterUrl: String = "",
    val initialPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLocalOffline: Boolean = true,
    val mediaType: String = "local", // "movie", "episode", "local"
    val contentId: String = "",
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val knownMimeType: String? = null,
    val playlist: List<UniversalPlaybackItem> = emptyList(),
    val externalSubtitles: List<ExternalSubtitleSpec> = emptyList(),
)

data class EngineCapabilities(
    val supportsAudioDelay: Boolean,
    val supportsSubtitleDelay: Boolean,
    val supportsSubtitleStyling: Boolean,
    val supportsHardwareToggle: Boolean,
    val supportsSoftwareDecoding: Boolean,
    val supportsSafeBoost: Boolean,
)

data class UnifiedPlayerUiState(
    val activeEngine: PlaybackEngineType = PlaybackEngineType.MEDIA3_EXOPLAYER,
    val selectedEnginePreference: PlaybackEnginePreference = PlaybackEnginePreference.AUTO,
    val decoderModeLabel: String = "Hardware / Auto",
    val capabilities: EngineCapabilities = EngineCapabilities(
        supportsAudioDelay = false,
        supportsSubtitleDelay = false,
        supportsSubtitleStyling = true,
        supportsHardwareToggle = true,
        supportsSoftwareDecoding = true,
        supportsSafeBoost = true,
    ),
    val isPreparing: Boolean = true,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isSeeking: Boolean = false,
    val isMuted: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val normalSpeed: Float = 1.0f,
    val activeSpeed: Float = 1.0f,
    val isLongPressBoostActive: Boolean = false,
    val audioTracks: List<UnifiedTrackInfo> = emptyList(),
    val subtitleTracks: List<UnifiedTrackInfo> = emptyList(),
    val externalSubtitles: List<ExternalSubtitleSpec> = emptyList(),
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val scaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val audioBoostPercent: Int = 0,
    val inspection: MediaFormatInspection? = null,
    val fallbackBannerMessage: String? = null,
    val seekWarningMessage: String? = null,
    val fatalErrorTitle: String? = null,
    val fatalErrorDetail: String? = null,
    val hasAttemptedAutoFallback: Boolean = false,
    val attemptedEngines: Set<PlaybackEngineType> = emptySet(),
) {
    companion object {
        val DEFAULT_DOWNLOAD_FOLDER_HINT: String
            get() = Environment.DIRECTORY_DOWNLOADS ?: "Download"
    }
}
