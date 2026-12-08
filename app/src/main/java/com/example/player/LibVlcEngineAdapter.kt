package com.example.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.View
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * LibVLC Secondary / Universal Playback Engine Adapter.
 * Supports hardware & FFmpeg software decoding, HEVC/Main10/MKV/AVI/TS/AV1 containers,
 * AC3/E-AC3/DTS/FLAC/Opus audio, external SRT/ASS/SSA/VTT subtitles, audio/SPU sync delays,
 * playback speed (0.25x..3.0x), and safe gain boost.
 */
class LibVlcEngineAdapter(
    context: Context,
    private val sink: EngineEventSink,
) {
    private companion object {
        const val TAG = "CinetraLibVLC"
        const val SEEK_SETTLE_GRACE_MS = 650L
    }

    private val appContext: Context = context.applicationContext

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var viewsAttachedToPlayer = false
    private var activePfd: ParcelFileDescriptor? = null

    @Volatile
    private var sessionToken: Long = 0L

    private var pendingSeekMs: Long = 0L
    private var hasPendingSeek: Boolean = false
    private var lastSeekRequestedAtMs: Long = 0L
    private var playWhenReady: Boolean = true
    private var hasStartedPlayback: Boolean = false
    private var hasEnded: Boolean = false
    private var pendingPlayOnSurfaceAttach: Boolean = false

    private var currentSpeed: Float = 1.0f
    private var currentScaleMode: VideoScaleMode = VideoScaleMode.FIT
    private var currentBoostPercent: Int = 0
    private var isDucked: Boolean = false
    private var lastAudioDelayUs: Long = 0L
    private var lastSpuDelayUs: Long = 0L
    private var lastKnownDurationMs: Long = 0L
    private var lastKnownPositionMs: Long = 0L
    private var reportedFirstFrame = false

    private var attachStateListener: View.OnAttachStateChangeListener? = null
    private var layoutChangeListener: View.OnLayoutChangeListener? = null

    fun prepare(
        item: UniversalPlaybackItem,
        decoderPreference: DecoderPreference,
        startPositionMs: Long,
        initialSpeed: Float,
        settings: PlayerSettingsState,
    ) {
        releaseInternal(clearLayout = false)
        val token = ++sessionToken

        sink.onPreparing(true)
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        hasPendingSeek = pendingSeekMs > 1_000L
        lastSeekRequestedAtMs = 0L
        playWhenReady = true
        hasStartedPlayback = false
        hasEnded = false
        pendingPlayOnSurfaceAttach = false
        reportedFirstFrame = false
        currentSpeed = initialSpeed.coerceIn(0.25f, 3.0f)
        currentBoostPercent = settings.safeAudioBoostPercent.coerceIn(0, 50)
        lastAudioDelayUs = 0L
        lastSpuDelayUs = 0L
        lastKnownDurationMs = item.durationMs.coerceAtLeast(0L)
        lastKnownPositionMs = pendingSeekMs

        val fontSizePx = settings.subtitleSizeSp.toInt().coerceIn(14, 42)
        val colorRgbInt = (settings.subtitleColorArgb and 0x00FFFFFFL).toInt()
        val marginPx = (settings.subtitleBottomFraction * 360f).toInt().coerceIn(8, 120)

        val options = arrayListOf(
            "--audio-time-stretch",
            "--file-caching=500",
            "--network-caching=2000",
            "--sub-margin=$marginPx",
            "--freetype-fontsize=$fontSizePx",
            "--freetype-color=$colorRgbInt",
        )

        val vlc = try {
            LibVLC(appContext, options)
        } catch (t: Throwable) {
            Log.e(TAG, "LibVLC init failed", t)
            sink.onPreparing(false)
            sink.onEngineError(-1, "Failed to initialize LibVLC native engine: ${t.localizedMessage ?: "unknown"}")
            return
        }
        libVlc = vlc

        val player = MediaPlayer(vlc)
        mediaPlayer = player

        val media = createMediaForUri(vlc, item.uri) ?: run {
            releaseInternal(clearLayout = false)
            sink.onPreparing(false)
            sink.onEngineError(-2, "LibVLC could not open URI: ${item.uri}")
            return
        }

        when (decoderPreference) {
            DecoderPreference.SOFTWARE -> media.setHWDecoderEnabled(false, false)
            DecoderPreference.HARDWARE -> media.setHWDecoderEnabled(true, true)
            DecoderPreference.AUTOMATIC -> media.setHWDecoderEnabled(true, false)
        }

        // Resolve/stage external subtitles cleanly so content:// SAF URIs work reliably in native LibVLC
        item.externalSubtitles.forEach { sub ->
            val resolvedUri = resolveSubtitleUriForVlc(sub)
            if (resolvedUri != null) {
                runCatching {
                    media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, resolvedUri.toString()))
                }
            }
        }

        player.setEventListener { event ->
            if (sessionToken != token || mediaPlayer !== player) return@setEventListener

            when (event.type) {
                MediaPlayer.Event.Opening -> {
                    sink.onPreparing(true)
                }

                MediaPlayer.Event.Buffering -> {
                    sink.onBuffering(event.buffering < 100f)
                }

                MediaPlayer.Event.Playing -> {
                    hasStartedPlayback = true
                    hasEnded = false
                    sink.onPreparing(false)
                    sink.onBuffering(false)
                    if (!playWhenReady) {
                        runCatching { if (player.isPlaying) player.pause() }
                        sink.onIsPlayingChanged(false)
                        return@setEventListener
                    }
                    sink.onIsPlayingChanged(true)
                    if (hasPendingSeek && pendingSeekMs > 1_000L) {
                        hasPendingSeek = false
                        lastSeekRequestedAtMs = System.currentTimeMillis()
                        runCatching { player.time = pendingSeekMs }
                    }
                    runCatching {
                        player.rate = currentSpeed
                        applyEffectiveVolume(player)
                        if (lastAudioDelayUs != 0L) player.audioDelay = lastAudioDelayUs
                        if (lastSpuDelayUs != 0L) player.spuDelay = lastSpuDelayUs
                    }
                    publishTracks(player)
                }

                MediaPlayer.Event.SeekableChanged -> {
                    val seekable = runCatching { player.isSeekable }.getOrDefault(false)
                    if (seekable && hasPendingSeek && pendingSeekMs > 1_000L) {
                        hasPendingSeek = false
                        lastSeekRequestedAtMs = System.currentTimeMillis()
                        runCatching { player.time = pendingSeekMs }
                    }
                }

                MediaPlayer.Event.Paused -> {
                    sink.onIsPlayingChanged(false)
                    sink.onBuffering(false)
                }

                MediaPlayer.Event.TimeChanged -> {
                    val rawTime = event.timeChanged.coerceAtLeast(0L)
                    val dur = runCatching { player.length }.getOrDefault(0L).takeIf { it > 0L } ?: lastKnownDurationMs
                    lastKnownDurationMs = dur
                    val now = System.currentTimeMillis()
                    val settlingSeek = (now - lastSeekRequestedAtMs) < SEEK_SETTLE_GRACE_MS &&
                        kotlin.math.abs(rawTime - pendingSeekMs) > 1_500L
                    if (!hasPendingSeek && !settlingSeek) {
                        lastKnownPositionMs = rawTime
                        sink.onPositionUpdated(rawTime, dur)
                    }
                }

                MediaPlayer.Event.LengthChanged -> {
                    if (event.lengthChanged > 0L) {
                        lastKnownDurationMs = event.lengthChanged
                        sink.onPositionUpdated(currentPositionMs(), event.lengthChanged)
                    }
                }

                MediaPlayer.Event.Vout -> {
                    if (event.voutCount > 0 && !reportedFirstFrame) {
                        reportedFirstFrame = true
                        sink.onFirstFrameRendered()
                    }
                    val track = runCatching { player.currentVideoTrack }.getOrNull()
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
                    hasEnded = true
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

        // Never start playback before VLCVideoLayout is attached to a window;
        // otherwise LibVLC opens without a surface (black screen with audio).
        val layout = attachedLayout
        if (layout != null && layout.isAttachedToWindow) {
            attachViewsAndStartIfReady(player, layout, startPlayback = playWhenReady)
        } else {
            pendingPlayOnSurfaceAttach = playWhenReady
        }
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
                    val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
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

    private fun resolveSubtitleUriForVlc(spec: ExternalSubtitleSpec): Uri? {
        val scheme = spec.uri.scheme.orEmpty().lowercase(Locale.US)
        if (scheme == "file" || scheme == "http" || scheme == "https") {
            return spec.uri
        }
        if (scheme != "content") return spec.uri
        return try {
            val cacheDir = File(appContext.cacheDir, "vlc_subtitles").apply { mkdirs() }
            val safeName = spec.label.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "subtitle.srt" }
            val outFile = File(cacheDir, "${spec.uri.toString().hashCode().toUInt()}_$safeName")
            appContext.contentResolver.openInputStream(spec.uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (outFile.exists() && outFile.length() > 0L) Uri.fromFile(outFile) else spec.uri
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to stage subtitle URI for LibVLC", t)
            spec.uri
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        val player = mediaPlayer
        if (attachedLayout === layout && viewsAttachedToPlayer && player != null) {
            applyScaleToPlayer(player, currentScaleMode)
            return
        }

        if (attachedLayout !== layout) {
            clearLayoutListeners()
            attachedLayout = layout
            viewsAttachedToPlayer = false

            val attachListener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (attachedLayout !== layout) return
                    val activePlayer = mediaPlayer ?: return
                    if (!viewsAttachedToPlayer) {
                        attachViewsAndStartIfReady(
                            player = activePlayer,
                            layout = layout,
                            startPlayback = pendingPlayOnSurfaceAttach,
                        )
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    if (attachedLayout === layout && viewsAttachedToPlayer) {
                        runCatching { mediaPlayer?.detachViews() }
                        viewsAttachedToPlayer = false
                    }
                }
            }
            val resizeListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                val newW = right - left
                val newH = bottom - top
                val oldW = oldRight - oldLeft
                val oldH = oldBottom - oldTop
                if ((newW != oldW || newH != oldH) && newW > 0 && newH > 0) {
                    val activePlayer = mediaPlayer
                    if (activePlayer != null && viewsAttachedToPlayer) {
                        runCatching {
                            applyScaleToPlayer(activePlayer, currentScaleMode)
                            activePlayer.updateVideoSurfaces()
                        }
                    }
                }
            }
            layout.addOnAttachStateChangeListener(attachListener)
            layout.addOnLayoutChangeListener(resizeListener)
            attachStateListener = attachListener
            layoutChangeListener = resizeListener
        }

        if (player != null && layout.isAttachedToWindow && !viewsAttachedToPlayer) {
            attachViewsAndStartIfReady(
                player = player,
                layout = layout,
                startPlayback = pendingPlayOnSurfaceAttach,
            )
        }
    }

    fun detachVideoLayout(layout: VLCVideoLayout? = null) {
        if (layout != null && attachedLayout !== layout) return
        clearLayoutListeners()
        if (viewsAttachedToPlayer) {
            runCatching { mediaPlayer?.detachViews() }
            viewsAttachedToPlayer = false
        }
        attachedLayout = null
    }

    private fun clearLayoutListeners() {
        val current = attachedLayout ?: return
        attachStateListener?.let { current.removeOnAttachStateChangeListener(it) }
        layoutChangeListener?.let { current.removeOnLayoutChangeListener(it) }
        attachStateListener = null
        layoutChangeListener = null
    }

    private fun attachViewsAndStartIfReady(
        player: MediaPlayer,
        layout: VLCVideoLayout,
        startPlayback: Boolean,
    ) {
        if (mediaPlayer !== player) return
        runCatching {
            if (viewsAttachedToPlayer) {
                player.detachViews()
                viewsAttachedToPlayer = false
            }
            // TextureView mode (textureView = true) avoids SurfaceView Z-order/black-screen issues inside Compose
            player.attachViews(layout, null, true, true)
            viewsAttachedToPlayer = true
            applyScaleToPlayer(player, currentScaleMode)
            if (startPlayback && playWhenReady) {
                pendingPlayOnSurfaceAttach = false
                player.play()
            }
        }.onFailure { t ->
            Log.e(TAG, "Failed attaching VLCVideoLayout", t)
            sink.onPreparing(false)
            sink.onEngineError(-5, "LibVLC surface attach failed: ${t.localizedMessage ?: "unknown"}")
        }
    }

    fun setScaleMode(mode: VideoScaleMode) {
        currentScaleMode = mode
        mediaPlayer?.let { player ->
            applyScaleToPlayer(player, mode)
            if (viewsAttachedToPlayer) {
                runCatching { player.updateVideoSurfaces() }
            }
        }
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
        playWhenReady = true
        val player = mediaPlayer ?: return
        if (!viewsAttachedToPlayer) {
            pendingPlayOnSurfaceAttach = true
            attachedLayout?.takeIf { it.isAttachedToWindow }?.let { layout ->
                attachViewsAndStartIfReady(player, layout, startPlayback = true)
            }
            return
        }
        if (hasEnded) {
            hasEnded = false
            pendingSeekMs = 0L
            hasPendingSeek = false
            lastKnownPositionMs = 0L
            runCatching {
                player.stop()
                player.play()
            }
        } else {
            runCatching { player.play() }
        }
    }

    fun pause() {
        playWhenReady = false
        pendingPlayOnSurfaceAttach = false
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
            }
        }
        sink.onIsPlayingChanged(false)
    }

    fun seekTo(positionMs: Long) {
        val dur = durationMs()
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        pendingSeekMs = target
        lastKnownPositionMs = target
        lastSeekRequestedAtMs = System.currentTimeMillis()
        val player = mediaPlayer
        if (player != null && hasStartedPlayback && runCatching { player.isSeekable }.getOrDefault(true)) {
            hasPendingSeek = false
            runCatching { player.time = target }
        } else {
            hasPendingSeek = true
        }
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 3.0f)
        runCatching { mediaPlayer?.rate = currentSpeed }
    }

    fun currentPositionMs(): Long {
        if (hasPendingSeek || !hasStartedPlayback) {
            return lastKnownPositionMs.coerceAtLeast(0L)
        }
        val now = System.currentTimeMillis()
        if ((now - lastSeekRequestedAtMs) < SEEK_SETTLE_GRACE_MS) {
            return lastKnownPositionMs.coerceAtLeast(0L)
        }
        val liveTime = runCatching { mediaPlayer?.time }.getOrNull()?.takeIf { it >= 0L }
        if (liveTime != null) {
            lastKnownPositionMs = liveTime
        }
        return lastKnownPositionMs.coerceAtLeast(0L)
    }

    fun durationMs(): Long =
        runCatching { mediaPlayer?.length }.getOrNull()?.takeIf { it > 0L } ?: lastKnownDurationMs

    fun isPlaying(): Boolean = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    fun selectAudioTrack(track: UnifiedTrackInfo) {
        val player = mediaPlayer ?: return
        runCatching {
            player.setAudioTrack(track.index)
            publishTracks(player)
        }
    }

    fun selectSubtitleTrack(track: UnifiedTrackInfo?) {
        val player = mediaPlayer ?: return
        val id = track?.index ?: -1
        runCatching {
            player.setSpuTrack(id)
            publishTracks(player)
        }
    }

    fun addExternalSubtitle(spec: ExternalSubtitleSpec) {
        val player = mediaPlayer ?: return
        val resolvedUri = resolveSubtitleUriForVlc(spec) ?: return
        runCatching {
            player.addSlave(IMedia.Slave.Type.Subtitle, resolvedUri, true)
            publishTracks(player)
        }
    }

    fun setAudioDelayMs(delayMs: Long) {
        lastAudioDelayUs = delayMs * 1000L
        runCatching { mediaPlayer?.audioDelay = lastAudioDelayUs }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        lastSpuDelayUs = delayMs * 1000L
        runCatching { mediaPlayer?.spuDelay = lastSpuDelayUs }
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
        if (mediaPlayer !== player) return
        val currentAudioId = runCatching { player.audioTrack }.getOrDefault(-1)
        val currentSpuId = runCatching { player.spuTrack }.getOrDefault(-1)

        val audio = runCatching { player.audioTracks }.getOrNull().orEmpty()
            .filter { it.id >= 0 }
            .map { desc ->
                UnifiedTrackInfo(
                    id = "vlc_a_${desc.id}",
                    index = desc.id,
                    label = desc.name ?: "Audio Track ${desc.id}",
                    isSelected = desc.id == currentAudioId,
                )
            }

        val subs = runCatching { player.spuTracks }.getOrNull().orEmpty()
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
        releaseInternal(clearLayout = true)
    }

    private fun releaseInternal(clearLayout: Boolean) {
        sessionToken++
        pendingPlayOnSurfaceAttach = false
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching { player.setEventListener(null) }
            runCatching { player.stop() }
            if (viewsAttachedToPlayer) {
                runCatching { player.detachViews() }
                viewsAttachedToPlayer = false
            }
            runCatching { player.release() }
        }
        val vlc = libVlc
        libVlc = null
        if (vlc != null) {
            runCatching { vlc.release() }
        }
        val pfd = activePfd
        activePfd = null
        if (pfd != null) {
            runCatching { pfd.close() }
        }
        if (clearLayout) {
            clearLayoutListeners()
            attachedLayout = null
        }
    }
}
