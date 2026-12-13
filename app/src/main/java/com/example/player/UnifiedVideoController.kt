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
 * Unified playback orchestrator bridging Media3 ExoPlayer and LibVLC.
 * Handles:
 * - Magic-byte + MIME + extension format/codec detection via MediaCapabilityInspector
 * - Smart Auto engine selection + per-file successful-engine memory
 * - Bidirectional single-pass Auto fallback (Media3 <-> LibVLC) on decoder error,
 *   unsupported format, audio-only with video track, no first frame timeout, or fatal buffering
 * - Full state preservation (position, play/pause, speed, mute, aspect ratio, tracks)
 * - Loop-free error reporting with detected container/codec summary
 * - MX Player style temporary long-press speed with guaranteed restoration
 * - Audio Focus & background lifecycle management
 */
class UnifiedVideoController(
    context: Context,
    private val scope: CoroutineScope,
    private val onPersistPosition: (
        item: UniversalPlaybackItem,
        positionMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean,
        completed: Boolean,
    ) -> Unit,
    private val onRememberSuccessfulEngine: ((fileKey: String, engine: PlaybackEngineType) -> Unit)? = null,
    private val onPersistEnginePreference: ((PlaybackEnginePreference) -> Unit)? = null,
) : EngineEventSink {

    private companion object {
        const val EXO_FIRST_FRAME_TIMEOUT_MS = 4_000L
        const val VLC_FIRST_FRAME_TIMEOUT_MS = 6_000L
        const val LOCAL_PREPARE_TIMEOUT_MS = 12_000L
        const val NETWORK_PREPARE_TIMEOUT_MS = 20_000L
        const val LOCAL_FATAL_BUFFERING_MS = 10_000L
    }

    private data class TrackMatchSpec(
        val label: String,
        val language: String?,
        val isExternal: Boolean,
        val ordinalIndex: Int,
    )

    private sealed interface SubtitleCarryOver {
        data object None : SubtitleCarryOver
        data object Disabled : SubtitleCarryOver
        data class Track(val spec: TrackMatchSpec) : SubtitleCarryOver
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _uiState = MutableStateFlow(UnifiedPlayerUiState())
    val uiState: StateFlow<UnifiedPlayerUiState> = _uiState.asStateFlow()

    private val exoAdapter = ExoPlayerEngineAdapter(appContext, this)
    private val vlcAdapter = LibVlcEngineAdapter(appContext, this)

    private val audioFocusHelper = AudioFocusHelper(
        context = appContext,
        onPauseRequired = { permanent ->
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
    private var currentEnginePref: PlaybackEnginePreference = PlaybackEnginePreference.AUTO
    private var currentDecoderPref: DecoderPreference = DecoderPreference.AUTOMATIC
    private var desiredPlayWhenReady: Boolean = true
    private var isMutedState: Boolean = false

    private var renderWatchdogJob: Job? = null
    private var bufferingWatchdogJob: Job? = null
    private var positionTickerJob: Job? = null
    private var firstFrameSeenForCurrentEngine = false
    private var hasRememberedEngineForSession = false

    private var exoLastError: String? = null
    private var vlcLastError: String? = null
    private var attemptedEngines = mutableSetOf<PlaybackEngineType>()

    private var desiredAudioTrack: TrackMatchSpec? = null
    private var desiredSubtitleTrack: SubtitleCarryOver = SubtitleCarryOver.None
    private var appliedAudioCarryOverForSession = false
    private var appliedSubtitleCarryOverForSession = false

    private var seekState: SeekCoordinatorState = SeekCoordinatorState()
    private var seekWarningJob: Job? = null
    private var lastPersistedBySeek = false
    private var isCompletedState = false

    @Volatile
    private var isReleased = false

    fun prepare(
        item: UniversalPlaybackItem,
        settings: PlayerSettingsState,
        rememberedEngineForFile: PlaybackEngineType? = null,
    ) {
        isReleased = false
        currentItem = item
        currentSettings = settings
        currentEnginePref = settings.enginePreference
        currentDecoderPref = settings.decoderPreference
        desiredPlayWhenReady = true
        isMutedState = false
        exoLastError = null
        vlcLastError = null
        attemptedEngines.clear()
        desiredAudioTrack = null
        desiredSubtitleTrack = SubtitleCarryOver.None
        appliedAudioCarryOverForSession = true
        appliedSubtitleCarryOverForSession = true
        firstFrameSeenForCurrentEngine = false
        hasRememberedEngineForSession = false
        renderWatchdogJob?.cancel()
        bufferingWatchdogJob?.cancel()
        positionTickerJob?.cancel()
        seekWarningJob?.cancel()
        lastPersistedBySeek = false
        isCompletedState = false

        val initialPos = PlaybackProgressPolicy.resolveResumePosition(
            savedPositionMs = item.initialPositionMs,
            durationMs = item.durationMs,
            resumeEnabled = settings.resumePlayback,
        )
        seekState = if (initialPos > 0L) {
            SeekCoordinatorState(
                pendingTargetMs = initialPos,
                requestedAtMs = System.currentTimeMillis(),
                explicitSeekToStart = false,
            )
        } else {
            SeekCoordinatorState()
        }

        _uiState.value = UnifiedPlayerUiState(
            selectedEnginePreference = settings.enginePreference,
            isPreparing = true,
            isSeeking = initialPos > 0L,
            currentPositionMs = initialPos,
            durationMs = item.durationMs,
            normalSpeed = settings.defaultPlaybackSpeed,
            activeSpeed = settings.defaultPlaybackSpeed,
            audioBoostPercent = settings.safeAudioBoostPercent,
            externalSubtitles = item.externalSubtitles,
        )

        scope.launch {
            val inspection = withContext(Dispatchers.IO) {
                MediaCapabilityInspector.inspect(appContext, item.uri, item.knownMimeType)
            }
            if (isReleased || currentItem?.playbackId != item.playbackId) return@launch

            val extSubNames = item.externalSubtitles.map { it.label }
            val initialEngine = CodecFallbackPolicy.chooseInitialEngine(
                enginePreference = settings.enginePreference,
                decoderPreference = settings.decoderPreference,
                inspection = inspection,
                rememberedEngineForFile = rememberedEngineForFile,
                externalSubtitleNames = extSubNames,
            )

            val autoReason = if (settings.enginePreference == PlaybackEnginePreference.AUTO) {
                CodecFallbackPolicy.autoSelectionReason(
                    decoderPreference = settings.decoderPreference,
                    inspection = inspection,
                    rememberedEngineForFile = rememberedEngineForFile,
                    externalSubtitleNames = extSubNames,
                )
            } else {
                null
            }

            val fallbackMsg = if (autoReason != null && initialEngine == PlaybackEngineType.LIBVLC) {
                "Auto selected LibVLC: $autoReason"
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
                playWhenReady = desiredPlayWhenReady,
                hasAttemptedFallback = false,
            )
        }
    }

    private fun startEngine(
        engine: PlaybackEngineType,
        decoderPref: DecoderPreference,
        positionMs: Long,
        playWhenReady: Boolean,
        hasAttemptedFallback: Boolean,
    ) {
        if (isReleased) return
        val item = currentItem ?: return
        firstFrameSeenForCurrentEngine = false
        hasRememberedEngineForSession = false
        renderWatchdogJob?.cancel()
        bufferingWatchdogJob?.cancel()
        // Always release previous engine before starting the next to avoid double audio or surface races.
        exoAdapter.release()
        vlcAdapter.release()

        attemptedEngines.add(engine)
        appliedAudioCarryOverForSession = desiredAudioTrack == null
        appliedSubtitleCarryOverForSession = desiredSubtitleTrack == SubtitleCarryOver.None
        desiredPlayWhenReady = playWhenReady

        if (playWhenReady) {
            audioFocusHelper.requestFocus()
        }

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
        val effectivePos = (seekState.pendingTargetMs ?: positionMs).coerceAtLeast(0L)
        seekState = if (effectivePos > 0L) {
            SeekCoordinatorState(
                pendingTargetMs = effectivePos,
                requestedAtMs = System.currentTimeMillis(),
                explicitSeekToStart = seekState.explicitSeekToStart,
            )
        } else {
            SeekCoordinatorState(explicitSeekToStart = seekState.explicitSeekToStart)
        }

        val effectiveItem = item.copy(externalSubtitles = _uiState.value.externalSubtitles)
        val mimeHint = _uiState.value.inspection?.detectedMimeType?.takeIf { it.isNotBlank() }

        _uiState.update {
            it.copy(
                activeEngine = engine,
                selectedEnginePreference = currentEnginePref,
                decoderModeLabel = decoderLabel,
                capabilities = capabilities,
                isPreparing = true,
                isBuffering = false,
                isSeeking = effectivePos > 0L,
                isPlaying = false,
                isMuted = isMutedState,
                isLongPressBoostActive = false,
                activeSpeed = activeSpeed,
                currentPositionMs = effectivePos,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                seekWarningMessage = null,
                fatalErrorTitle = null,
                fatalErrorDetail = null,
                hasAttemptedAutoFallback = hasAttemptedFallback,
                attemptedEngines = attemptedEngines.toSet(),
                audioDelayMs = if (engine == PlaybackEngineType.LIBVLC) it.audioDelayMs else 0L,
                subtitleDelayMs = if (engine == PlaybackEngineType.LIBVLC) it.subtitleDelayMs else 0L,
            )
        }

        when (engine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> {
                exoAdapter.setScaleMode(_uiState.value.scaleMode)
                exoAdapter.setSafeBoost(_uiState.value.audioBoostPercent)
                exoAdapter.prepare(
                    item = effectiveItem,
                    decoderPreference = decoderPref,
                    startPositionMs = effectivePos,
                    initialSpeed = activeSpeed,
                    settings = currentSettings,
                    playWhenReady = playWhenReady,
                    muted = isMutedState,
                    mimeTypeHint = mimeHint,
                )
                startFirstFrameWatchdog(
                    engine = engine,
                    timeoutMs = EXO_FIRST_FRAME_TIMEOUT_MS,
                    prepareTimeoutMs = LOCAL_PREPARE_TIMEOUT_MS,
                    isNetworkStream = item.uri.scheme?.startsWith("http", true) == true,
                )
            }

            PlaybackEngineType.LIBVLC -> {
                vlcAdapter.setScaleMode(_uiState.value.scaleMode)
                vlcAdapter.prepare(
                    item = effectiveItem,
                    decoderPreference = decoderPref,
                    startPositionMs = effectivePos,
                    initialSpeed = activeSpeed,
                    settings = currentSettings,
                    playWhenReady = playWhenReady,
                    muted = isMutedState,
                )
                vlcAdapter.setSafeBoost(_uiState.value.audioBoostPercent)
                if (_uiState.value.audioDelayMs != 0L) {
                    vlcAdapter.setAudioDelayMs(_uiState.value.audioDelayMs)
                }
                if (_uiState.value.subtitleDelayMs != 0L) {
                    vlcAdapter.setSubtitleDelayMs(_uiState.value.subtitleDelayMs)
                }
                startFirstFrameWatchdog(
                    engine = engine,
                    timeoutMs = VLC_FIRST_FRAME_TIMEOUT_MS,
                    prepareTimeoutMs = if (item.uri.scheme?.startsWith("http", true) == true) {
                        NETWORK_PREPARE_TIMEOUT_MS
                    } else {
                        LOCAL_PREPARE_TIMEOUT_MS
                    },
                    isNetworkStream = item.uri.scheme?.startsWith("http", true) == true,
                )
            }
        }

        startPositionTicker()
    }

    private fun startFirstFrameWatchdog(
        engine: PlaybackEngineType,
        timeoutMs: Long,
        prepareTimeoutMs: Long,
        isNetworkStream: Boolean,
    ) {
        renderWatchdogJob?.cancel()
        renderWatchdogJob = scope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive && !isReleased) {
                delay(500L)
                val state = _uiState.value
                if (state.activeEngine != engine || state.fatalErrorTitle != null || firstFrameSeenForCurrentEngine) {
                    break
                }
                val elapsed = System.currentTimeMillis() - startedAt
                if (state.isPreparing && !state.isPlaying && elapsed >= prepareTimeoutMs) {
                    onEngineError(
                        errorCode = -4,
                        message = "${engine.displayName} timed out preparing media.",
                        reason = FallbackReason.NO_FIRST_FRAME_TIMEOUT,
                    )
                    break
                }
                val hasVideo = (state.inspection?.videoTracks?.isNotEmpty() == true) ||
                    state.videoWidth > 0 ||
                    (if (engine == PlaybackEngineType.MEDIA3_EXOPLAYER) exoAdapter.hasVideoTrack() else vlcAdapter.hasVideoTrack())
                if (!isNetworkStream && !state.isPreparing && hasVideo && state.isPlaying && elapsed >= timeoutMs) {
                    onEngineError(
                        errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
                        message = "${engine.displayName} played audio without rendering video frames.",
                        reason = FallbackReason.AUDIO_ONLY_WITH_VIDEO,
                    )
                    break
                }
            }
        }
    }

    private fun startBufferingWatchdog() {
        bufferingWatchdogJob?.cancel()
        val item = currentItem ?: return
        if (item.uri.scheme?.startsWith("http", true) == true) return
        val engineAtStart = _uiState.value.activeEngine
        bufferingWatchdogJob = scope.launch {
            delay(LOCAL_FATAL_BUFFERING_MS)
            val state = _uiState.value
            if (!isReleased &&
                state.activeEngine == engineAtStart &&
                state.isBuffering &&
                !state.isPreparing &&
                state.fatalErrorTitle == null
            ) {
                onEngineError(
                    errorCode = -6,
                    message = "${engineAtStart.displayName} stalled buffering local media.",
                    reason = FallbackReason.FATAL_BUFFERING,
                )
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var ticks = 0
            while (isActive && !isReleased) {
                val state = _uiState.value
                val rawPos = liveEnginePositionMs(state.activeEngine)
                val dur = liveEngineDurationMs(state.activeEngine).takeIf { it > 0L } ?: state.durationMs
                val now = System.currentTimeMillis()
                val resolution = PlaybackProgressPolicy.resolvePositionUpdate(
                    reportedPositionMs = rawPos,
                    isPreparing = state.isPreparing,
                    seekState = seekState,
                    nowMs = now,
                )
                seekState = resolution.nextSeekState
                if (resolution.acceptedEnginePosition && resolution.effectivePositionMs > PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
                    lastPersistedBySeek = false
                    isCompletedState = false
                }

                val nextPos = if (state.isPreparing) {
                    state.currentPositionMs
                } else {
                    resolution.effectivePositionMs
                }
                val nextSeeking = seekState.isSettling

                if (nextPos != state.currentPositionMs || dur != state.durationMs || nextSeeking != state.isSeeking) {
                    _uiState.update { it.copy(currentPositionMs = nextPos, durationMs = dur, isSeeking = nextSeeking) }
                }

                if (state.isPlaying && !state.isPreparing && ticks > 0 && ticks % 10 == 0) {
                    persistProgressNow(allowNaturalCompletion = !lastPersistedBySeek)
                }
                ticks++
                delay(200L)
            }
        }
    }

    private fun liveEnginePositionMs(engine: PlaybackEngineType): Long = when (engine) {
        PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.currentPositionMs()
        PlaybackEngineType.LIBVLC -> vlcAdapter.currentPositionMs()
    }

    private fun liveEngineDurationMs(engine: PlaybackEngineType): Long = when (engine) {
        PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.durationMs()
        PlaybackEngineType.LIBVLC -> vlcAdapter.durationMs()
    }

    fun attachExoPlayerView(view: PlayerView) {
        if (!isReleased) exoAdapter.attachPlayerView(view)
    }

    fun detachExoPlayerView(view: PlayerView) {
        exoAdapter.detachPlayerView(view)
    }

    fun attachVlcLayout(layout: VLCVideoLayout) {
        if (!isReleased) vlcAdapter.attachVideoLayout(layout)
    }

    fun detachVlcLayout(layout: VLCVideoLayout) {
        vlcAdapter.detachVideoLayout(layout)
    }

    fun updateSettings(settings: PlayerSettingsState) {
        currentSettings = settings
        currentEnginePref = settings.enginePreference
        _uiState.update { it.copy(selectedEnginePreference = settings.enginePreference) }
        exoAdapter.updateSubtitleStyle(settings)
    }

    fun setSubtitleControlsInsetActive(active: Boolean) {
        exoAdapter.setSubtitleControlsInsetActive(active)
    }

    fun play() {
        if (isReleased) return
        desiredPlayWhenReady = true
        audioFocusHelper.requestFocus()
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.play()
            PlaybackEngineType.LIBVLC -> vlcAdapter.play()
        }
    }

    fun pause() {
        if (isReleased) return
        desiredPlayWhenReady = false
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

    fun setMuted(muted: Boolean) {
        isMutedState = muted
        _uiState.update { it.copy(isMuted = muted) }
        exoAdapter.setMuted(muted)
        vlcAdapter.setMuted(muted)
    }

    fun seekTo(positionMs: Long, fromUserSeekCommit: Boolean = true) {
        if (isReleased) return
        val state = _uiState.value
        val dur = liveEngineDurationMs(state.activeEngine).takeIf { it > 0L } ?: state.durationMs
        val clamped = PlaybackProgressPolicy.clampSeekTarget(positionMs, dur)
        val now = System.currentTimeMillis()
        seekState = PlaybackProgressPolicy.startSeek(clamped, dur, now)
        isCompletedState = false
        lastPersistedBySeek = fromUserSeekCommit

        when (state.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.seekTo(clamped)
            PlaybackEngineType.LIBVLC -> vlcAdapter.seekTo(clamped)
        }
        _uiState.update { it.copy(currentPositionMs = clamped, durationMs = dur, isSeeking = true) }
        if (fromUserSeekCommit) {
            persistExplicitSeekPosition(
                targetMs = clamped,
                durationMs = dur,
                explicitSeekToStart = clamped <= PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS,
            )
        }
    }

    fun seekBy(deltaMs: Long) {
        val anchor = seekState.pendingTargetMs ?: _uiState.value.currentPositionMs
        seekTo(anchor + deltaMs, fromUserSeekCommit = true)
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
        if (isReleased || state.fatalErrorTitle != null) return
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
        val ordinal = _uiState.value.audioTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        desiredAudioTrack = TrackMatchSpec(
            label = track.label,
            language = track.language,
            isExternal = track.isExternal,
            ordinalIndex = ordinal,
        )
        appliedAudioCarryOverForSession = true
        when (_uiState.value.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> exoAdapter.selectAudioTrack(track)
            PlaybackEngineType.LIBVLC -> vlcAdapter.selectAudioTrack(track)
        }
    }

    fun selectSubtitleTrack(track: UnifiedTrackInfo?) {
        desiredSubtitleTrack = if (track == null) {
            SubtitleCarryOver.Disabled
        } else {
            val ordinal = _uiState.value.subtitleTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            SubtitleCarryOver.Track(
                TrackMatchSpec(
                    label = track.label,
                    language = track.language,
                    isExternal = track.isExternal,
                    ordinalIndex = ordinal,
                )
            )
        }
        appliedSubtitleCarryOverForSession = true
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
        desiredSubtitleTrack = SubtitleCarryOver.Track(
            TrackMatchSpec(
                label = label,
                language = null,
                isExternal = true,
                ordinalIndex = _uiState.value.subtitleTracks.size,
            )
        )
        appliedSubtitleCarryOverForSession = true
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

    fun setVolumeRatio(ratio: Float): Float {
        if (ratio > 0f && isMutedState) {
            setMuted(false)
        }
        return audioFocusHelper.setVolumeRatio(ratio)
    }

    /**
     * Switches the global player engine preference (Auto / Media3 / LibVLC) inside the player,
     * preserving exact playback position, play/pause state, speed, mute, aspect ratio, and tracks.
     */
    fun switchEnginePreference(pref: PlaybackEnginePreference) {
        if (isReleased) return
        currentEnginePref = pref
        onPersistEnginePreference?.invoke(pref)
        endTemporarySpeed()
        captureCurrentTrackPreferences()
        val snapshot = EngineSwitchPolicy.capture(_uiState.value, seekState, desiredPlayWhenReady)
        val inspection = _uiState.value.inspection
        val targetEngine = CodecFallbackPolicy.chooseInitialEngine(
            enginePreference = pref,
            decoderPreference = currentDecoderPref,
            inspection = inspection,
            externalSubtitleNames = _uiState.value.externalSubtitles.map { it.label },
        )
        attemptedEngines.clear()
        _uiState.update {
            it.copy(
                selectedEnginePreference = pref,
                fallbackBannerMessage = if (pref == PlaybackEnginePreference.AUTO) {
                    "Engine: Auto (${targetEngine.displayName})"
                } else {
                    "Engine: ${targetEngine.displayName}"
                },
            )
        }
        startEngine(
            engine = targetEngine,
            decoderPref = currentDecoderPref,
            positionMs = snapshot.positionMs,
            playWhenReady = snapshot.playWhenReady,
            hasAttemptedFallback = false,
        )
    }

    fun switchEngineManual(engine: PlaybackEngineType, decoderPref: DecoderPreference = currentDecoderPref) {
        if (isReleased) return
        endTemporarySpeed()
        captureCurrentTrackPreferences()
        val snapshot = EngineSwitchPolicy.capture(_uiState.value, seekState, desiredPlayWhenReady)
        currentDecoderPref = decoderPref
        _uiState.update { it.copy(fallbackBannerMessage = "Switched to ${engine.displayName} (${decoderPref.label})") }
        startEngine(
            engine = engine,
            decoderPref = decoderPref,
            positionMs = snapshot.positionMs,
            playWhenReady = snapshot.playWhenReady,
            hasAttemptedFallback = true,
        )
    }

    fun switchDecoderMode(decoderPref: DecoderPreference) {
        if (isReleased) return
        endTemporarySpeed()
        captureCurrentTrackPreferences()
        val snapshot = EngineSwitchPolicy.capture(_uiState.value, seekState, desiredPlayWhenReady)
        currentDecoderPref = decoderPref
        val engine = _uiState.value.activeEngine
        _uiState.update { it.copy(fallbackBannerMessage = "Decoder switched to ${decoderPref.label}") }
        startEngine(
            engine = engine,
            decoderPref = decoderPref,
            positionMs = snapshot.positionMs,
            playWhenReady = snapshot.playWhenReady,
            hasAttemptedFallback = _uiState.value.hasAttemptedAutoFallback,
        )
    }

    private fun captureCurrentTrackPreferences() {
        val state = _uiState.value
        if (desiredAudioTrack == null) {
            val selectedIdx = state.audioTracks.indexOfFirst { it.isSelected }
            if (selectedIdx >= 0) {
                val t = state.audioTracks[selectedIdx]
                desiredAudioTrack = TrackMatchSpec(t.label, t.language, t.isExternal, selectedIdx)
            }
        }
        if (desiredSubtitleTrack == SubtitleCarryOver.None) {
            val selectedIdx = state.subtitleTracks.indexOfFirst { it.isSelected }
            if (selectedIdx >= 0) {
                val t = state.subtitleTracks[selectedIdx]
                desiredSubtitleTrack = SubtitleCarryOver.Track(
                    TrackMatchSpec(t.label, t.language, t.isExternal, selectedIdx)
                )
            } else if (state.subtitleTracks.isNotEmpty()) {
                desiredSubtitleTrack = SubtitleCarryOver.Disabled
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(fallbackBannerMessage = null) }
    }

    fun dismissSeekWarning() {
        seekWarningJob?.cancel()
        _uiState.update { it.copy(seekWarningMessage = null) }
    }

    private fun persistExplicitSeekPosition(
        targetMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean,
    ) {
        val item = currentItem ?: return
        if (targetMs > 0L || durationMs > 0L || explicitSeekToStart) {
            onPersistPosition(item, targetMs.coerceAtLeast(0L), durationMs.coerceAtLeast(0L), explicitSeekToStart, false)
        }
    }

    fun persistProgressNow(
        completedEvent: Boolean = false,
        allowNaturalCompletion: Boolean = true,
    ) {
        val item = currentItem ?: return
        val state = _uiState.value
        val dur = liveEngineDurationMs(state.activeEngine).takeIf { it > 0L } ?: state.durationMs
        if (completedEvent || isCompletedState) {
            onPersistPosition(item, 0L, dur, false, true)
            return
        }
        val rawPos = liveEnginePositionMs(state.activeEngine)
        val resolution = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = rawPos,
            isPreparing = state.isPreparing,
            seekState = seekState,
            nowMs = System.currentTimeMillis(),
        )
        val posToPersist = when {
            seekState.pendingTargetMs != null -> seekState.pendingTargetMs!!
            state.isPreparing -> state.currentPositionMs
            else -> resolution.effectivePositionMs
        }
        val explicitStart = seekState.explicitSeekToStart && posToPersist <= PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS
        val naturalComplete = allowNaturalCompletion &&
            !lastPersistedBySeek &&
            !state.isPreparing &&
            !seekState.isSettling &&
            dur > 0L &&
            PlaybackProgressPolicy.isCompleted(posToPersist, dur)

        if (naturalComplete) {
            isCompletedState = true
            onPersistPosition(item, 0L, dur, false, true)
        } else if (posToPersist > 0L || dur > 0L || explicitStart) {
            onPersistPosition(item, posToPersist.coerceAtLeast(0L), dur.coerceAtLeast(0L), explicitStart, false)
        }
    }

    fun release() {
        if (isReleased) return
        endTemporarySpeed()
        persistProgressNow(allowNaturalCompletion = !lastPersistedBySeek)
        isReleased = true
        renderWatchdogJob?.cancel()
        bufferingWatchdogJob?.cancel()
        positionTickerJob?.cancel()
        seekWarningJob?.cancel()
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
        if (buffering) {
            startBufferingWatchdog()
        } else {
            bufferingWatchdogJob?.cancel()
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = runOnMain {
        _uiState.update { it.copy(isPlaying = isPlaying) }
        if (!isPlaying && !_uiState.value.isPreparing) {
            endTemporarySpeed()
            persistProgressNow(allowNaturalCompletion = !lastPersistedBySeek)
        }
    }

    override fun onPositionUpdated(positionMs: Long, durationMs: Long) = runOnMain {
        val state = _uiState.value
        val nextDur = if (durationMs > 0L) durationMs else state.durationMs
        val resolution = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = positionMs,
            isPreparing = state.isPreparing,
            seekState = seekState,
            nowMs = System.currentTimeMillis(),
        )
        seekState = resolution.nextSeekState
        if (resolution.acceptedEnginePosition && resolution.effectivePositionMs > PlaybackProgressPolicy.EXPLICIT_START_THRESHOLD_MS) {
            lastPersistedBySeek = false
        }
        val nextPos = if (state.isPreparing) state.currentPositionMs else resolution.effectivePositionMs
        _uiState.update {
            it.copy(
                currentPositionMs = nextPos,
                durationMs = nextDur,
                isSeeking = seekState.isSettling,
            )
        }
    }

    override fun onSeekUnavailable(message: String) = runOnMain {
        seekState = SeekCoordinatorState()
        seekWarningJob?.cancel()
        _uiState.update { it.copy(seekWarningMessage = message, isSeeking = false) }
        seekWarningJob = scope.launch {
            delay(4_000L)
            _uiState.update { it.copy(seekWarningMessage = null) }
        }
    }

    override fun onVideoSizeChanged(width: Int, height: Int) = runOnMain {
        _uiState.update { it.copy(videoWidth = width, videoHeight = height) }
    }

    override fun onTracksUpdated(audioTracks: List<UnifiedTrackInfo>, subtitleTracks: List<UnifiedTrackInfo>) = runOnMain {
        _uiState.update { it.copy(audioTracks = audioTracks, subtitleTracks = subtitleTracks) }

        if (!appliedAudioCarryOverForSession && audioTracks.isNotEmpty()) {
            val wanted = desiredAudioTrack
            if (wanted != null) {
                appliedAudioCarryOverForSession = true
                val match = findMatchingTrack(audioTracks, wanted)
                if (match != null && !match.isSelected) {
                    selectAudioTrack(match)
                }
            }
        }

        if (!appliedSubtitleCarryOverForSession) {
            when (val subPref = desiredSubtitleTrack) {
                SubtitleCarryOver.Disabled -> {
                    if (subtitleTracks.isNotEmpty()) {
                        appliedSubtitleCarryOverForSession = true
                        if (subtitleTracks.any { it.isSelected }) {
                            selectSubtitleTrack(null)
                        }
                    }
                }

                is SubtitleCarryOver.Track -> {
                    if (subtitleTracks.isNotEmpty()) {
                        appliedSubtitleCarryOverForSession = true
                        val match = findMatchingTrack(subtitleTracks, subPref.spec)
                        if (match != null && !match.isSelected) {
                            selectSubtitleTrack(match)
                        }
                    }
                }

                SubtitleCarryOver.None -> Unit
            }
        }
    }

    private fun findMatchingTrack(
        tracks: List<UnifiedTrackInfo>,
        wanted: TrackMatchSpec,
    ): UnifiedTrackInfo? {
        return tracks.firstOrNull { it.label.equals(wanted.label, ignoreCase = true) }
            ?: wanted.language?.let { lang ->
                tracks.firstOrNull { it.language.equals(lang, ignoreCase = true) }
            }
            ?: tracks.firstOrNull { wanted.isExternal && it.isExternal }
            ?: tracks.getOrNull(wanted.ordinalIndex)
    }

    override fun onFirstFrameRendered() = runOnMain {
        firstFrameSeenForCurrentEngine = true
        renderWatchdogJob?.cancel()
        bufferingWatchdogJob?.cancel()
        if (!hasRememberedEngineForSession) {
            hasRememberedEngineForSession = true
            val item = currentItem
            if (item != null) {
                val fileKey = PlaybackProgressPolicy.buildItemProgressKey(
                    mediaType = item.mediaType,
                    playbackId = item.playbackId,
                    seriesId = item.seriesId,
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber,
                )
                onRememberSuccessfulEngine?.invoke(fileKey, _uiState.value.activeEngine)
            }
        }
    }

    override fun onCompleted() = runOnMain {
        endTemporarySpeed()
        isCompletedState = true
        seekState = SeekCoordinatorState()
        persistProgressNow(completedEvent = true)
        _uiState.update { it.copy(isPlaying = false, currentPositionMs = 0L, isSeeking = false) }
    }

    override fun onEngineError(
        errorCode: Int,
        message: String,
        reason: FallbackReason,
    ) = runOnMain {
        endTemporarySpeed()
        renderWatchdogJob?.cancel()
        bufferingWatchdogJob?.cancel()
        val state = _uiState.value
        if (state.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
            exoLastError = message
        } else {
            vlcLastError = message
        }

        val fallbackEngine = CodecFallbackPolicy.resolveFallbackEngine(
            enginePreference = currentEnginePref,
            currentEngine = state.activeEngine,
            attemptedEngines = attemptedEngines,
            reason = reason,
            errorCode = errorCode,
            errorMessage = message,
        )

        if (fallbackEngine != null) {
            captureCurrentTrackPreferences()
            val snapshot = EngineSwitchPolicy.capture(state, seekState, desiredPlayWhenReady)
            val reasonLabel = reason.userSummary.takeIf { it.isNotBlank() } ?: message
            _uiState.update {
                it.copy(
                    fallbackBannerMessage = "${state.activeEngine.displayName} could not play ($reasonLabel) — switched to ${fallbackEngine.displayName}",
                )
            }
            startEngine(
                engine = fallbackEngine,
                decoderPref = currentDecoderPref,
                positionMs = snapshot.positionMs,
                playWhenReady = snapshot.playWhenReady,
                hasAttemptedFallback = true,
            )
        } else {
            val detail = CodecFallbackPolicy.buildBothEnginesFailedDetail(
                inspection = state.inspection,
                media3Error = exoLastError,
                libVlcError = vlcLastError,
            )
            _uiState.update {
                it.copy(
                    isPreparing = false,
                    isBuffering = false,
                    isSeeking = false,
                    isPlaying = false,
                    fatalErrorTitle = "Cannot Play Video Format",
                    fatalErrorDetail = detail,
                )
            }
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (isReleased) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (!isReleased) block()
        } else {
            mainHandler.post {
                if (!isReleased) block()
            }
        }
    }
}
