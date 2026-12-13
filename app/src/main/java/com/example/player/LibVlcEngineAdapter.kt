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
import kotlin.math.abs

/**
 * LibVLC Secondary / Universal Playback Engine Adapter.
 * Supports hardware & FFmpeg software decoding, MKV/AVI/WMV/ASF/FLV/TS/M2TS/RM/RMVB/VOB/MXF/OGV/DV,
 * HEVC/Main10/AV1/VP9/MPEG-1/2/4/DivX/Xvid/VC-1/Theora/RealVideo/MJPEG/H.263,
 * AC3/E-AC3/DTS/TrueHD/FLAC/Opus/Vorbis/ALAC/PCM/WMA/AMR audio,
 * embedded & external SRT/ASS/SSA/VTT/SUB/SUP subtitles, audio/SPU sync delays,
 * playback speed (0.25x..3.0x), mute, and safe gain boost.
 */
class LibVlcEngineAdapter(
    context: Context,
    private val sink: EngineEventSink,
) {
    private companion object {
        const val TAG = "CinetraLibVLC"
        const val SEEK_SETTLE_GRACE_MS = 2_800L
        const val SEEK_RETRY_INTERVAL_MS = 700L
        const val MAX_SEEK_RETRIES = 4
        const val SPARSE_SEEK_SETTLE_TOLERANCE_MS = 4_500L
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
    private var lastSeekAttemptAtMs: Long = 0L
    private var seekRetryCount: Int = 0
    private var notifiedSeekUnavailableForAttempt: Boolean = false
    private var playWhenReady: Boolean = true
    private var pausedAfterInitialSeek: Boolean = false
    private var hasStartedPlayback: Boolean = false
    private var hasEnded: Boolean = false
    private var pendingPlayOnSurfaceAttach: Boolean = false

    private var currentSpeed: Float = 1.0f
    private var currentScaleMode: VideoScaleMode = VideoScaleMode.FIT
    private var currentBoostPercent: Int = 0
    private var isDucked: Boolean = false
    private var isMuted: Boolean = false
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
        playWhenReady: Boolean = true,
        muted: Boolean = false,
    ) {
        releaseInternal(clearLayout = false)
        val token = ++sessionToken

        sink.onPreparing(true)
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        hasPendingSeek = pendingSeekMs > 0L
        lastSeekRequestedAtMs = if (hasPendingSeek) System.currentTimeMillis() else 0L
        lastSeekAttemptAtMs = 0L
        seekRetryCount = 0
        notifiedSeekUnavailableForAttempt = false
        this.playWhenReady = playWhenReady
        this.isMuted = muted
        pausedAfterInitialSeek = false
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
            "--file-caching=600",
            "--network-caching=2000",
            "--drop-late-frames",
            "--skip-frames",
            "--avcodec-threads=0",
            "--sub-margin=$marginPx",
            "--freetype-fontsize=$fontSizePx",
            "--freetype-color=$colorRgbInt",
        )

        val vlc = try {
            LibVLC(appContext, options)
        } catch (t: Throwable) {
            Log.e(TAG, "LibVLC init failed", t)
            sink.onPreparing(false)
            sink.onEngineError(
                -1,
                "Failed to initialize LibVLC native engine: ${t.localizedMessage ?: "unknown"}",
                FallbackReason.DECODER_INIT_ERROR,
            )
            return
        }
        libVlc = vlc

        val player = MediaPlayer(vlc)
        mediaPlayer = player

        val media = createMediaForUri(vlc, item.uri) ?: run {
            releaseInternal(clearLayout = false)
            sink.onPreparing(false)
            sink.onEngineError(
                -2,
                "LibVLC could not open URI: ${item.uri}",
                FallbackReason.UNSUPPORTED_FORMAT,
            )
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
                    val len = runCatching { player.length }.getOrDefault(0L)
                    if (len > 0L) lastKnownDurationMs = len

                    // Apply pending seek BEFORE pausing if user switched engines while paused
                    if (hasPendingSeek && pendingSeekMs > 0L) {
                        attemptApplyPendingSeek(player, usePositionFallback = false)
                    }

                    runCatching {
                        player.rate = currentSpeed
                        applyEffectiveVolume(player)
                        if (lastAudioDelayUs != 0L) player.audioDelay = lastAudioDelayUs
                        if (lastSpuDelayUs != 0L) player.spuDelay = lastSpuDelayUs
                    }
                    publishTracks(player)

                    if (!this.playWhenReady) {
                        pausedAfterInitialSeek = true
                        runCatching { if (player.isPlaying) player.pause() }
                        sink.onIsPlayingChanged(false)
                    } else {
                        sink.onIsPlayingChanged(true)
                    }
                }

                MediaPlayer.Event.SeekableChanged -> {
                    val seekable = runCatching { player.isSeekable }.getOrDefault(false)
                    sink.onSeekabilityChanged(seekable)
                    if (seekable && hasPendingSeek && hasStartedPlayback) {
                        attemptApplyPendingSeek(player, usePositionFallback = false)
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
                    if (hasPendingSeek) {
                        val effectiveTol = if (seekRetryCount >= 2) {
                            SPARSE_SEEK_SETTLE_TOLERANCE_MS
                        } else {
                            PlaybackProgressPolicy.SEEK_ARRIVAL_TOLERANCE_MS
                        }
                        val arrived = abs(rawTime - pendingSeekMs) <= effectiveTol
                        if (arrived) {
                            hasPendingSeek = false
                            seekRetryCount = 0
                            lastKnownPositionMs = rawTime
                            sink.onPositionUpdated(rawTime, dur)
                        } else {
                            val seekable = runCatching { player.isSeekable }.getOrDefault(false)
                            if (seekable && (now - lastSeekAttemptAtMs) >= SEEK_RETRY_INTERVAL_MS && seekRetryCount < MAX_SEEK_RETRIES) {
                                attemptApplyPendingSeek(player, usePositionFallback = seekRetryCount >= 1)
                            } else if (!seekable && hasStartedPlayback && (now - lastSeekRequestedAtMs) > 1_800L && !notifiedSeekUnavailableForAttempt && pendingSeekMs > PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
                                notifiedSeekUnavailableForAttempt = true
                                sink.onSeekabilityChanged(false)
                                sink.onSeekUnavailable("This video file cannot be seeked in LibVLC.")
                                hasPendingSeek = false
                                lastKnownPositionMs = rawTime
                                sink.onPositionUpdated(rawTime, dur)
                            } else if ((now - lastSeekRequestedAtMs) >= PlaybackProgressPolicy.SEEK_SETTLE_TIMEOUT_MS + 1_200L && seekRetryCount >= MAX_SEEK_RETRIES) {
                                hasPendingSeek = false
                                if (rawTime > 1_000L || pendingSeekMs <= PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
                                    lastKnownPositionMs = rawTime
                                    sink.onPositionUpdated(rawTime, dur)
                                }
                            }
                        }
                    } else {
                        val settlingSeek = (now - lastSeekRequestedAtMs) < SEEK_SETTLE_GRACE_MS &&
                            abs(rawTime - pendingSeekMs) > PlaybackProgressPolicy.SEEK_ARRIVAL_TOLERANCE_MS
                        if (!settlingSeek) {
                            lastKnownPositionMs = rawTime
                            sink.onPositionUpdated(rawTime, dur)
                        }
                    }
                }

                MediaPlayer.Event.LengthChanged -> {
                    if (event.lengthChanged > 0L) {
                        lastKnownDurationMs = event.lengthChanged
                        if (hasPendingSeek && hasStartedPlayback && runCatching { player.isSeekable }.getOrDefault(false)) {
                            attemptApplyPendingSeek(player, usePositionFallback = false)
                        }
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
                        FallbackReason.DECODER_INIT_ERROR,
                    )
                }
            }
        }

        player.media = media
        media.release()

        // Never start playback before VLCVideoLayout is attached to a window;
        // otherwise LibVLC opens without a surface (black screen with audio).
        // When playWhenReady=false, we still need a brief start+seek+pause so the frame renders cleanly.
        val shouldPrimeStart = playWhenReady || hasPendingSeek
        val layout = attachedLayout
        if (layout != null && layout.isAttachedToWindow) {
            attachViewsAndStartIfReady(player, layout, startPlayback = shouldPrimeStart)
        } else {
            pendingPlayOnSurfaceAttach = shouldPrimeStart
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
            if (startPlayback && (playWhenReady || (hasPendingSeek && !pausedAfterInitialSeek))) {
                pendingPlayOnSurfaceAttach = false
                player.play()
            }
        }.onFailure { t ->
            Log.e(TAG, "Failed attaching VLCVideoLayout", t)
            sink.onPreparing(false)
            sink.onEngineError(
                -5,
                "LibVLC surface attach failed: ${t.localizedMessage ?: "unknown"}",
                FallbackReason.ENGINE_ERROR,
            )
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

    fun hasVideoTrack(): Boolean = runCatching { mediaPlayer?.videoTracksCount ?: 0 }.getOrDefault(0) > 0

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

    private fun attemptApplyPendingSeek(player: MediaPlayer, usePositionFallback: Boolean) {
        val dur = runCatching { player.length }.getOrDefault(0L).takeIf { it > 0L } ?: lastKnownDurationMs
        val target = PlaybackProgressPolicy.clampSeekTarget(pendingSeekMs, dur)
        pendingSeekMs = target
        lastKnownPositionMs = target
        lastSeekAttemptAtMs = System.currentTimeMillis()
        seekRetryCount++
        runCatching {
            val applied = if (usePositionFallback && dur > 0L) {
                val frac = (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                player.setPosition(frac)
                true
            } else {
                player.setTime(target) >= 0L
            }
            if (!applied && dur > 0L) {
                val frac = (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                player.setPosition(frac)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = durationMs()
        val target = PlaybackProgressPolicy.clampSeekTarget(positionMs, dur)
        pendingSeekMs = target
        lastKnownPositionMs = target
        lastSeekRequestedAtMs = System.currentTimeMillis()
        lastSeekAttemptAtMs = 0L
        seekRetryCount = 0
        notifiedSeekUnavailableForAttempt = false
        hasPendingSeek = true

        val player = mediaPlayer ?: return
        if (!hasStartedPlayback) return
        val seekable = runCatching { player.isSeekable }.getOrDefault(false)
        if (seekable) {
            attemptApplyPendingSeek(player, usePositionFallback = false)
        } else {
            Log.d(TAG, "LibVLC not yet seekable for target=$target ms; holding as pending seek")
        }
    }

    fun isSeekable(): Boolean = runCatching { mediaPlayer?.isSeekable == true }.getOrDefault(true)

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
            val live = runCatching { mediaPlayer?.time }.getOrNull()?.takeIf { it >= 0L }
            if (live != null && abs(live - pendingSeekMs) <= PlaybackProgressPolicy.SEEK_ARRIVAL_TOLERANCE_MS) {
                lastKnownPositionMs = live
            }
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

    fun setMuted(muted: Boolean) {
        isMuted = muted
        mediaPlayer?.let(::applyEffectiveVolume)
    }

    fun setSafeBoost(percent: Int) {
        currentBoostPercent = percent.coerceIn(0, 50)
        mediaPlayer?.let(::applyEffectiveVolume)
    }

    private fun applyEffectiveVolume(player: MediaPlayer) {
        // LibVLC volume supports >100 cleanly up to 150% max safe software gain
        val vol = when {
            isMuted -> 0
            isDucked -> 25
            else -> (100 + currentBoostPercent).coerceIn(0, 150)
        }
        runCatching { player.volume = vol }
    }

    private fun extractLanguageHint(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val bracketMatch = Regex("""\[([A-Za-z]{2,3})]""").find(name)
        if (bracketMatch != null) return bracketMatch.groupValues[1].uppercase(Locale.US)
        val parenMatch = Regex("""\(([A-Za-z]{2,3})\)""").find(name)
        if (parenMatch != null) return parenMatch.groupValues[1].uppercase(Locale.US)
        val lower = name.lowercase(Locale.US)
        return when {
            "english" in lower -> "ENG"
            "hindi" in lower -> "HIN"
            "japanese" in lower -> "JPN"
            "spanish" in lower -> "SPA"
            "french" in lower -> "FRA"
            "german" in lower -> "DEU"
            "korean" in lower -> "KOR"
            "bengali" in lower -> "BEN"
            else -> null
        }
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
                    language = extractLanguageHint(desc.name),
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
                    language = extractLanguageHint(desc.name),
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
