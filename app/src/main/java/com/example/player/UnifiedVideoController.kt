package com.example.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Unified playback orchestrator bridging Media3 ExoPlayer (primary) and LibVLC (secondary/universal).
 * Handles:
 * - Real format/codec detection via MediaCapabilityInspector
 * - Intelligent selection & automatic single-pass fallback ExoPlayer -> LibVLC restoring position
 * - Loop-free engine switching and non-destructive error reporting
 * - MX Player style temporary long-press speed with guaranteed edge-case restoration
 * - Audio Focus & background lifecycle management
 */
class UnifiedVideoController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPersistPosition: (item: UniversalPlaybackItem, positionMs: Long, durationMs: Long) -> Unit,
) : EngineEventSink {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _uiState = MutableStateFlow(UnifiedPlayerUiState())
    val uiState: StateFlow<UnifiedPlayerUiState> = _uiState.asStateFlow()

    private val exoAdapter = ExoPlayerEngineAdapter(context, this)
    private val vlcAdapter = LibVlcEngineAdapter(context, this)

    private val audioFocusHelper = AudioFocusHelper(
        context = context,
        onPauseRequired = { permanent ->
            // Incoming call or competing audio: always cancel temporary 2x speed and pause
            endTemporarySpeed()
            pause()
            if (permanent) {
                persistProgressNow()
            }
        },
        onDuckStateChanged = { duck ->
            exoAdapter.setDucking(duck)
            vlcAdapter.setDucking(duck)
        },
        onResumeAllowed = {
            play()
        },
    )

    private var currentItem: UniversalPlaybackItem? = null
    private var currentSettings: PlayerSettingsState = PlayerSettingsState()
    private var currentDecoderPref: DecoderPreference = DecoderPreference.AUTOMATIC
    private var renderWatchdogJob: Job? = null
    private var positionTickerJob: Job? = null
    private var firstFrameSeenForCurrentEngine = false
    private var exoLastError: String? = null
    private var vlcLastError: String? = null

    fun prepare(item: UniversalPlaybackItem, settings: PlayerSettingsState) {
        currentItem = item
        currentSettings = settings
        currentDecoderPref = settings.decoderPreference
        exoLastError = null
        vlcLastError = null
        firstFrameSeenForCurrentEngine = false
        renderWatchdogJob?.cancel()
        positionTickerJob?.cancel()

        val initialPos = if (settings.resumePlayback &&
            item.initialPositionMs > 1_000L &&
            (item.durationMs <= 0L || item.initialPositionMs < item.durationMs - 4_000L)
        ) {
            item.initialPositionMs
        } else {
            0L
        }

        _uiState.value = UnifiedPlayerUiState(
            isPreparing = true,
            currentPositionMs = initialPos,
            durationMs = item.durationMs,
            normalSpeed = settings.defaultPlaybackSpeed,
            activeSpeed = settings.defaultPlaybackSpeed,
            audioBoostPercent = settings.safeAudioBoostPercent,
            externalSubtitles = item.externalSubtitles,
        )

        scope.launch {
            val inspection = withContext(Dispatchers.IO) {
                MediaCapabilityInspector.inspect(context, item.uri)
            }
            if (currentItem?.playbackId != item.playbackId) return@launch

            val initialEngine = CodecFallbackPolicy.chooseInitialEngine(
                enginePreference = settings.enginePreference,
                decoderPreference = settings.decoderPreference,
                inspection = inspection,
            )

            val fallbackMsg = if (settings.enginePreference == PlaybackEnginePreference.AUTO &&
                initialEngine == PlaybackEngineType.LIBVLC &&
                inspection.fallbackAdvisoryReason != null
            ) {
                "Auto selected LibVLC: ${inspection.fallbackAdvisoryReason}"
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    inspection = inspection,
                    durationMs = it.durationMs.takeIf { d -> d > 0L } ?: inspection.durationMs,
                    fallbackBannerMessage = fallbackMsg,
                )
            }

            startEngine(
                engine = initialEngine,
                decoderPref = settings.decoderPreference,
                positionMs = initialPos,
                hasAttemptedFallback = initialEngine == PlaybackEngineType.LIBVLC &&
                    settings.enginePreference == PlaybackEnginePreference.AUTO &&
                    inspection.fallbackAdvisoryReason != null,
            )
        }
    }

    private fun startEngine(
        engine: PlaybackEngineType,
        decoderPref: DecoderPreference,
        positionMs: Long,
        hasAttemptedFallback: Boolean,
    ) {
        val item = currentItem ?: return
        firstFrameSeenForCurrentEngine = false
        renderWatchdogJob?.cancel()
        exoAdapter.release()
        vlcAdapter.release()

        audioFocusHelper.requestFocus()

        val capabilities = when (engine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> EngineCapabilities(
                supportsAudioDelay = false,
                supportsSubtitleDelay = false,
                supportsSubtitleStyling = true,
                supportsHardwareToggle = true,
                supportsSoftwareDecoding = true,
                supportsSafeBoost = true,
            )

            PlaybackEngineType.LIBVLC -> EngineCapabilities(
                supportsAudioDelay = true,
                supportsSubtitleDelay = true,
                supportsSubtitleStyling = true,
                supportsHardwareToggle = true,
                supportsSoftwareDecoding = true,
                supportsSafeBoost = true,
            )
        }

        val decoderLabel = when (decoderPref) {
            DecoderPreference.HARDWARE -> if (engine == PlaybackEngineType.LIBVLC) "Hardware (VLC)" else "Hardware (MediaCodec)"
            DecoderPreference.SOFTWARE -> if (engine == PlaybackEngineType.LIBVLC) "Software (FFmpeg)" else "Software (MediaCodec)"
            DecoderPreference.AUTOMATIC -> if (engine == PlaybackEngineType.LIBVLC) "Auto (VLC)" else "Auto (Media3)"
        }

        val activeSpeed = _uiState.value.normalSpeed.coerceIn(0.25f, 2.0f)

        _uiState.update {
            it.copy(
                activeEngine = engine,
                decoderModeLabel = decoderLabel,
                capabilities = capabilities,
                isPreparing = true,
                isBuffering = false,
                isPlaying = false,
                isLongPressBoostActive = false,
                activeSpeed = activeSpeed,
                fatalErrorTitle = null,
                fatalErrorDetail = null,
                hasAttemptedAutoFallback = hasAttemptedFallback,
                audioDelayMs = if (engine == PlaybackEngineType.LIBVLC) it.audioDelayMs else 0L,
                subtitleDelayMs = if (engine == PlaybackEngineType.LIBVLC) it.subtitleDelayMs else 0L,
            )
        }

        val effectiveItem = item.copy(externalSubtitles = _uiState.value.externalSubtitles)

        when (engine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> {
                exoAdapter.setScaleMode(_uiState.value.scaleMode)
                exoAdapter.setSafeBoost(_uiState.value.audioBoostPercent)
                exoAdapter.prepare(effectiveItem, decoderPref, positionMs, activeSpeed, currentSettings)
                startExoVideoRenderWatchdog()
            }

            PlaybackEngineType.LIBVLC -> {
                vlcAdapter.setScaleMode(_uiState.value.scaleMode)
                vlcAdapter.prepare(effectiveItem, decoderPref, positionMs, activeSpeed, currentSettings)
            }
        }

        startPositionTicker()
    }

    private fun startExoVideoRenderWatchdog() {
        renderWatchdogJob?.cancel()
        renderWatchdogJob = scope.launch {
            delay(3500L)
            val state = _uiState.value
            val hasVideo = (state.inspection?.videoTracks?.isNotEmpty() == true) || state.videoWidth > 0
            if (state.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER &&
                hasVideo &&
                !firstFrameSeenForCurrentEngine &&
                state.isPlaying
            ) {
                onEngineError(
                    errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
                    message = "ExoPlayer rendered audio without video frames (hardware surface/decoder limitation).",
                )
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var ticks = 0
            while (isActive) {
                val state = _uiState.value
                val pos = when (state.activeEngine) {
                    PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.currentPositionMs()
                    PlaybackEngineType.LIBVLC -> vlcAdapter.currentPositionMs()
                }
                val dur = when (state.activeEngine) {
                    PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.durationMs()
                    PlaybackEngineType.LIBVLC -> vlcAdapter.durationMs()
                }.takeIf { it > 0L } ?: state.durationMs

                if (pos > 0L || dur > 0L) {
                    _uiState.update { it.copy(currentPositionMs = pos, durationMs = dur) }
                }
                if (state.isPlaying && ticks % 10 == 0) {
                    persistProgressNow()
                }
                ticks++
                delay(200L)
            }
        }
    }

    fun attachExoPlayerView(view: PlayerView) {
        exoAdapter.attachPlayerView(view)
    }

    fun attachVlcLayout(layout: VLCVideoLayout) {
        vlcAdapter.attachVideoLayout(layout)
    }

    fun updateSettings(settings: PlayerSettingsState) {
        currentSettings = settings
        exoAdapter.updateSubtitleStyle(settings)
    }

    fun play() {
        audioFocusHelper.requestFocus()
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.play()
            PlaybackEngineType.LIBVLC -> vlcAdapter.play()
        }
    }

    fun pause() {
        // Never leave playback stuck at temporary 2x speed when paused
        endTemporarySpeed()
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.pause()
            PlaybackEngineType.LIBVLC -> vlcAdapter.pause()
        }
        persistProgressNow()
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val dur = _uiState.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.seekTo(clamped)
            PlaybackEngineType.LIBVLC -> vlcAdapter.seekTo(clamped)
        }
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_uiState.value.currentPositionMs + deltaMs)
    }

    fun setNormalSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        _uiState.update { state ->
            val effective = if (state.isLongPressBoostActive) state.activeSpeed else clamped
            state.copy(normalSpeed = clamped, activeSpeed = effective)
        }
        if (!_uiState.value.isLongPressBoostActive) {
            applySpeedToActiveEngine(clamped)
        }
    }

    fun beginTemporarySpeed(boostSpeed: Float) {
        val state = _uiState.value
        if (state.fatalErrorTitle != null) return
        val clamped = boostSpeed.coerceIn(1.25f, 3.0f)
        if (state.isLongPressBoostActive && state.activeSpeed == clamped) return
        _uiState.update { it.copy(isLongPressBoostActive = true, activeSpeed = clamped) }
        applySpeedToActiveEngine(clamped)
    }

    fun endTemporarySpeed() {
        val state = _uiState.value
        if (!state.isLongPressBoostActive) return
        val restore = state.normalSpeed.coerceIn(0.25f, 2.0f)
        _uiState.update { it.copy(isLongPressBoostActive = false, activeSpeed = restore) }
        applySpeedToActiveEngine(restore)
    }

    private fun applySpeedToActiveEngine(speed: Float) {
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.setSpeed(speed)
            PlaybackEngineType.LIBVLC -> vlcAdapter.setSpeed(speed)
        }
    }

    fun setScaleMode(mode: VideoScaleMode) {
        _uiState.update { it.copy(scaleMode = mode) }
        exoAdapter.setScaleMode(mode)
        vlcAdapter.setScaleMode(mode)
    }

    fun cycleScaleMode(): VideoScaleMode {
        val entries = VideoScaleMode.entries
        val next = entries[(entries.indexOf(_uiState.value.scaleMode) + 1) % entries.size]
        setScaleMode(next)
        return next
    }

    fun selectAudioTrack(track: UnifiedTrackInfo) {
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.selectAudioTrack(track)
            PlaybackEngineType.LIBVLC -> vlcAdapter.selectAudioTrack(track)
        }
    }

    fun selectSubtitleTrack(track: UnifiedTrackInfo?) {
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.selectSubtitleTrack(track)
            PlaybackEngineType.LIBVLC -> vlcAdapter.selectSubtitleTrack(track)
        }
    }

    fun importExternalSubtitle(uri: Uri, label: String) {
        val item = currentItem ?: return
        val spec = ExternalSubtitleSpec(
            uri = uri,
            label = label,
            mimeType = ExoPlayerEngineAdapter.mimeTypeForSubtitleName(label),
        )
        _uiState.update {
            it.copy(externalSubtitles = (it.externalSubtitles + spec).distinctBy { s -> s.uri.toString() })
        }
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.addExternalSubtitle(spec, item)
            PlaybackEngineType.LIBVLC -> vlcAdapter.addExternalSubtitle(spec)
        }
    }

    fun setAudioDelayMs(delayMs: Long) {
        if (!_uiState.value.capabilities.supportsAudioDelay) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        _uiState.update { it.copy(audioDelayMs = clamped) }
        vlcAdapter.setAudioDelayMs(clamped)
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        if (!_uiState.value.capabilities.supportsSubtitleDelay) return
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        _uiState.update { it.copy(subtitleDelayMs = clamped) }
        vlcAdapter.setSubtitleDelayMs(clamped)
    }

    fun setSafeAudioBoost(percent: Int) {
        val clamped = percent.coerceIn(0, 50)
        _uiState.update { it.copy(audioBoostPercent = clamped) }
        exoAdapter.setSafeBoost(clamped)
        vlcAdapter.setSafeBoost(clamped)
    }

    fun getCurrentVolumeRatio(): Float = audioFocusHelper.getCurrentVolumeRatio()

    fun setVolumeRatio(ratio: Float): Float = audioFocusHelper.setVolumeRatio(ratio)

    fun switchEngineManual(engine: PlaybackEngineType, decoderPref: DecoderPreference = currentDecoderPref) {
        endTemporarySpeed()
        currentDecoderPref = decoderPref
        val resumePos = _uiState.value.currentPositionMs
        _uiState.update { it.copy(fallbackBannerMessage = "Switched to ${engine.displayName} (${decoderPref.label})") }
        startEngine(
            engine = engine,
            decoderPref = decoderPref,
            positionMs = resumePos,
            hasAttemptedFallback = true,
        )
    }

    fun switchDecoderMode(decoderPref: DecoderPreference) {
        endTemporarySpeed()
        currentDecoderPref = decoderPref
        val engine = _uiState.value.activeEngine
        val resumePos = _uiState.value.currentPositionMs
        _uiState.update { it.copy(fallbackBannerMessage = "Decoder switched to ${decoderPref.label}") }
        startEngine(
            engine = engine,
            decoderPref = decoderPref,
            positionMs = resumePos,
            hasAttemptedFallback = _uiState.value.hasAttemptedAutoFallback,
        )
    }

    fun dismissBanner() {
        _uiState.update { it.copy(fallbackBannerMessage = null) }
    }

    fun persistProgressNow() {
        val item = currentItem ?: return
        val pos = _uiState.value.currentPositionMs
        val dur = _uiState.value.durationMs
        if (pos > 0L || dur > 0L) {
            onPersistPosition(item, pos, dur)
        }
    }

    fun release() {
        endTemporarySpeed()
        persistProgressNow()
        renderWatchdogJob?.cancel()
        positionTickerJob?.cancel()
        audioFocusHelper.abandonFocus()
        exoAdapter.release()
        vlcAdapter.release()
    }

    // EngineEventSink callbacks (may arrive from LibVLC worker threads -> marshal to main thread cleanly)
    override fun onPreparing(preparing: Boolean) = runOnMain {
        _uiState.update { it.copy(isPreparing = preparing) }
    }

    override fun onBuffering(buffering: Boolean) = runOnMain {
        _uiState.update { it.copy(isBuffering = buffering) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = runOnMain {
        _uiState.update { it.copy(isPlaying = isPlaying) }
        if (!isPlaying) {
            endTemporarySpeed()
            persistProgressNow()
        }
    }

    override fun onPositionUpdated(positionMs: Long, durationMs: Long) = runOnMain {
        _uiState.update {
            it.copy(
                currentPositionMs = positionMs,
                durationMs = if (durationMs > 0L) durationMs else it.durationMs,
            )
        }
    }

    override fun onVideoSizeChanged(width: Int, height: Int) = runOnMain {
        _uiState.update { it.copy(videoWidth = width, videoHeight = height) }
    }

    override fun onTracksUpdated(audioTracks: List<UnifiedTrackInfo>, subtitleTracks: List<UnifiedTrackInfo>) = runOnMain {
        _uiState.update { it.copy(audioTracks = audioTracks, subtitleTracks = subtitleTracks) }
    }

    override fun onFirstFrameRendered() = runOnMain {
        firstFrameSeenForCurrentEngine = true
        renderWatchdogJob?.cancel()
    }

    override fun onCompleted() = runOnMain {
        endTemporarySpeed()
        persistProgressNow()
        _uiState.update { it.copy(isPlaying = false) }
    }

    override fun onEngineError(errorCode: Int, message: String) = runOnMain {
        endTemporarySpeed()
        val state = _uiState.value
        if (state.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
            exoLastError = message
        } else {
            vlcLastError = message
        }

        val shouldFallback = CodecFallbackPolicy.shouldFallbackToLibVlc(
            enginePreference = currentSettings.enginePreference,
            currentEngine = state.activeEngine,
            hasAttemptedAutoFallback = state.hasAttemptedAutoFallback,
            errorCode = errorCode,
            errorMessage = message,
        )

        if (shouldFallback) {
            val resumeAt = state.currentPositionMs
            _uiState.update {
                it.copy(
                    fallbackBannerMessage = "Media3 decoder unavailable ($message) — switched seamlessly to LibVLC",
                )
            }
            startEngine(
                engine = PlaybackEngineType.LIBVLC,
                decoderPref = currentDecoderPref,
                positionMs = resumeAt,
                hasAttemptedFallback = true,
            )
        } else {
            val insp = state.inspection
            val detail = buildString {
                if (insp != null && insp.capabilitySummary.isNotBlank()) {
                    append("Detected Format: ${insp.capabilitySummary}\n\n")
                }
                exoLastError?.let { append("Media3 ExoPlayer: $it\n") }
                vlcLastError?.let { append("LibVLC Engine: $it\n") }
                append("\nYou can try Software decoding mode or verify the file outside Cinetra.")
            }
            _uiState.update {
                it.copy(
                    isPreparing = false,
                    isBuffering = false,
                    isPlaying = false,
                    fatalErrorTitle = "Playback Engine Cannot Decode Format",
                    fatalErrorDetail = detail.trim(),
                )
            }
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }
}
