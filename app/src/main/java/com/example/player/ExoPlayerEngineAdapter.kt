package com.example.player

import android.content.Context
import android.graphics.Color
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import java.util.Locale
import kotlin.math.abs

interface EngineEventSink {
    fun onPreparing(preparing: Boolean)
    fun onBuffering(buffering: Boolean)
    fun onIsPlayingChanged(isPlaying: Boolean)
    fun onPositionUpdated(positionMs: Long, durationMs: Long)
    fun onVideoSizeChanged(width: Int, height: Int)
    fun onTracksUpdated(audioTracks: List<UnifiedTrackInfo>, subtitleTracks: List<UnifiedTrackInfo>)
    fun onFirstFrameRendered()
    fun onCompleted()
    fun onEngineError(errorCode: Int, message: String)
    fun onSeekabilityChanged(seekable: Boolean) {}
    fun onSeekUnavailable(message: String) {}
}

@OptIn(UnstableApi::class)
class ExoPlayerEngineAdapter(
    private val context: Context,
    private val sink: EngineEventSink,
) {
    private var exoPlayer: ExoPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentPlayerView: PlayerView? = null
    private var lastTracks: Tracks = Tracks.EMPTY
    private var latestScaleMode: VideoScaleMode = VideoScaleMode.FIT
    private var latestSubtitleStyle: PlayerSettingsState = PlayerSettingsState()
    private var isDucked = false
    private var currentBaseGainPercent = 0
    private var pendingSeekMs: Long? = null
    private var hasNotifiedSeekUnavailable = false

    fun prepare(
        item: UniversalPlaybackItem,
        decoderPreference: DecoderPreference,
        startPositionMs: Long,
        initialSpeed: Float,
        settings: PlayerSettingsState,
    ) {
        release()
        latestSubtitleStyle = settings
        val clampedStart = startPositionMs.coerceAtLeast(0L)
        pendingSeekMs = if (clampedStart > 0L) clampedStart else null
        hasNotifiedSeekUnavailable = false
        sink.onPreparing(true)

        val renderersFactory = DefaultRenderersFactory(context).apply {
            setEnableDecoderFallback(true)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            setMediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val defaults = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
                when (decoderPreference) {
                    DecoderPreference.SOFTWARE -> defaults.sortedBy { if (it.softwareOnly) 0 else 1 }
                    DecoderPreference.HARDWARE -> defaults.sortedBy { if (it.hardwareAccelerated) 0 else 1 }
                    DecoderPreference.AUTOMATIC -> defaults
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, false) // Managed centrally by AudioFocusHelper
            .build()
        player.setSeekParameters(SeekParameters.EXACT)

        val subtitleConfigs = item.externalSubtitles.mapIndexed { idx, sub ->
            MediaItem.SubtitleConfiguration.Builder(sub.uri)
                .setMimeType(sub.mimeType)
                .setLabel(sub.label)
                .setId("ext_sub_$idx")
                .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(item.uri)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                sink.onBuffering(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_READY) {
                    sink.onPreparing(false)
                    val dur = player.duration.takeIf { it > 0L } ?: 0L
                    sink.onSeekabilityChanged(player.isCurrentMediaItemSeekable)
                    val target = pendingSeekMs
                    if (target != null) {
                        val clamped = PlaybackProgressPolicy.clampSeekTarget(target, dur)
                        val cur = player.currentPosition.coerceAtLeast(0L)
                        pendingSeekMs = null
                        if (player.isCurrentMediaItemSeekable && abs(cur - clamped) > PlaybackProgressPolicy.SEEK_ARRIVAL_TOLERANCE_MS) {
                            player.seekTo(clamped)
                            sink.onPositionUpdated(clamped, dur)
                        } else if (!player.isCurrentMediaItemSeekable && clamped > PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
                            if (!hasNotifiedSeekUnavailable) {
                                hasNotifiedSeekUnavailable = true
                                sink.onSeekUnavailable("This video file cannot be seeked.")
                            }
                            sink.onPositionUpdated(cur, dur)
                        } else {
                            sink.onPositionUpdated(cur, dur)
                        }
                    } else if (dur > 0L) {
                        sink.onPositionUpdated(player.currentPosition.coerceAtLeast(0L), dur)
                    }
                    sink.onIsPlayingChanged(player.isPlaying)
                } else if (playbackState == Player.STATE_ENDED) {
                    pendingSeekMs = null
                    sink.onBuffering(false)
                    sink.onIsPlayingChanged(false)
                    sink.onCompleted()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                sink.onIsPlayingChanged(isPlaying)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    sink.onVideoSizeChanged(videoSize.width, videoSize.height)
                }
            }

            override fun onRenderedFirstFrame() {
                sink.onFirstFrameRendered()
            }

            override fun onTracksChanged(tracks: Tracks) {
                lastTracks = tracks
                publishTracks(tracks, settings)
                sink.onIsPlayingChanged(player.isPlaying)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachLoudnessEnhancer(audioSessionId)
                setSafeBoost(currentBaseGainPercent)
            }

            override fun onPlayerError(error: PlaybackException) {
                sink.onPreparing(false)
                sink.onEngineError(
                    errorCode = error.errorCode,
                    message = "${error.errorCodeName}: ${error.cause?.localizedMessage ?: error.localizedMessage ?: "ExoPlayer decoder failure"}",
                )
            }
        })

        // Apply preferred language track selection parameters
        val lang = settings.preferredAudioLanguage.takeIf { it.isNotBlank() }
        if (lang != null) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setPreferredAudioLanguage(lang)
                .build()
        }

        player.playbackParameters = PlaybackParameters(initialSpeed.coerceIn(0.25f, 3.0f))
        if (clampedStart > 0L) {
            player.setMediaItem(mediaItem, clampedStart)
        } else {
            player.setMediaItem(mediaItem)
        }
        player.playWhenReady = true
        player.prepare()

        exoPlayer = player
        currentPlayerView?.player = player
        applyPlayerViewConfiguration(currentPlayerView)
    }

    fun attachPlayerView(view: PlayerView) {
        currentPlayerView = view
        view.player = exoPlayer
        applyPlayerViewConfiguration(view)
    }

    fun detachPlayerView(view: PlayerView) {
        if (currentPlayerView === view) {
            view.player = null
            currentPlayerView = null
        }
    }

    fun hasVideoTrack(): Boolean =
        exoPlayer?.currentTracks?.groups?.any { it.type == C.TRACK_TYPE_VIDEO } == true

    private fun applyPlayerViewConfiguration(view: PlayerView?) {
        if (view == null) return
        view.resizeMode = when (latestScaleMode) {
            VideoScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoScaleMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            VideoScaleMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
            VideoScaleMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        view.subtitleView?.let { subView ->
            val fgColor = latestSubtitleStyle.subtitleColorArgb.toInt()
            subView.setStyle(
                CaptionStyleCompat(
                    fgColor,
                    Color.argb(145, 0, 0, 0),
                    Color.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    Color.BLACK,
                    null,
                )
            )
            subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, latestSubtitleStyle.subtitleSizeSp)
            subView.setBottomPaddingFraction(latestSubtitleStyle.subtitleBottomFraction)
        }
    }

    fun updateSubtitleStyle(settings: PlayerSettingsState) {
        latestSubtitleStyle = settings
        applyPlayerViewConfiguration(currentPlayerView)
    }

    fun setScaleMode(mode: VideoScaleMode) {
        latestScaleMode = mode
        applyPlayerViewConfiguration(currentPlayerView)
    }

    fun play() {
        val player = exoPlayer ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
        }
        player.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer
        val dur = player?.duration?.takeIf { it > 0L } ?: 0L
        val clamped = PlaybackProgressPolicy.clampSeekTarget(positionMs, dur)
        if (player == null) {
            pendingSeekMs = clamped
            return
        }
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_BUFFERING && dur <= 0L) {
            pendingSeekMs = clamped
            runCatching { player.seekTo(clamped) }
            return
        }
        if (!player.isCurrentMediaItemSeekable) {
            if (!hasNotifiedSeekUnavailable && clamped > PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
                hasNotifiedSeekUnavailable = true
                sink.onSeekUnavailable("This video file cannot be seeked.")
            }
            return
        }
        pendingSeekMs = null
        player.setSeekParameters(SeekParameters.EXACT)
        player.seekTo(clamped)
    }

    fun isSeekable(): Boolean = exoPlayer?.isCurrentMediaItemSeekable ?: true

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        exoPlayer?.playbackParameters = PlaybackParameters(clamped)
    }

    fun currentPositionMs(): Long {
        val pending = pendingSeekMs
        val player = exoPlayer ?: return pending ?: 0L
        if (pending != null && player.playbackState != Player.STATE_READY) {
            return pending
        }
        return player.currentPosition.coerceAtLeast(0L)
    }

    fun durationMs(): Long = exoPlayer?.duration?.takeIf { it > 0L } ?: 0L

    fun isPlaying(): Boolean = exoPlayer?.isPlaying == true

    fun selectAudioTrack(track: UnifiedTrackInfo) {
        val player = exoPlayer ?: return
        val group = lastTracks.groups.getOrNull(track.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.index))
            .build()
    }

    fun selectSubtitleTrack(track: UnifiedTrackInfo?) {
        val player = exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
        if (track == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            val group = lastTracks.groups.getOrNull(track.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.index))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun addExternalSubtitle(spec: ExternalSubtitleSpec, currentItem: UniversalPlaybackItem) {
        val player = exoPlayer ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying
        val allSubs = (currentItem.externalSubtitles + spec).distinctBy { it.uri.toString() }
        val subtitleConfigs = allSubs.mapIndexed { idx, sub ->
            MediaItem.SubtitleConfiguration.Builder(sub.uri)
                .setMimeType(sub.mimeType)
                .setLabel(sub.label)
                .setId("ext_sub_$idx")
                .setSelectionFlags(if (sub.uri == spec.uri) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
        val rebuilt = MediaItem.Builder()
            .setUri(currentItem.uri)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
        player.setMediaItem(rebuilt, pos)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    fun setDucking(duck: Boolean) {
        isDucked = duck
        exoPlayer?.volume = if (duck) 0.25f else 1.0f
    }

    fun setSafeBoost(percent: Int) {
        currentBaseGainPercent = percent.coerceIn(0, 50)
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            if (currentBaseGainPercent <= 0) {
                enhancer.enabled = false
            } else {
                // Safe cap: max +800 millibels (+8 dB) to stay safely inside hardware output limits
                val gainMb = (currentBaseGainPercent / 50f * 800f).toInt().coerceIn(0, 800)
                enhancer.setTargetGain(gainMb)
                enhancer.enabled = true
            }
        }
    }

    private fun attachLoudnessEnhancer(sessionId: Int) {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId > 0) {
            loudnessEnhancer = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        }
    }

    private fun publishTracks(tracks: Tracks, settings: PlayerSettingsState) {
        val audioList = mutableListOf<UnifiedTrackInfo>()
        val subList = mutableListOf<UnifiedTrackInfo>()
        var audioSeq = 1
        var subSeq = 1

        tracks.groups.forEachIndexed { groupIdx, group ->
            for (i in 0 until group.length) {
                val fmt = group.getTrackFormat(i)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        val lang = fmt.language?.uppercase(Locale.US)
                        val label = fmt.label ?: buildString {
                            append(lang ?: "Audio $audioSeq")
                            if (fmt.channelCount > 0) append(" (${fmt.channelCount}ch)")
                        }
                        audioList += UnifiedTrackInfo(
                            id = "exo_a_${groupIdx}_$i",
                            index = i,
                            groupIndex = groupIdx,
                            label = label,
                            language = lang,
                            codec = fmt.sampleMimeType,
                            isSelected = group.isTrackSelected(i),
                        )
                        audioSeq++
                    }

                    C.TRACK_TYPE_TEXT -> {
                        val lang = fmt.language?.uppercase(Locale.US)
                        val isExt = fmt.id?.startsWith("ext_sub_") == true
                        val label = fmt.label ?: (lang ?: "Subtitle $subSeq")
                        subList += UnifiedTrackInfo(
                            id = "exo_s_${groupIdx}_$i",
                            index = i,
                            groupIndex = groupIdx,
                            label = label,
                            language = lang,
                            codec = fmt.sampleMimeType,
                            isSelected = group.isTrackSelected(i) &&
                                !exoPlayer?.trackSelectionParameters?.disabledTrackTypes.orEmpty().contains(C.TRACK_TYPE_TEXT),
                            isExternal = isExt,
                        )
                        subSeq++
                    }
                }
            }
        }
        sink.onTracksUpdated(audioList, subList)
    }

    fun release() {
        pendingSeekMs = null
        hasNotifiedSeekUnavailable = false
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        currentPlayerView?.player = null
        exoPlayer?.release()
        exoPlayer = null
        lastTracks = Tracks.EMPTY
    }

    companion object {
        fun mimeTypeForSubtitleName(name: String): String {
            val lower = name.lowercase(Locale.US)
            return when {
                lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
                lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
        }
    }
}
