package com.example.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toRect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.theme.CinetraTheme
import com.example.player.CinetraPlayerController
import com.example.player.ExternalSubtitleSpec
import com.example.player.MediaFormatCatalog
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.player.SubtitleStyleSettings
import com.example.player.UniversalPlaybackItem
import com.example.player.VideoScaleMode
import com.example.ui.tour.CinetraCoachMarkOverlay
import com.example.ui.tour.CinetraTourEngine
import com.example.ui.tour.LocalTourAnchors
import com.example.ui.tour.PlayerTourAvailability
import com.example.ui.tour.TourAnchorRegistry
import com.example.ui.tour.TourSessionState
import com.example.ui.tour.TourTransitionResult
import kotlinx.coroutines.delay
import java.util.Locale

private enum class ActivePlayerDialog {
    NONE,
    SUBTITLES,
    AUDIO,
    SPEED,
    SETTINGS,
}

@Composable
fun CinetraUniversalPlayerScreen(
    item: UniversalPlaybackItem,
    settings: PlayerSettingsState,
    isInPipMode: Boolean = false,
    initialSubtitleDelayMs: Long = 0L,
    onSaveProgress: (
        item: UniversalPlaybackItem,
        positionMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean,
        completed: Boolean,
    ) -> Unit,
    onSelectNextItem: (UniversalPlaybackItem) -> Unit,
    onUpdateDecoder: (com.example.player.DecoderPreference) -> Unit = {},
    onUpdateLongPressSpeed: (Float) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onResetSubtitleStyle: () -> Unit,
    onSavePerFileSubtitleDelay: (item: UniversalPlaybackItem, delayMs: Long) -> Unit = { _, _ -> },
    onUpdateDefaultScaleMode: (VideoScaleMode) -> Unit = {},
    onUpdateDataSaver: (Boolean) -> Unit = {},
    onSwitchToEmbedServer: ((PlaybackServerOption) -> Unit)? = null,
    onMinimizeToMiniPlayer: ((UniversalPlaybackItem, Long) -> Unit)? = null,
    playerTourSeenV187: Boolean = true,
    playerTourPrefsLoaded: Boolean = false,
    forceReplayPlayerTour: Boolean = false,
    onMarkPlayerTourSeen: () -> Unit = {},
    onReplayPlayerTourConsumed: () -> Unit = {},
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    val latestSettings by rememberUpdatedState(settings)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnSelectNext by rememberUpdatedState(onSelectNextItem)
    val latestOnScaleModePersisted by rememberUpdatedState(onUpdateDefaultScaleMode)

    val controller = remember(context) {
        CinetraPlayerController(
            context = context,
            settingsProvider = { latestSettings },
            onProgressUpdate = { itemArg, pos, dur, explicitStart, done, _ ->
                latestOnSaveProgress(itemArg, pos, dur, explicitStart, done)
            },
            onPlaybackCompleted = { finishedItem ->
                if (latestSettings.autoplayNext) {
                    val list = finishedItem.playlist
                    val idx = list.indexOfFirst { it.playbackId == finishedItem.playbackId }
                    if (idx >= 0 && idx + 1 < list.size) {
                        latestOnSelectNext(list[idx + 1])
                    }
                }
            },
            onScaleModePersisted = { mode -> latestOnScaleModePersisted(mode) },
        )
    }
    val uiState by controller.uiState.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var hudInteractionNonce by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var activeDialog by remember { mutableStateOf(ActivePlayerDialog.NONE) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }
    val tourRegistry = remember { TourAnchorRegistry() }
    var playerTourSession by remember { mutableStateOf(TourSessionState()) }
    var wasPlayingBeforeTour by remember { mutableStateOf(false) }
    var autoPlayerTourTriggered by remember { mutableStateOf(false) }

    var isLandscape by remember(settings.orientationPreference) {
        mutableStateOf(settings.orientationPreference == ScreenOrientationPref.LANDSCAPE)
    }
    var useAutoSensor by remember(settings.orientationPreference, settings.rotationLockEnabled) {
        mutableStateOf(!settings.rotationLockEnabled && settings.orientationPreference == ScreenOrientationPref.AUTO_SENSOR)
    }

    val canEnterPip = settings.pipEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null
    val enterPip: () -> Unit = {
        if (canEnterPip && activity != null) {
            hudInteractionNonce++
            controller.setLongPressSpeedActive(false)
            runCatching {
                activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build())
            }
        }
    }

    val nextPlaylistItem = remember(item.playbackId, item.playlist) {
        val list = item.playlist
        val idx = list.indexOfFirst { it.playbackId == item.playbackId }
        if (idx >= 0 && idx + 1 < list.size) list[idx + 1] else null
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    subUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = queryDisplayName(context, subUri) ?: "External Subtitle"
            val mime = MediaFormatCatalog.mimeTypeForSubtitleName(label)
            controller.importExternalSubtitle(
                ExternalSubtitleSpec(uri = subUri, label = label, mimeType = mime),
            )
        }
    }

    // Prepare media whenever item changes
    LaunchedEffect(item.playbackId, item.uri) {
        controller.prepare(
            item = item,
            initialSubtitleDelayMs = initialSubtitleDelayMs,
            initialSubtitleStyle = settings.subtitleStyle,
            autoPlay = settings.autoplayOnOpen,
        )
    }

    // Apply live subtitle style updates immediately without restarting playback
    LaunchedEffect(settings.subtitleStyle) {
        controller.applySubtitleStyle(settings.subtitleStyle)
    }

    // Keep subtitles safely above bottom controls while controls are visible
    LaunchedEffect(controlsVisible, isLocked, isInPipMode, uiState.fatalErrorTitle) {
        controller.setSubtitleControlsInsetActive(
            controlsVisible && !isLocked && !isInPipMode && uiState.fatalErrorTitle == null,
        )
    }

    // Sleep Timer Countdown
    LaunchedEffect(sleepTimerMinutes) {
        var remaining = sleepTimerMinutes ?: return@LaunchedEffect
        while (remaining > 0) {
            delay(60_000L)
            remaining--
            sleepTimerMinutes = remaining
        }
        controller.setLongPressSpeedActive(false)
        controller.pause()
        sleepTimerMinutes = null
    }

    // Immersive full-screen & orientation management
    DisposableEffect(view, activity, settings.autoFullscreen) {
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        if (settings.autoFullscreen) {
            insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insets?.show(WindowInsetsCompat.Type.systemBars())
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                act.window?.attributes = act.window?.attributes?.apply {
                    screenBrightness = -1f
                }
            }
        }
    }

    LaunchedEffect(useAutoSensor, isLandscape, settings.rotationLockEnabled) {
        controller.setLongPressSpeedActive(false)
        activity?.requestedOrientation = when {
            useAutoSensor && !settings.rotationLockEnabled -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            isLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Lifecycle safety observer (respects Background Play and PiP)
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                controller.setLongPressSpeedActive(false)
                controller.onLifecyclePause()
                if (!isInPipMode && !latestSettings.backgroundPlayEnabled) {
                    controller.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }

    // Pre-Android 12 PiP auto-enter on home swipe when playing
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        DisposableEffect(activity, uiState.isPlaying, settings.pipEnabled) {
            val act = activity
            if (act != null && act is androidx.activity.ComponentActivity) {
                val hintListener = Runnable {
                    if (latestSettings.pipEnabled && uiState.isPlaying) {
                        controller.setLongPressSpeedActive(false)
                        runCatching {
                            act.enterPictureInPictureMode(PictureInPictureParams.Builder().build())
                        }
                    }
                }
                act.addOnUserLeaveHintListener(hintListener)
                onDispose {
                    act.removeOnUserLeaveHintListener(hintListener)
                }
            } else {
                onDispose {}
            }
        }
    }

    // Auto-hide HUD after 3.5s while playing; never hides while scrubbing, paused, in sheet, in tour, or on error
    LaunchedEffect(
        controlsVisible,
        uiState.isPlaying,
        activeDialog,
        isLocked,
        isScrubbing,
        playerTourSession.isActive,
        uiState.fatalErrorTitle,
        hudInteractionNonce,
    ) {
        if (controlsVisible &&
            uiState.isPlaying &&
            activeDialog == ActivePlayerDialog.NONE &&
            !isScrubbing &&
            !playerTourSession.isActive &&
            uiState.fatalErrorTitle == null
        ) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    val exitOrMinimize: () -> Unit = {
        controller.setLongPressSpeedActive(false)
        controller.saveProgressNow()
        if (settings.miniPlayerEnabled && uiState.isPlaying && onMinimizeToMiniPlayer != null) {
            onMinimizeToMiniPlayer(item, uiState.currentPositionMs)
        }
        onExit()
    }

    BackHandler {
        when {
            activeDialog != ActivePlayerDialog.NONE -> {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            }
            isLocked -> {
                controlsVisible = !controlsVisible
                hudInteractionNonce++
            }
            else -> exitOrMinimize()
        }
    }

    val pipModifier = if (settings.pipEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
        Modifier.onGloballyPositioned { coords ->
            val builder = PictureInPictureParams.Builder()
            val w = uiState.videoWidth
            val h = uiState.videoHeight
            if (w > 0 && h > 0) {
                val rawRatio = w.toFloat() / h.toFloat()
                if (rawRatio in 0.42f..2.38f) {
                    builder.setAspectRatio(Rational(w, h))
                }
            }
            val rect = coords.boundsInWindow().toAndroidRectF().toRect()
            if (!rect.isEmpty) builder.setSourceRectHint(rect)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(settings.pipEnabled && uiState.isPlaying && uiState.fatalErrorTitle == null)
            }
            runCatching { activity.setPictureInPictureParams(builder.build()) }
        }
    } else {
        Modifier
    }

    val density = LocalDensity.current
    var rootWidthDp by remember { mutableStateOf(0.dp) }
    var rootHeightDp by remember { mutableStateOf(0.dp) }

    val startPlayerTour: (Boolean) -> Unit = { replay ->
        val isLikelyLiveM3u8 = item.uri.toString().lowercase(Locale.US).contains(".m3u8") && uiState.durationMs <= 0L
        val availability = PlayerTourAvailability(
            hasSeekBar = !isLikelyLiveM3u8,
            doubleTapSkipEnabled = settings.gestureDoubleTapSkipEnabled,
            brightnessOrVolumeGestureEnabled = settings.gestureBrightnessEnabled || settings.gestureVolumeEnabled,
            holdSpeedGestureEnabled = settings.gestureHoldSpeedEnabled,
            hasQualityOrServerPicker = uiState.serverOptions.size > 1 || uiState.videoTracks.size > 1,
            hasWideAspectChip = rootWidthDp >= 640.dp,
            canEnterPip = canEnterPip,
            hasNextEpisode = nextPlaylistItem != null,
        )
        val steps = CinetraTourEngine.buildPlayerTourSteps(availability)
        if (steps.isNotEmpty()) {
            wasPlayingBeforeTour = uiState.isPlaying
            controller.setLongPressSpeedActive(false)
            controller.pause()
            controlsVisible = true
            isLocked = false
            activeDialog = ActivePlayerDialog.NONE
            playerTourSession = CinetraTourEngine.startTour(steps, replay = replay)
        }
    }

    val handlePlayerTourResult: (TourTransitionResult) -> Unit = { result ->
        playerTourSession = result.nextState
        if (result.finished) {
            if (result.shouldPersistSeen) {
                onMarkPlayerTourSeen()
            }
            if (wasPlayingBeforeTour) {
                controller.play()
            }
            wasPlayingBeforeTour = false
            hudInteractionNonce++
        }
    }

    LaunchedEffect(
        forceReplayPlayerTour,
        playerTourPrefsLoaded,
        playerTourSeenV187,
        isInPipMode,
        uiState.fatalErrorTitle,
        uiState.isPreparing,
    ) {
        if (isInPipMode || uiState.fatalErrorTitle != null || playerTourSession.isActive) return@LaunchedEffect
        if (forceReplayPlayerTour) {
            onReplayPlayerTourConsumed()
            delay(250L)
            startPlayerTour(true)
        } else if (
            !autoPlayerTourTriggered &&
            !uiState.isPreparing &&
            CinetraTourEngine.shouldAutoShowTour(
                prefsLoaded = playerTourPrefsLoaded,
                seenFlag = playerTourSeenV187,
                isBlockedByOtherOverlay = activeDialog != ActivePlayerDialog.NONE || isLocked,
            )
        ) {
            autoPlayerTourTriggered = true
            delay(350L)
            startPlayerTour(false)
        }
    }

    CompositionLocalProvider(LocalTourAnchors provides tourRegistry) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { sz ->
                with(density) {
                    rootWidthDp = sz.width.toDp()
                    rootHeightDp = sz.height.toDp()
                }
            }
            .then(pipModifier),
    ) {
        // Single Cinetra Player (libmpv/FFmpeg) Video Surface
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    keepScreenOn = true
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {
                            controller.attachSurface(h.surface, width, height)
                        }

                        override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, ht: Int) {
                            controller.surfaceChanged(w, ht)
                        }

                        override fun surfaceDestroyed(h: SurfaceHolder) {
                            controller.detachSurface()
                        }
                    })
                }
            },
            onRelease = {
                controller.detachSurface()
            },
        )

        // Gesture Layer (disabled in PiP)
        if (!isInPipMode) {
            val initialBrightness = remember(activity) {
                val b = activity?.window?.attributes?.screenBrightness ?: -1f
                if (b in 0.05f..1f) b else 0.55f
            }
            PlayerGesturesOverlay(
                isLocked = isLocked,
                modalOpen = activeDialog != ActivePlayerDialog.NONE || uiState.fatalErrorTitle != null,
                isTimelineScrubbing = isScrubbing,
                longPressSpeed = settings.longPressSpeed,
                isLongPressActive = uiState.isLongPressBoostActive,
                skipStepSeconds = settings.skipStepSeconds,
                brightnessGestureEnabled = settings.gestureBrightnessEnabled,
                volumeGestureEnabled = settings.gestureVolumeEnabled,
                swipeSeekGestureEnabled = settings.gestureSwipeSeekEnabled,
                doubleTapSkipGestureEnabled = settings.gestureDoubleTapSkipEnabled,
                holdSpeedGestureEnabled = settings.gestureHoldSpeedEnabled,
                pinchZoomGestureEnabled = settings.gesturePinchZoomEnabled,
                currentPositionMs = uiState.currentPositionMs,
                durationMs = uiState.durationMs,
                initialBrightness = initialBrightness,
                getVolumeRatio = controller::getCurrentVolumeRatio,
                onSetBrightness = { level ->
                    activity?.window?.let { win ->
                        win.attributes = win.attributes.apply { screenBrightness = level }
                    }
                },
                onSetVolumeRatio = controller::setVolumeRatio,
                onLongPressStart = { controller.setLongPressSpeedActive(true, settings.longPressSpeed) },
                onLongPressEnd = { controller.setLongPressSpeedActive(false) },
                onSingleTap = {
                    controlsVisible = !controlsVisible
                    hudInteractionNonce++
                },
                onDoubleTapSeek = { delta ->
                    controller.seekBy(delta)
                    hudInteractionNonce++
                },
                onSwipeSeekCommit = { target ->
                    controller.seekTo(target)
                    hudInteractionNonce++
                },
                onPinchZoomToggle = { zoomIn ->
                    controller.setScaleMode(if (zoomIn) VideoScaleMode.ZOOM else VideoScaleMode.FIT)
                    hudInteractionNonce++
                },
                onAnyInteraction = { hudInteractionNonce++ },
            )
        }

        // Elegant Centre Loading / Buffering / Seeking Glass Pill
        AnimatedVisibility(
            visible = (uiState.isPreparing || uiState.isBuffering || uiState.isSeeking) && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            CinemaStatusPill(
                text = when {
                    uiState.isPreparing -> "Loading…"
                    uiState.isBuffering -> "Buffering…"
                    else -> "Seeking…"
                },
            )
        }

        // Info Banner Pill (e.g. automatic SW fallback notice)
        val bannerMsg = uiState.infoBannerMessage
        AnimatedVisibility(
            visible = !isInPipMode && bannerMsg != null && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp, start = 16.dp, end = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xD90E0E12))
                    .border(1.dp, hudAccent.copy(alpha = 0.48f), RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(hudAccent),
                )
                Text(
                    text = bannerMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFF5F5F7),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(onClick = controller::clearInfoBanner) {
                    Text("OK", color = hudAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Cinema Error State Card (single player: Retry + Back)
        uiState.fatalErrorTitle?.let { errTitle ->
            CinemaErrorCard(
                errorTitle = errTitle,
                errorDetail = uiState.fatalErrorDetail.orEmpty(),
                onRetry = controller::retry,
                onBack = {
                    controller.saveProgressNow()
                    onExit()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Lock Mode: shows only sleek small Unlock pill
        AnimatedVisibility(
            visible = !isInPipMode && isLocked && controlsVisible && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp),
        ) {
            CinemaLockPill(
                onUnlock = {
                    isLocked = false
                    controlsVisible = true
                    hudInteractionNonce++
                },
            )
        }

        // Full Cinema HUD Controls
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible && !isLocked && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CinemaTopBar(
                    item = item,
                    uiState = uiState,
                    canEnterPip = canEnterPip,
                    onBack = exitOrMinimize,
                    onEnterPip = enterPip,
                    onOpenSettings = {
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        activeDialog = ActivePlayerDialog.SETTINGS
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                val stepMs = settings.skipStepSeconds.coerceAtLeast(1) * 1000L
                CinemaCenterTransport(
                    isPlaying = uiState.isPlaying,
                    skipStepSeconds = settings.skipStepSeconds,
                    onRewind10 = {
                        hudInteractionNonce++
                        controller.seekBy(-stepMs)
                    },
                    onTogglePlayPause = {
                        hudInteractionNonce++
                        controller.togglePlayPause()
                    },
                    onForward10 = {
                        hudInteractionNonce++
                        controller.seekBy(stepMs)
                    },
                    modifier = Modifier.align(Alignment.Center),
                )

                CinemaBottomControlsPanel(
                    uiState = uiState,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    bufferedPositionMs = uiState.bufferedPositionMs,
                    sleepTimerMinutes = sleepTimerMinutes,
                    isLandscape = isLandscape,
                    canEnterPip = canEnterPip,
                    showTimeLeft = settings.showTimeLeft,
                    nextPlaylistItem = nextPlaylistItem,
                    onScrubStart = { pos ->
                        hudInteractionNonce++
                        isScrubbing = true
                        scrubPositionMs = pos
                    },
                    onScrubUpdate = { pos ->
                        isScrubbing = true
                        scrubPositionMs = pos
                    },
                    onScrubCancel = {
                        isScrubbing = false
                        hudInteractionNonce++
                    },
                    onScrubCommit = { target ->
                        isScrubbing = false
                        hudInteractionNonce++
                        controller.seekTo(target)
                    },
                    onToggleOrientation = {
                        hudInteractionNonce++
                        useAutoSensor = false
                        isLandscape = !isLandscape
                    },
                    onLockClick = {
                        controller.setLongPressSpeedActive(false)
                        isLocked = true
                        controlsVisible = true
                        hudInteractionNonce++
                    },
                    onSpeedClick = {
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        activeDialog = ActivePlayerDialog.SPEED
                    },
                    onSubtitlesClick = {
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        activeDialog = ActivePlayerDialog.SUBTITLES
                    },
                    onAudioClick = {
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        activeDialog = ActivePlayerDialog.AUDIO
                    },
                    onAspectClick = {
                        hudInteractionNonce++
                        controller.cycleScaleMode()
                    },
                    onPipClick = enterPip,
                    onMoreClick = {
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        activeDialog = ActivePlayerDialog.SETTINGS
                    },
                    onNextClick = { next ->
                        hudInteractionNonce++
                        controller.setLongPressSpeedActive(false)
                        controller.saveProgressNow()
                        onSelectNextItem(next)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        if (playerTourSession.isActive && !isInPipMode) {
            CinetraCoachMarkOverlay(
                session = playerTourSession,
                registry = tourRegistry,
                onNext = { handlePlayerTourResult(CinetraTourEngine.nextStep(playerTourSession)) },
                onSkip = { handlePlayerTourResult(CinetraTourEngine.skipTour(playerTourSession)) },
                testTagPrefix = "player_tour",
            )
        }
    }
    }

    when (activeDialog) {
        ActivePlayerDialog.SUBTITLES -> SubtitleSettingsSheet(
            uiState = uiState,
            style = settings.subtitleStyle,
            subtitleDelayMs = uiState.subtitleDelayMs,
            onSelectSubtitle = { track -> controller.selectSubtitleTrack(track?.index) },
            onImportSubtitleClick = {
                subtitlePicker.launch(
                    arrayOf("text/*", "application/x-subrip", "application/octet-stream"),
                )
            },
            onUpdateStyle = { nextStyle ->
                controller.applySubtitleStyle(nextStyle)
                onUpdateSubtitleStyle(nextStyle)
            },
            onAdjustDelayMs = { delayMs ->
                controller.setSubtitleDelayMs(delayMs)
                onSavePerFileSubtitleDelay(item, delayMs)
            },
            onResetDefaults = {
                controller.applySubtitleStyle(SubtitleStyleSettings.DEFAULT)
                onResetSubtitleStyle()
            },
            availableWidthDp = rootWidthDp,
            availableHeightDp = rootHeightDp,
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.AUDIO -> AudioManagementDialog(
            uiState = uiState,
            onSelectAudioTrack = { track -> controller.selectAudioTrack(track.index) },
            onAdjustAudioDelayMs = controller::setAudioDelayMs,
            onSetSafeBoostPercent = controller::setSafeAudioBoost,
            decoderPreference = uiState.decoderPreference,
            onSelectDecoder = { pref ->
                controller.setDecoderPreference(pref)
                onUpdateDecoder(pref)
            },
            availableWidthDp = rootWidthDp,
            availableHeightDp = rootHeightDp,
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.SPEED -> SpeedSelectionDialog(
            currentSpeed = uiState.normalSpeed,
            longPressSpeed = settings.longPressSpeed,
            onSelectSpeed = controller::setNormalSpeed,
            onSelectLongPressSpeed = onUpdateLongPressSpeed,
            availableWidthDp = rootWidthDp,
            availableHeightDp = rootHeightDp,
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.SETTINGS -> PlayerQuickSettingsDialog(
            uiState = uiState,
            settings = settings,
            sleepRemainingMinutes = sleepTimerMinutes,
            onSelectDecoder = { pref ->
                controller.setDecoderPreference(pref)
                onUpdateDecoder(pref)
            },
            onSelectVideoTrack = controller::selectVideoTrack,
            onSelectSpeed = controller::setNormalSpeed,
            onSelectLongPressSpeed = onUpdateLongPressSpeed,
            onSelectSleepMinutes = { mins -> sleepTimerMinutes = mins },
            isLandscape = isLandscape,
            onToggleOrientation = {
                useAutoSensor = false
                isLandscape = !isLandscape
            },
            onSelectScaleMode = controller::setScaleMode,
            onOpenSubtitles = { activeDialog = ActivePlayerDialog.SUBTITLES },
            onOpenAudio = { activeDialog = ActivePlayerDialog.AUDIO },
            onEnterPip = if (canEnterPip) {
                {
                    activeDialog = ActivePlayerDialog.NONE
                    enterPip()
                }
            } else null,
            onToggleDataSaver = { enabled ->
                onUpdateDataSaver(enabled)
                controller.setDataSaverActiveOverride(enabled)
            },
            onSelectServer = { idx -> controller.switchServer(idx) },
            onSwitchToEmbedServer = onSwitchToEmbedServer,
            onReplayPlayerTour = { startPlayerTour(true) },
            availableWidthDp = rootWidthDp,
            availableHeightDp = rootHeightDp,
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.NONE -> Unit
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    var cursor: Cursor? = null
    return try {
        cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else null
    } catch (_: Exception) {
        null
    } finally {
        runCatching { cursor?.close() }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
