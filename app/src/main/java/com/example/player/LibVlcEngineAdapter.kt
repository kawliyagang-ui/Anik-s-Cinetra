package com.example.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale

/**
 * LibVLC Secondary / Universal Playback Engine Adapter.
 * Supports hardware & FFmpeg software decoding, HEVC/Main10/MKV/AVI/TS/AV1 containers,
 * AC3/E-AC3/DTS/FLAC/Opus audio, external SRT/ASS/SSA/VTT subtitles, audio/SPU sync delays,
 * playback speed (0.25x..3.0x), and safe gain boost.
 */
class LibVlcEngineAdapter(
    private val context: Context,
    private val sink: EngineEventSink,
) {
    private companion object {
        const val TAG = "CinetraLibVLC"
    }

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var activePfd: ParcelFileDescriptor? = null

    private var pendingSeekMs: Long = 0L
    private var appliedInitialSeek = false
    private var currentSpeed: Float = 1.0f
    private var currentScaleMode: VideoScaleMode = VideoScaleMode.FIT
    private var currentBoostPercent: Int = 0
    private var isDucked: Boolean = false
    private var lastAudioDelayUs: Long = 0L
    private var lastSpuDelayUs: Long = 0L
    private var lastKnownDurationMs: Long = 0L
    private var reportedFirstFrame = false

    fun prepare(
        item: UniversalPlaybackItem,
        decoderPreference: DecoderPreference,
        startPositionMs: Long,
        initialSpeed: Float,
        settings: PlayerSettingsState,
    ) {
        release()
        sink.onPreparing(true)
        pendingSeekMs = startPositionMs
        appliedInitialSeek = false
        reportedFirstFrame = false
        currentSpeed = initialSpeed.coerceIn(0.25f, 3.0f)
        currentBoostPercent = settings.safeAudioBoostPercent.coerceIn(0, 50)
        lastAudioDelayUs = 0L
        lastSpuDelayUs = 0L
        lastKnownDurationMs = item.durationMs.coerceAtLeast(0L)

        val fontSizePx = settings.subtitleSizeSp.toInt().coerceIn(14, 42)
        val colorRgbInt = (settings.subtitleColorArgb and 0x00FFFFFFL).toInt()
        val marginPx = (settings.subtitleBottomFraction * 360f).toInt().coerceIn(8, 120)

        val options = arrayListOf(
            "--audio-time-stretch",
            "--file-caching=250",
            "--network-caching=1000",
            "--sub-margin=$marginPx",
            "--freetype-fontsize=$fontSizePx",
            "--freetype-color=$colorRgbInt",
        ).apply {
            when (decoderPreference) {
                DecoderPreference.SOFTWARE -> add("--avcodec-hw=none")
                DecoderPreference.HARDWARE, DecoderPreference.AUTOMATIC -> add("--avcodec-hw=any")
            }
        }

        val vlc = try {
            LibVLC(context, options)
        } catch (t: Throwable) {
            sink.onPreparing(false)
            sink.onEngineError(-1, "Failed to initialize LibVLC native engine: ${t.localizedMessage ?: "unknown"}")
            return
        }
        libVlc = vlc

        val player = MediaPlayer(vlc)
        mediaPlayer = player

        attachedLayout?.let { layout ->
            runCatching {
                player.attachViews(layout, null, true, false)
                applyScaleToPlayer(player, currentScaleMode)
            }
        }

        val media = createMediaForUri(vlc, item.uri) ?: run {
            sink.onPreparing(false)
            sink.onEngineError(-2, "LibVLC could not open URI: ${item.uri}")
            return
        }

        when (decoderPreference) {
            DecoderPreference.SOFTWARE -> {
                media.setHWDecoderEnabled(false, false)
                media.addOption(":no-hwdec")
            }

            DecoderPreference.HARDWARE -> {
                media.setHWDecoderEnabled(true, true)
            }

            DecoderPreference.AUTOMATIC -> {
                media.setHWDecoderEnabled(true, false)
            }
        }

        // Attach pre-detected / pre-loaded external subtitles before opening
        item.externalSubtitles.forEach { sub ->
            runCatching {
                media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, sub.uri.toString()))
            }
        }

        player.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Opening -> sink.onPreparing(true)
                MediaPlayer.Event.Buffering -> sink.onBuffering(event.buffering < 100f)
                MediaPlayer.Event.Playing -> {
                    sink.onPreparing(false)
                    sink.onBuffering(false)
                    sink.onIsPlayingChanged(true)
                    if (!appliedInitialSeek && pendingSeekMs > 1_000L) {
                        appliedInitialSeek = true
                        player.time = pendingSeekMs
                    }
                    runCatching {
                        player.rate = currentSpeed
                        applyEffectiveVolume(player)
                        if (lastAudioDelayUs != 0L) player.audioDelay = lastAudioDelayUs
                        if (lastSpuDelayUs != 0L) player.spuDelay = lastSpuDelayUs
                    }
                    publishTracks(player)
                }

                MediaPlayer.Event.Paused -> {
                    sink.onIsPlayingChanged(false)
                    sink.onBuffering(false)
                }

                MediaPlayer.Event.TimeChanged -> {
                    val dur = player.length.takeIf { it > 0L } ?: lastKnownDurationMs
                    lastKnownDurationMs = dur
                    sink.onPositionUpdated(event.timeChanged.coerceAtLeast(0L), dur)
                }

                MediaPlayer.Event.LengthChanged -> {
                    if (event.lengthChanged > 0L) {
                        lastKnownDurationMs = event.lengthChanged
                        sink.onPositionUpdated(player.time.coerceAtLeast(0L), event.lengthChanged)
                    }
                }

                MediaPlayer.Event.Vout -> {
                    if (event.voutCount > 0 && !reportedFirstFrame) {
                        reportedFirstFrame = true
                        sink.onFirstFrameRendered()
                    }
                    val track = player.currentVideoTrack
                    if (track != null && track.width > 0 && track.height > 0) {
                        sink.onVideoSizeChanged(track.width, track.height)
                    }
                    publishTracks(player)
                }

                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> {
                    publishTracks(player)
                }

                MediaPlayer.Event.EndReached -> {
                    sink.onIsPlayingChanged(false)
                    sink.onBuffering(false)
                    sink.onCompleted()
                }

                MediaPlayer.Event.Stopped -> {
                    sink.onIsPlayingChanged(false)
                    sink.onBuffering(false)
                }

                MediaPlayer.Event.EncounteredError -> {
                    sink.onPreparing(false)
                    sink.onBuffering(false)
                    sink.onEngineError(
                        -3,
                        "LibVLC could not decode ${item.title} (${decoderPreference.label}).",
                    )
                }
            }
        }

        player.media = media
        media.release()
        player.play()
    }

    private fun createMediaForUri(vlc: LibVLC, uri: Uri): Media? {
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        return try {
            when (scheme) {
                "file" -> {
                    val path = uri.path
                    if (!path.isNullOrBlank() && File(path).exists()) Media(vlc, path) else Media(vlc, uri)
                }

                "content" -> {
                    // Use ParcelFileDescriptor for SAF/MediaStore content:// URIs for reliable LibVLC demuxing
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    if (pfd != null) {
                        activePfd = pfd
                        Media(vlc, pfd.fileDescriptor)
                    } else {
                        Media(vlc, uri)
                    }
                }

                else -> Media(vlc, uri)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback to Uri Media constructor", t)
            runCatching { Media(vlc, uri) }.getOrNull()
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        val player = mediaPlayer
        if (attachedLayout === layout && player != null) {
            applyScaleToPlayer(player, currentScaleMode)
            return
        }
        attachedLayout = layout
        if (player != null) {
            runCatching {
                player.detachViews()
                player.attachViews(layout, null, true, false)
                applyScaleToPlayer(player, currentScaleMode)
            }
        }
    }

    fun detachVideoLayout() {
        runCatching { mediaPlayer?.detachViews() }
        attachedLayout = null
    }

    fun setScaleMode(mode: VideoScaleMode) {
        currentScaleMode = mode
        mediaPlayer?.let { applyScaleToPlayer(it, mode) }
    }

    private fun applyScaleToPlayer(player: MediaPlayer, mode: VideoScaleMode) {
        player.videoScale = when (mode) {
            VideoScaleMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            VideoScaleMode.ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            VideoScaleMode.FILL -> MediaPlayer.ScaleType.SURFACE_FILL
            VideoScaleMode.STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL
        }
    }

    fun play() {
        mediaPlayer?.play()
    }

    fun pause() {
        mediaPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        pendingSeekMs = target
        mediaPlayer?.time = target
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 3.0f)
        mediaPlayer?.rate = currentSpeed
    }

    fun currentPositionMs(): Long = mediaPlayer?.time?.coerceAtLeast(0L) ?: 0L

    fun durationMs(): Long = mediaPlayer?.length?.takeIf { it > 0L } ?: lastKnownDurationMs

    fun isPlaying(): Boolean = mediaPlayer?.isPlaying == true

    fun selectAudioTrack(track: UnifiedTrackInfo) {
        mediaPlayer?.setAudioTrack(track.index)
        mediaPlayer?.let(::publishTracks)
    }

    fun selectSubtitleTrack(track: UnifiedTrackInfo?) {
        val id = track?.index ?: -1
        mediaPlayer?.setSpuTrack(id)
        mediaPlayer?.let(::publishTracks)
    }

    fun addExternalSubtitle(spec: ExternalSubtitleSpec) {
        val player = mediaPlayer ?: return
        runCatching {
            player.addSlave(IMedia.Slave.Type.Subtitle, spec.uri, true)
            publishTracks(player)
        }
    }

    fun setAudioDelayMs(delayMs: Long) {
        lastAudioDelayUs = delayMs * 1000L
        mediaPlayer?.audioDelay = lastAudioDelayUs
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        lastSpuDelayUs = delayMs * 1000L
        mediaPlayer?.spuDelay = lastSpuDelayUs
    }

    fun setDucking(duck: Boolean) {
        isDucked = duck
        mediaPlayer?.let(::applyEffectiveVolume)
    }

    fun setSafeBoost(percent: Int) {
        currentBoostPercent = percent.coerceIn(0, 50)
        mediaPlayer?.let(::applyEffectiveVolume)
    }

    private fun applyEffectiveVolume(player: MediaPlayer) {
        // LibVLC volume supports >100 cleanly up to 150% max safe software gain
        val vol = if (isDucked) 25 else (100 + currentBoostPercent).coerceIn(0, 150)
        runCatching { player.volume = vol }
    }

    private fun publishTracks(player: MediaPlayer) {
        val currentAudioId = player.audioTrack
        val currentSpuId = player.spuTrack

        val audio = player.audioTracks.orEmpty()
            .filter { it.id >= 0 }
            .map { desc ->
                UnifiedTrackInfo(
                    id = "vlc_a_${desc.id}",
                    index = desc.id,
                    label = desc.name ?: "Audio Track ${desc.id}",
                    isSelected = desc.id == currentAudioId,
                )
            }

        val subs = player.spuTracks.orEmpty()
            .filter { it.id >= 0 }
            .map { desc ->
                UnifiedTrackInfo(
                    id = "vlc_s_${desc.id}",
                    index = desc.id,
                    label = desc.name ?: "Subtitle ${desc.id}",
                    isSelected = desc.id == currentSpuId,
                )
            }

        sink.onTracksUpdated(audio, subs)
    }

    fun release() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.detachViews()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { libVlc?.release() }
        libVlc = null
        runCatching { activePfd?.close() }
        activePfd = null
    }
}
