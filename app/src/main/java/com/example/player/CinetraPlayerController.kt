package com.example.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Single-core playback controller for Cinetra Player (libmpv/FFmpeg).
 *
 * Responsibilities:
 * - Owns the single [CinetraMpvEngine] instance and [AudioFocusHelper].
 * - Serializes lifecycle operations and strictly discards stale native callbacks via [generationId].
 * - Coordinates seek settling (`SeekCoordinatorState`) so dragging to 10:00/20:00 never snaps back to 0.
 * - Handles one automatic hardware -> software decode fallback INSIDE the same libmpv core
 *   on MediaCodec initialization/decode failure (no second engine, no infinite retry loop).
 * - Persists progress periodically and on pause/seek/Back/lifecycle/completion.
 * - Applies live [SubtitleStyleSettings] and per-file subtitle delay immediately without reload.
 */
class CinetraPlayerController(
    context: Context,
    private val settingsProvider: () -> PlayerSettingsState,
    private val onProgressUpdate: (item: UniversalPlaybackItem, positionMs: Long, durationMs: Long, explicitSeekToStart: Boolean, completedEvent: Boolean, allowNaturalCompletion: Boolean) -> Unit,
    private val onPlaybackCompleted: (item: UniversalPlaybackItem) -> Unit,
    private val onScaleModePersisted: (VideoScaleMode) -> Unit = {},
) : CinetraEngineSink {

    companion object {
        private const val TAG = "CinetraPlayerCtrl"
        private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
        private const val SEEK_DEBOUNCE_TICK_MS = 400L
        private const val CONTROLS_INSET_CLEARANCE_DEFAULT = false
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(CinetraPlayerUiState())
    val uiState: StateFlow<CinetraPlayerUiState> = _uiState.asStateFlow()

    private val generationCounter = AtomicLong(0L)
    @Volatile
    private var activeGenerationId: Long = 0L
    @Volatile
    private var isReleased = false

    private val audioFocusHelper = AudioFocusHelper(
        context = appContext,
        onPauseRequired = { permanent ->
            if (!isReleased && _uiState.value.isPlaying) {
                wasPausedByFocusLoss = !permanent
                pauseInternal(saveProgress = true)
            }
        },
        onDuckStateChanged = { duck ->
            if (!isReleased) {
                engine?.setDucking(duck)
            }
        },
        onResumeAllowed = {
            if (!isReleased) {
                engine?.setDucking(false)
                if (wasPausedByFocusLoss) {
                    wasPausedByFocusLoss = false
                    play()
                }
            }
        },
    )

    private var engine: CinetraMpvEngine? = null
    private var currentItem: UniversalPlaybackItem? = null
    private var currentSubtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings.DEFAULT
    private var controlsInsetActive: Boolean = CONTROLS_INSET_CLEARANCE_DEFAULT
    private var currentSubtitleDelayMs: Long = 0L
    private var pendingAutoAudioSelected = false
    private var pendingAutoSubSelected = false
    private var addedExternalSubUris = mutableSetOf<String>()

    private var seekState = SeekCoordinatorState()
    private var isPausedFlag = true
    private var isBufferingFlag = false
    private var playWhenReady = true
    private var wasPausedByFocusLoss = false
    private var retriedInSoftwareDecode = false
    private var lastSavedAtMs = 0L
    private var lastPersistPosMs = -1L
    private var progressJob: Job? = null
    private var inspectJob: Job? = null
    private var pendingSurface: Triple<Surface, Int, Int>? = null
    private var completionFiredForGen: Long = -1L

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun isCurrentGen(gen: Long): Boolean = !isReleased && gen == activeGenerationId

    fun prepare(
        item: UniversalPlaybackItem,
        initialSubtitleDelayMs: Long = 0L,
        initialSubtitleStyle: SubtitleStyleSettings = settingsProvider().subtitleStyle,
        autoPlay: Boolean = settingsProvider().autoplayOnOpen,
    ) {
        if (isReleased) return
        val settings = settingsProvider()
        val gen = generationCounter.incrementAndGet()
        activeGenerationId = gen
        currentItem = item
        currentSubtitleStyle = initialSubtitleStyle.sanitized()
        currentSubtitleDelayMs = CinetraSubtitleMapper.clampDelayMs(initialSubtitleDelayMs)
        val initialAudioDelayMs = settings.defaultAudioSyncMs.coerceIn(-10_000L, 10_000L)
        playWhenReady = autoPlay
        isPausedFlag = !autoPlay
        isBufferingFlag = autoPlay
        retriedInSoftwareDecode = false
        pendingAutoAudioSelected = false
        pendingAutoSubSelected = false
        addedExternalSubUris.clear()
        wasPausedByFocusLoss = false
        completionFiredForGen = -1L
        lastSavedAtMs = 0L
        lastPersistPosMs = -1L

        val startPosMs = PlaybackProgressPolicy.resolveResumePosition(
            savedPositionMs = item.initialPositionMs,
            durationMs = item.durationMs,
            resumeEnabled = settings.resumePlayback,
        )
        seekState = if (startPosMs > 0L) {
            PlaybackProgressPolicy.startSeek(startPosMs, item.durationMs, SystemClock.elapsedRealtime())
        } else {
            SeekCoordinatorState()
        }

        val metered = DataSaverQualityPolicy.isMeteredNetwork(appContext)
        val capActive = DataSaverQualityPolicy.shouldApplyDataSaverCap(
            dataSaverEnabled = settings.dataSaverEnabled,
            isMeteredConnection = metered,
            isLocalOffline = item.isLocalOffline,
        )

        _uiState.value = CinetraPlayerUiState(
            playbackState = CinetraPlayerStateMachine.onPrepareStarted(),
            decoderPreference = settings.decoderPreference,
            activeHwdecLabel = when (settings.decoderPreference) {
                DecoderPreference.SOFTWARE -> "Software"
                DecoderPreference.HARDWARE -> "Hardware"
                DecoderPreference.AUTOMATIC -> "Auto"
            },
            isUsingSoftwareFallback = settings.decoderPreference == DecoderPreference.SOFTWARE,
            isPreparing = true,
            isPlaying = false,
            isBuffering = autoPlay,
            isSeeking = false,
            currentPositionMs = startPosMs,
            durationMs = item.durationMs.coerceAtLeast(0L),
            normalSpeed = settings.defaultPlaybackSpeed,
            activeSpeed = settings.defaultPlaybackSpeed,
            scaleMode = settings.defaultScaleMode,
            externalSubtitles = item.externalSubtitles,
            audioDelayMs = initialAudioDelayMs,
            subtitleDelayMs = currentSubtitleDelayMs,
            audioBoostPercent = settings.safeAudioBoostPercent.coerceIn(0, 50),
            serverOptions = item.serverOptions,
            activeServerIndex = item.activeServerIndex.coerceIn(0, (item.serverOptions.size - 1).coerceAtLeast(0)),
            isDataSaverActive = capActive,
            isMeteredConnection = metered,
            infoBannerMessage = if (capActive) "Data Saver: 720p cap on mobile network" else null,
        )

        val mpvEngine = engine ?: CinetraMpvEngine(appContext, this).also { engine = it }
        val initialized = mpvEngine.initialize(
            generationId = gen,
            decoderPreference = settings.decoderPreference,
            subtitleSettings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
        )
        if (!initialized) {
            handleFatalError(
                gen = gen,
                errorCode = -1,
                rawMessage = "Failed to initialize native playback engine.",
            )
            return
        }

        // Attach surface if the view was already created before prepare()
        pendingSurface?.let { (surf, w, h) ->
            if (surf.isValid) mpvEngine.attachSurface(surf, w, h)
        }

        mpvEngine.setScaleMode(settings.defaultScaleMode)
        mpvEngine.setHlsMaxBitrate(if (capActive) DataSaverQualityPolicy.DATA_SAVER_MAX_HLS_BITRATE_BPS else null)
        mpvEngine.setSafeBoost(settings.safeAudioBoostPercent)
        if (initialAudioDelayMs != 0L) {
            mpvEngine.setAudioDelayMs(initialAudioDelayMs)
        }
        if (autoPlay) {
            audioFocusHelper.requestFocus()
        }

        mpvEngine.load(
            generationId = gen,
            uri = item.uri,
            startPositionMs = startPosMs,
            playWhenReady = autoPlay,
            speed = settings.defaultPlaybackSpeed,
            httpHeaders = item.httpHeaders,
            externalSubtitles = item.externalSubtitles,
            decoderPreference = settings.decoderPreference,
        )

        // Inspect container/codec metadata in background so format info & error cards are accurate
        inspectJob?.cancel()
        inspectJob = scope.launch {
            val inspection = withContext(Dispatchers.IO) {
                runCatching { MediaCapabilityInspector.inspect(appContext, item.uri, item.knownMimeType) }.getOrNull()
            }
            if (isCurrentGen(gen) && inspection != null) {
                _uiState.update { state ->
                    val dur = if (state.durationMs > 0L) state.durationMs else inspection.durationMs
                    state.copy(
                        inspection = inspection,
                        durationMs = dur,
                        videoWidth = if (state.videoWidth > 0) state.videoWidth else inspection.width,
                        videoHeight = if (state.videoHeight > 0) state.videoHeight else inspection.height,
                    )
                }
            }
        }

        startProgressTicker(gen)
        Log.i(TAG, "prepare() gen=$gen type=${item.mediaType} startMs=$startPosMs")
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        if (isReleased) return
        pendingSurface = Triple(surface, width, height)
        engine?.attachSurface(surface, width, height)
    }

    fun surfaceChanged(width: Int, height: Int) {
        if (isReleased) return
        val existing = pendingSurface
        if (existing != null) {
            pendingSurface = Triple(existing.first, width, height)
        }
        engine?.surfaceChanged(width, height)
    }

    fun detachSurface() {
        pendingSurface = null
        engine?.detachSurface()
    }

    fun play() {
        if (isReleased) return
        val state = _uiState.value
        if (state.playbackState == CinetraPlaybackState.ENDED) {
            seekTo(0L)
        }
        if (state.playbackState == CinetraPlaybackState.ERROR) {
            retry()
            return
        }
        playWhenReady = true
        isPausedFlag = false
        audioFocusHelper.requestFocus()
        engine?.play()
        _uiState.update {
            it.copy(
                isPlaying = true,
                playbackState = CinetraPlayerStateMachine.onPauseChanged(it.playbackState, paused = false, buffering = isBufferingFlag, isSeeking = it.isSeeking),
            )
        }
    }

    fun pause() {
        pauseInternal(saveProgress = true)
    }

    private fun pauseInternal(saveProgress: Boolean) {
        if (isReleased) return
        playWhenReady = false
        isPausedFlag = true
        engine?.pause()
        _uiState.update {
            it.copy(
                isPlaying = false,
                playbackState = CinetraPlayerStateMachine.onPauseChanged(it.playbackState, paused = true, buffering = isBufferingFlag, isSeeking = it.isSeeking),
            )
        }
        if (saveProgress) {
            persistCurrentProgress(explicitSeekToStart = seekState.explicitSeekToStart, allowNaturalCompletion = false)
        }
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pause() else play()
    }

    fun seekTo(targetMs: Long, exact: Boolean = true) {
        if (isReleased) return
        val duration = _uiState.value.durationMs
        val clamped = PlaybackProgressPolicy.clampSeekTarget(targetMs, duration)
        val now = SystemClock.elapsedRealtime()
        seekState = PlaybackProgressPolicy.startSeek(clamped, duration, now)
        _uiState.update {
            it.copy(
                currentPositionMs = clamped,
                isSeeking = true,
                playbackState = CinetraPlayerStateMachine.onSeekStarted(it.playbackState),
                seekWarningMessage = null,
            )
        }
        engine?.seekTo(clamped, exact = exact)
        persistCurrentProgress(
            overridePositionMs = clamped,
            explicitSeekToStart = seekState.explicitSeekToStart,
            allowNaturalCompletion = false,
        )
    }

    fun seekBy(deltaMs: Long) {
        val base = seekState.pendingTargetMs ?: _uiState.value.currentPositionMs
        seekTo(base + deltaMs)
    }

    fun retry() {
        val item = currentItem ?: return
        val resumePos = (seekState.pendingTargetMs ?: _uiState.value.currentPositionMs).coerceAtLeast(0L)
        val retryItem = item.copy(initialPositionMs = resumePos)
        prepare(
            item = retryItem,
            initialSubtitleDelayMs = currentSubtitleDelayMs,
            initialSubtitleStyle = currentSubtitleStyle,
            autoPlay = true,
        )
    }

    fun setNormalSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
        _uiState.update { state ->
            val active = if (state.isLongPressBoostActive) state.activeSpeed else clamped
            state.copy(normalSpeed = clamped, activeSpeed = active)
        }
        if (!_uiState.value.isLongPressBoostActive) {
            engine?.setSpeed(clamped)
        }
    }

    fun setLongPressSpeedActive(active: Boolean, boostSpeed: Float = settingsProvider().longPressSpeed) {
        val safeBoost = boostSpeed.coerceIn(1.5f, 3.0f)
        val normal = _uiState.value.normalSpeed
        val target = if (active) safeBoost else normal
        _uiState.update { it.copy(isLongPressBoostActive = active, activeSpeed = target) }
        engine?.setSpeed(target)
    }

    fun setScaleMode(mode: VideoScaleMode) {
        _uiState.update { it.copy(scaleMode = mode) }
        engine?.setScaleMode(mode)
        onScaleModePersisted(mode)
    }

    fun cycleScaleMode() {
        val modes = VideoScaleMode.entries
        val next = modes[(modes.indexOf(_uiState.value.scaleMode) + 1) % modes.size]
        setScaleMode(next)
    }

    fun setDataSaverActiveOverride(enabled: Boolean) {
        val item = currentItem
        val metered = DataSaverQualityPolicy.isMeteredNetwork(appContext)
        val active = DataSaverQualityPolicy.shouldApplyDataSaverCap(
            dataSaverEnabled = enabled,
            isMeteredConnection = metered,
            isLocalOffline = item?.isLocalOffline ?: true,
        )
        engine?.setHlsMaxBitrate(if (active) DataSaverQualityPolicy.DATA_SAVER_MAX_HLS_BITRATE_BPS else null)
        _uiState.update {
            it.copy(
                isDataSaverActive = active,
                infoBannerMessage = if (active) "Data Saver enabled (720p max)" else "Data Saver cap lifted",
            )
        }
        if (active) {
            val cappedTrack = DataSaverQualityPolicy.chooseDataSaverVideoTrack(_uiState.value.videoTracks)
            if (cappedTrack != null && !cappedTrack.isSelected) {
                selectVideoTrack(cappedTrack.index)
            }
        }
    }

    fun switchServer(index: Int): Boolean {
        val item = currentItem ?: return false
        val servers = item.serverOptions
        val option = servers.getOrNull(index) ?: return false
        if (option.embedMode) return false
        val resumePos = (seekState.pendingTargetMs ?: _uiState.value.currentPositionMs).coerceAtLeast(0L)
        val nextItem = item.copy(
            uri = Uri.parse(option.url),
            initialPositionMs = resumePos,
            activeServerIndex = index,
        )
        prepare(
            item = nextItem,
            initialSubtitleDelayMs = currentSubtitleDelayMs,
            initialSubtitleStyle = currentSubtitleStyle,
            autoPlay = true,
        )
        _uiState.update {
            it.copy(infoBannerMessage = "Switched to ${option.label} (${option.quality})")
        }
        return true
    }

    fun getCurrentVolumeRatio(): Float = audioFocusHelper.getCurrentVolumeRatio()

    fun setVolumeRatio(ratio: Float): Float = audioFocusHelper.setVolumeRatio(ratio)

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = next) }
        engine?.setMuted(next)
    }

    fun setSafeAudioBoost(percent: Int) {
        val clamped = percent.coerceIn(0, 50)
        _uiState.update { it.copy(audioBoostPercent = clamped) }
        engine?.setSafeBoost(clamped)
    }

    fun setDecoderPreference(pref: DecoderPreference) {
        retriedInSoftwareDecode = pref == DecoderPreference.SOFTWARE
        _uiState.update {
            it.copy(
                decoderPreference = pref,
                isUsingSoftwareFallback = pref == DecoderPreference.SOFTWARE,
                activeHwdecLabel = when (pref) {
                    DecoderPreference.SOFTWARE -> "Software"
                    DecoderPreference.HARDWARE -> "Hardware"
                    DecoderPreference.AUTOMATIC -> "Auto"
                },
            )
        }
        engine?.setDecoderPreference(pref)
    }

    fun selectVideoTrack(trackId: Int) {
        engine?.selectVideoTrack(trackId)
        _uiState.update { state ->
            state.copy(
                videoTracks = state.videoTracks.map { it.copy(isSelected = it.index == trackId) },
            )
        }
    }

    fun selectAudioTrack(trackId: Int) {
        engine?.selectAudioTrack(trackId)
        _uiState.update { state ->
            state.copy(
                audioTracks = state.audioTracks.map { it.copy(isSelected = it.index == trackId) },
            )
        }
    }

    fun selectSubtitleTrack(trackId: Int?) {
        engine?.selectSubtitleTrack(trackId)
        _uiState.update { state ->
            val updated = state.subtitleTracks.map { it.copy(isSelected = trackId != null && it.index == trackId) }
            state.copy(subtitleTracks = updated)
        }
        val activeCodec = _uiState.value.subtitleTracks.firstOrNull { it.isSelected }?.codec
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeCodec,
        )
    }

    fun importExternalSubtitle(spec: ExternalSubtitleSpec) {
        addedExternalSubUris += spec.uri.toString()
        _uiState.update { state ->
            val next = (state.externalSubtitles + spec).distinctBy { it.uri.toString() }
            state.copy(externalSubtitles = next)
        }
        engine?.addExternalSubtitle(spec, autoSelect = true)
    }

    fun setAudioDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        _uiState.update { it.copy(audioDelayMs = clamped) }
        engine?.setAudioDelayMs(clamped)
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        val clamped = CinetraSubtitleMapper.clampDelayMs(delayMs)
        currentSubtitleDelayMs = clamped
        _uiState.update { it.copy(subtitleDelayMs = clamped) }
        val activeCodec = _uiState.value.subtitleTracks.firstOrNull { it.isSelected }?.codec
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeCodec,
        )
    }

    fun applySubtitleStyle(style: SubtitleStyleSettings) {
        currentSubtitleStyle = style.sanitized()
        val activeCodec = _uiState.value.subtitleTracks.firstOrNull { it.isSelected }?.codec
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeCodec,
        )
    }

    fun setSubtitleControlsInsetActive(active: Boolean) {
        if (controlsInsetActive == active) return
        controlsInsetActive = active
        val activeCodec = _uiState.value.subtitleTracks.firstOrNull { it.isSelected }?.codec
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeCodec,
        )
    }

    fun saveProgressNow() {
        persistCurrentProgress(
            explicitSeekToStart = seekState.explicitSeekToStart,
            allowNaturalCompletion = false,
        )
    }

    fun clearInfoBanner() {
        _uiState.update { it.copy(infoBannerMessage = null) }
    }

    fun onLifecyclePause() {
        if (isReleased) return
        persistCurrentProgress(
            explicitSeekToStart = seekState.explicitSeekToStart,
            allowNaturalCompletion = false,
        )
    }

    fun release() {
        if (isReleased) return
        persistCurrentProgress(
            explicitSeekToStart = seekState.explicitSeekToStart,
            allowNaturalCompletion = false,
        )
        isReleased = true
        activeGenerationId = -1L
        progressJob?.cancel()
        inspectJob?.cancel()
        scope.cancel()
        audioFocusHelper.abandonFocus()
        engine?.release()
        engine = null
        pendingSurface = null
        Log.i(TAG, "Controller released")
    }

    private fun startProgressTicker(gen: Long) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isCurrentGen(gen)) {
                delay(SEEK_DEBOUNCE_TICK_MS)
                val now = SystemClock.elapsedRealtime()
                val state = _uiState.value
                // Expire stuck seek state gracefully
                if (seekState.isSettling && (now - seekState.requestedAtMs) >= PlaybackProgressPolicy.SEEK_SETTLE_TIMEOUT_MS) {
                    val reported = engine?.currentPositionMs() ?: state.currentPositionMs
                    val res = PlaybackProgressPolicy.resolvePositionUpdate(
                        reportedPositionMs = reported,
                        isPreparing = state.isPreparing,
                        seekState = seekState,
                        nowMs = now,
                    )
                    seekState = res.nextSeekState
                    _uiState.update {
                        it.copy(
                            currentPositionMs = res.effectivePositionMs,
                            isSeeking = seekState.isSettling,
                            playbackState = CinetraPlayerStateMachine.onSeekSettled(isPausedFlag, isBufferingFlag),
                        )
                    }
                }
                // Periodic progress persistence while playing
                if (_uiState.value.isPlaying && (now - lastSavedAtMs) >= PROGRESS_SAVE_INTERVAL_MS) {
                    persistCurrentProgress(
                        explicitSeekToStart = seekState.explicitSeekToStart,
                        allowNaturalCompletion = true,
                    )
                }
            }
        }
    }

    private fun persistCurrentProgress(
        overridePositionMs: Long? = null,
        explicitSeekToStart: Boolean = false,
        completedEvent: Boolean = false,
        allowNaturalCompletion: Boolean = true,
    ) {
        val item = currentItem ?: return
        val state = _uiState.value
        val pos = (overridePositionMs ?: seekState.pendingTargetMs ?: state.currentPositionMs).coerceAtLeast(0L)
        val dur = state.durationMs.coerceAtLeast(item.durationMs)
        if (!completedEvent && !explicitSeekToStart && pos == lastPersistPosMs && dur > 0L) return
        lastSavedAtMs = SystemClock.elapsedRealtime()
        lastPersistPosMs = pos
        onProgressUpdate(item, pos, dur, explicitSeekToStart, completedEvent, allowNaturalCompletion)
    }

    private fun triggerSoftwareDecodeFallback(gen: Long, reason: String) {
        if (!isCurrentGen(gen) || retriedInSoftwareDecode) return
        val item = currentItem ?: return
        retriedInSoftwareDecode = true
        val resumePos = (seekState.pendingTargetMs ?: _uiState.value.currentPositionMs).coerceAtLeast(0L)
        Log.w(TAG, "HW decode issue detected ($reason); falling back to SW decode inside libmpv at ${resumePos}ms")
        _uiState.update {
            it.copy(
                activeHwdecLabel = "Software",
                isUsingSoftwareFallback = true,
                infoBannerMessage = "Switched to software decoding for compatibility.",
            )
        }
        val nextGen = generationCounter.incrementAndGet()
        activeGenerationId = nextGen
        seekState = if (resumePos > 0L) {
            PlaybackProgressPolicy.startSeek(resumePos, _uiState.value.durationMs, SystemClock.elapsedRealtime())
        } else {
            SeekCoordinatorState()
        }
        val mpvEngine = engine ?: return
        mpvEngine.setDecoderPreference(DecoderPreference.SOFTWARE)
        mpvEngine.load(
            generationId = nextGen,
            uri = item.uri,
            startPositionMs = resumePos,
            playWhenReady = playWhenReady,
            speed = _uiState.value.normalSpeed,
            httpHeaders = item.httpHeaders,
            externalSubtitles = _uiState.value.externalSubtitles,
            decoderPreference = DecoderPreference.SOFTWARE,
        )
        startProgressTicker(nextGen)
    }

    private fun handleFatalError(gen: Long, errorCode: Int, rawMessage: String?) {
        if (!isCurrentGen(gen)) return
        val item = currentItem
        val friendly = CinetraErrorMapper.map(
            errorCode = errorCode,
            rawMessage = rawMessage,
            inspection = _uiState.value.inspection,
            isLocalOffline = item?.isLocalOffline ?: true,
            decoderFallbackAttempted = retriedInSoftwareDecode,
        )
        Log.e(TAG, "Fatal playback error (gen=$gen, code=$errorCode): ${friendly.title}")
        audioFocusHelper.abandonFocus()
        _uiState.update {
            it.copy(
                playbackState = CinetraPlayerStateMachine.onFatalError(),
                isPreparing = false,
                isPlaying = false,
                isBuffering = false,
                isSeeking = false,
                fatalErrorTitle = friendly.title,
                fatalErrorDetail = friendly.detail,
            )
        }
    }

    // --- CinetraEngineSink (arrives on native mpv event thread -> marshal to main) ---

    override fun onFileLoaded(generationId: Long, durationMs: Long) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val item = currentItem
        _uiState.update { state ->
            val effectiveDur = if (durationMs > 0L) durationMs else state.durationMs
            state.copy(
                isPreparing = false,
                durationMs = effectiveDur,
                playbackState = CinetraPlayerStateMachine.onFileLoaded(playWhenReady),
                fatalErrorTitle = null,
                fatalErrorDetail = null,
            )
        }
        // Re-apply subtitle style & ensure item external subs are attached
        val activeCodec = _uiState.value.subtitleTracks.firstOrNull { it.isSelected }?.codec
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeCodec,
        )
        item?.externalSubtitles?.forEach { spec ->
            val key = spec.uri.toString()
            if (key !in addedExternalSubUris) {
                addedExternalSubUris += key
                engine?.addExternalSubtitle(spec, autoSelect = false)
            }
        }
    }

    override fun onPlaybackRestart(generationId: Long) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val now = SystemClock.elapsedRealtime()
        if (seekState.isSettling) {
            val reported = engine?.currentPositionMs() ?: _uiState.value.currentPositionMs
            val res = PlaybackProgressPolicy.resolvePositionUpdate(
                reportedPositionMs = reported,
                isPreparing = false,
                seekState = seekState,
                nowMs = now,
            )
            seekState = res.nextSeekState
        }
        _uiState.update {
            it.copy(
                isPreparing = false,
                isSeeking = seekState.isSettling,
                playbackState = CinetraPlayerStateMachine.onSeekSettled(isPausedFlag, isBufferingFlag),
            )
        }
    }

    override fun onEndFile(generationId: Long, reason: Int, errorCode: Int, errorMessage: String?) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        when (reason) {
            CinetraMpvEngine.END_FILE_REASON_EOF -> {
                if (completionFiredForGen == generationId) return@runOnMain
                completionFiredForGen = generationId
                val dur = _uiState.value.durationMs
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isSeeking = false,
                        isPreparing = false,
                        currentPositionMs = if (dur > 0L) dur else it.currentPositionMs,
                        playbackState = CinetraPlayerStateMachine.onPlaybackEnded(),
                    )
                }
                persistCurrentProgress(
                    overridePositionMs = dur,
                    explicitSeekToStart = false,
                    completedEvent = true,
                    allowNaturalCompletion = true,
                )
                currentItem?.let(onPlaybackCompleted)
            }
            CinetraMpvEngine.END_FILE_REASON_ERROR -> {
                if (!retriedInSoftwareDecode &&
                    settingsProvider().decoderPreference != DecoderPreference.SOFTWARE &&
                    (errorMessage?.contains("decoder", ignoreCase = true) == true ||
                        errorMessage?.contains("codec", ignoreCase = true) == true)
                ) {
                    triggerSoftwareDecodeFallback(generationId, "end-file-decoder-error")
                } else {
                    val servers = currentItem?.serverOptions.orEmpty()
                    val currentIdx = _uiState.value.activeServerIndex
                    val nextDirectIdx = ((currentIdx + 1) until servers.size)
                        .firstOrNull { !servers[it].embedMode }
                    if (nextDirectIdx != null) {
                        val nextOption = servers[nextDirectIdx]
                        Log.w(TAG, "Server ${currentIdx + 1} failed; auto-switching to ${nextOption.label}")
                        switchServer(nextDirectIdx)
                    } else {
                        handleFatalError(generationId, errorCode, errorMessage)
                    }
                }
            }
            else -> {
                // STOP / QUIT / REDIRECT handled gracefully without error card
            }
        }
    }

    override fun onPauseChanged(generationId: Long, paused: Boolean) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        isPausedFlag = paused
        _uiState.update {
            it.copy(
                isPlaying = !paused && !it.isPreparing && it.playbackState != CinetraPlaybackState.ERROR && it.playbackState != CinetraPlaybackState.ENDED,
                playbackState = CinetraPlayerStateMachine.onPauseChanged(it.playbackState, paused, isBufferingFlag, it.isSeeking),
            )
        }
    }

    override fun onBufferingChanged(generationId: Long, buffering: Boolean, cacheBufferingPercent: Int) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        isBufferingFlag = buffering
        _uiState.update {
            it.copy(
                isBuffering = buffering,
                playbackState = CinetraPlayerStateMachine.onBufferingChanged(it.playbackState, buffering, isPausedFlag, it.isSeeking),
            )
        }
    }

    override fun onPositionChanged(
        generationId: Long,
        positionMs: Long,
        durationMs: Long,
        demuxerCacheEndMs: Long,
    ) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val now = SystemClock.elapsedRealtime()
        val state = _uiState.value
        val effectiveDur = if (durationMs > 0L) durationMs else state.durationMs
        val res = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = positionMs,
            isPreparing = state.isPreparing,
            seekState = seekState,
            nowMs = now,
        )
        seekState = res.nextSeekState
        val buffered = demuxerCacheEndMs.coerceAtLeast(res.effectivePositionMs)
            .let { if (effectiveDur > 0L) it.coerceAtMost(effectiveDur) else it }
        _uiState.update {
            it.copy(
                currentPositionMs = res.effectivePositionMs,
                bufferedPositionMs = buffered,
                durationMs = effectiveDur,
                isSeeking = seekState.isSettling,
                playbackState = if (it.isSeeking && !seekState.isSettling) {
                    CinetraPlayerStateMachine.onSeekSettled(isPausedFlag, isBufferingFlag)
                } else {
                    it.playbackState
                },
            )
        }
    }

    override fun onVideoParamsChanged(
        generationId: Long,
        width: Int,
        height: Int,
        codec: String?,
        fps: Float,
        hwdecCurrent: String?,
    ) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val hwLabel = when {
            hwdecCurrent.isNullOrBlank() || hwdecCurrent.equals("no", ignoreCase = true) -> "Software (FFmpeg)"
            hwdecCurrent.contains("mediacodec", ignoreCase = true) -> "Hardware (MediaCodec)"
            else -> hwdecCurrent
        }
        val usingSw = hwdecCurrent.isNullOrBlank() || hwdecCurrent.equals("no", ignoreCase = true)
        _uiState.update {
            it.copy(
                videoWidth = if (width > 0) width else it.videoWidth,
                videoHeight = if (height > 0) height else it.videoHeight,
                videoCodecLabel = codec?.uppercase() ?: it.videoCodecLabel,
                videoFps = if (fps > 0f) fps else it.videoFps,
                activeHwdecLabel = hwLabel,
                isUsingSoftwareFallback = usingSw,
            )
        }
    }

    override fun onAudioParamsChanged(
        generationId: Long,
        codec: String?,
        channelCount: Int,
        sampleRate: Int,
    ) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        _uiState.update {
            it.copy(
                audioCodecLabel = codec?.uppercase() ?: it.audioCodecLabel,
                audioChannelCount = if (channelCount > 0) channelCount else it.audioChannelCount,
                audioSampleRate = if (sampleRate > 0) sampleRate else it.audioSampleRate,
            )
        }
    }

    override fun onTracksChanged(
        generationId: Long,
        videoTracks: List<UnifiedTrackInfo>,
        audioTracks: List<UnifiedTrackInfo>,
        subtitleTracks: List<UnifiedTrackInfo>,
    ) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val settings = settingsProvider()

        if (!pendingAutoAudioSelected && audioTracks.size > 1) {
            pendingAutoAudioSelected = true
            val preferred = CinetraTrackSelector.choosePreferredAudioTrack(audioTracks, settings.preferredAudioLanguage)
            if (preferred != null && !preferred.isSelected) {
                engine?.selectAudioTrack(preferred.index)
            }
        }
        if (!pendingAutoSubSelected && subtitleTracks.isNotEmpty()) {
            pendingAutoSubSelected = true
            val shouldAutoEnable = settings.subtitlesDefaultEnabled
            val chosen = if (shouldAutoEnable) {
                CinetraTrackSelector.chooseInitialSubtitleTrack(subtitleTracks, settings.autoDetectSubtitles)
            } else {
                null
            }
            if (chosen == null) {
                engine?.selectSubtitleTrack(null)
            } else if (!chosen.isSelected) {
                engine?.selectSubtitleTrack(chosen.index)
            }
        }

        val activeSubCodec = if (settings.subtitlesDefaultEnabled) {
            subtitleTracks.firstOrNull { it.isSelected }?.codec
        } else {
            null
        }
        engine?.applySubtitleStyle(
            settings = currentSubtitleStyle,
            controlsInsetActive = controlsInsetActive,
            subtitleDelayMs = currentSubtitleDelayMs,
            activeTrackCodec = activeSubCodec,
        )

        val item = currentItem
        val metered = DataSaverQualityPolicy.isMeteredNetwork(appContext)
        val capActive = DataSaverQualityPolicy.shouldApplyDataSaverCap(
            dataSaverEnabled = settings.dataSaverEnabled,
            isMeteredConnection = metered,
            isLocalOffline = item?.isLocalOffline ?: true,
        )
        if (capActive && videoTracks.size > 1) {
            val capped = DataSaverQualityPolicy.chooseDataSaverVideoTrack(videoTracks)
            if (capped != null && !capped.isSelected) {
                engine?.selectVideoTrack(capped.index)
            }
        } else if (videoTracks.size > 1) {
            val targetH = settings.defaultQuality.targetHeight
            if (targetH != null) {
                val matchedQualityTrack = CinetraTrackSelector.filterSelectableVideoTracks(videoTracks)
                    .filter { it.height > 0 }
                    .sortedByDescending { it.height }
                    .firstOrNull { it.height <= targetH }
                    ?: CinetraTrackSelector.filterSelectableVideoTracks(videoTracks).minByOrNull { it.height }
                if (matchedQualityTrack != null && !matchedQualityTrack.isSelected) {
                    engine?.selectVideoTrack(matchedQualityTrack.index)
                }
            }
        }

        _uiState.update {
            it.copy(
                videoTracks = videoTracks,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                isDataSaverActive = capActive,
            )
        }
    }

    override fun onLogWarningOrError(generationId: Long, level: Int, prefix: String, text: String) = runOnMain {
        if (!isCurrentGen(generationId)) return@runOnMain
        val settings = settingsProvider()
        if (CinetraErrorMapper.shouldRetryInSoftwareDecode(prefix, text, settings.decoderPreference, retriedInSoftwareDecode)) {
            triggerSoftwareDecodeFallback(generationId, "$prefix:log")
        }
    }
}
