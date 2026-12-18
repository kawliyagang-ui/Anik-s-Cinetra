package com.example.player

import android.net.Uri
import android.os.Environment

/**
 * Explicit playback lifecycle states for the single Cinetra Player core (libmpv/FFmpeg).
 */
enum class CinetraPlaybackState {
    IDLE,
    LOADING,
    BUFFERING,
    PLAYING,
    PAUSED,
    SEEKING,
    ERROR,
    ENDED,
}

enum class DecoderPreference(val label: String) {
    AUTOMATIC("Auto (HW → SW)"),
    HARDWARE("Hardware"),
    SOFTWARE("Software"),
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

enum class DefaultQualityOption(val key: String, val label: String, val targetHeight: Int?) {
    AUTO("auto", "Auto", null),
    P1080("1080p", "1080p", 1080),
    P720("720p", "720p", 720),
    P480("480p", "480p", 480);

    companion object {
        fun fromKey(key: String?): DefaultQualityOption =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) } ?: AUTO
    }
}

data class PlayerSettingsState(
    val decoderPreference: DecoderPreference = DecoderPreference.AUTOMATIC,
    val defaultPlaybackSpeed: Float = 1.0f,
    val longPressSpeed: Float = 2.0f,
    val resumePlayback: Boolean = true,
    val autoFullscreen: Boolean = true,
    val orientationPreference: ScreenOrientationPref = ScreenOrientationPref.AUTO_SENSOR,
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings.DEFAULT,
    val autoDetectSubtitles: Boolean = true,
    val subtitlesDefaultEnabled: Boolean = false,
    val preferredAudioLanguage: String = "eng",
    val safeAudioBoostPercent: Int = 0, // 0..50% safe capped boost
    val autoplayNext: Boolean = true,
    val autoplayOnOpen: Boolean = true,
    val pipEnabled: Boolean = true,
    val backgroundPlayEnabled: Boolean = false,
    val miniPlayerEnabled: Boolean = false,
    val defaultQuality: DefaultQualityOption = DefaultQualityOption.AUTO,
    val skipStepSeconds: Int = 10,
    val defaultAudioSyncMs: Long = 0L,
    val showTimeLeft: Boolean = false,
    val rotationLockEnabled: Boolean = false,
    val gestureBrightnessEnabled: Boolean = true,
    val gestureVolumeEnabled: Boolean = true,
    val gestureSwipeSeekEnabled: Boolean = true,
    val gestureDoubleTapSkipEnabled: Boolean = true,
    val gestureHoldSpeedEnabled: Boolean = true,
    val gesturePinchZoomEnabled: Boolean = true,
    val defaultScaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val dataSaverEnabled: Boolean = true,
) {
    companion object {
        val ALLOWED_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val ALLOWED_LONG_PRESS_SPEEDS = listOf(1.5f, 2.0f, 2.5f, 3.0f)
        val ALLOWED_SKIP_STEPS = listOf(5, 10, 15, 30)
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
    val capabilitySummary: String = "",
)

data class UnifiedTrackInfo(
    val id: String,
    val index: Int,
    val label: String,
    val language: String? = null,
    val codec: String? = null,
    val isSelected: Boolean = false,
    val isExternal: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val channelCount: Int = 0,
    val bitrateBps: Long = 0L,
    val isAlbumArt: Boolean = false,
    val isImageTrack: Boolean = false,
    val externalFileName: String? = null,
    val rawTitle: String? = null,
) {
    val isImageSubtitle: Boolean
        get() = CinetraSubtitleMapper.isImageSubtitleCodec(codec) ||
            CinetraSubtitleMapper.isImageSubtitleCodec(label)

    val isAssSubtitle: Boolean
        get() = CinetraSubtitleMapper.isAssSubtitleCodec(codec) ||
            CinetraSubtitleMapper.isAssSubtitleCodec(label)
}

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
    val httpHeaders: Map<String, String> = emptyMap(),
    val playlist: List<UniversalPlaybackItem> = emptyList(),
    val externalSubtitles: List<ExternalSubtitleSpec> = emptyList(),
    val serverOptions: List<com.cinetra.shared.model.PlaybackServerOption> = emptyList(),
    val activeServerIndex: Int = 0,
)

data class CinetraPlayerUiState(
    val playbackState: CinetraPlaybackState = CinetraPlaybackState.IDLE,
    val decoderPreference: DecoderPreference = DecoderPreference.AUTOMATIC,
    val activeHwdecLabel: String = "Auto",
    val isUsingSoftwareFallback: Boolean = false,
    val isPreparing: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isSeeking: Boolean = false,
    val isMuted: Boolean = false,
    val currentPositionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodecLabel: String = "",
    val videoFps: Float = 0f,
    val audioCodecLabel: String = "",
    val audioChannelCount: Int = 0,
    val audioSampleRate: Int = 0,
    val normalSpeed: Float = 1.0f,
    val activeSpeed: Float = 1.0f,
    val isLongPressBoostActive: Boolean = false,
    val videoTracks: List<UnifiedTrackInfo> = emptyList(),
    val audioTracks: List<UnifiedTrackInfo> = emptyList(),
    val subtitleTracks: List<UnifiedTrackInfo> = emptyList(),
    val externalSubtitles: List<ExternalSubtitleSpec> = emptyList(),
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val scaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val audioBoostPercent: Int = 0,
    val inspection: MediaFormatInspection? = null,
    val infoBannerMessage: String? = null,
    val seekWarningMessage: String? = null,
    val fatalErrorTitle: String? = null,
    val fatalErrorDetail: String? = null,
    val serverOptions: List<com.cinetra.shared.model.PlaybackServerOption> = emptyList(),
    val activeServerIndex: Int = 0,
    val isDataSaverActive: Boolean = false,
    val isMeteredConnection: Boolean = false,
) {
    val activeSubtitleTrack: UnifiedTrackInfo?
        get() = subtitleTracks.firstOrNull { it.isSelected }

    val activeSubtitleIsImage: Boolean
        get() = activeSubtitleTrack?.isImageSubtitle == true

    val activeSubtitleIsAss: Boolean
        get() = activeSubtitleTrack?.isAssSubtitle == true

    companion object {
        val DEFAULT_DOWNLOAD_FOLDER_HINT: String
            get() = Environment.DIRECTORY_DOWNLOADS ?: "Download"
    }
}
