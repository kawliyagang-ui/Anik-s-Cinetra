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
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.cinetra.shared.theme.CinetraTheme
import com.example.player.DecoderPreference
import com.example.player.PlaybackEnginePreference
import com.example.player.PlaybackEngineType
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.player.UnifiedVideoController
import com.example.player.UniversalPlaybackItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale

private enum class ActivePlayerDialog {
    NONE,
    SUBTITLES,
    AUDIO,
    SPEED,
    ENGINE,
    SETTINGS,
}

@OptIn(UnstableApi::class)
@Composable
fun CinetraUniversalPlayerScreen(
    item: UniversalPlaybackItem,
    settings: PlayerSettingsState,
    isInPipMode: Boolean = false,
    onSaveProgress: (
        item: UniversalPlaybackItem,
        positionMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean,
        completed: Boolean,
    ) -> Unit,
    onSelectNextItem: (UniversalPlaybackItem) -> Unit,
    onUpdateLongPressSpeed: (Float) -> Unit,
    onUpdateSubtitleStyle: (sizeSp: Float, colorArgb: Long, bottomFraction: Float) -> Unit,
    rememberedEngineForFile: PlaybackEngineType? = null,
    onUpdateEnginePreference: (PlaybackEnginePreference) -> Unit = {},
    onRememberSuccessfulEngine: (fileKey: String, engine: PlaybackEngineType) -> Unit = { _, _ -> },
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnRememberEngine by rememberUpdatedState(onRememberSuccessfulEngine)
    val latestOnUpdateEnginePref by rememberUpdatedState(onUpdateEnginePreference)
    val latestRememberedEngine by rememberUpdatedState(rememberedEngineForFile)

    val controller = remember(context) {
        UnifiedVideoController(
            context = context,
            scope = scope,
            onPersistPosition = { itemArg, pos, dur, explicitStart, done ->
                latestOnSaveProgress(itemArg, pos, dur, explicitStart, done)
            },
            onRememberSuccessfulEngine = { fileKey, engine ->
                latestOnRememberEngine(fileKey, engine)
            },
            onPersistEnginePreference = { pref ->
                latestOnUpdateEnginePref(pref)
            },
        )
    }
    val uiState by controller.uiState.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var hudInteractionNonce by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var activeDialog by remember { mutableStateOf(ActivePlayerDialog.NONE) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }
    var exoPlayerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    var isLandscape by remember(settings.orientationPreference) {
        mutableStateOf(settings.orientationPreference == ScreenOrientationPref.LANDSCAPE)
    }
    var useAutoSensor by remember(settings.orientationPreference) {
        mutableStateOf(settings.orientationPreference == ScreenOrientationPref.AUTO_SENSOR)
    }

    val canEnterPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null
    val enterPip: () -> Unit = {
        if (canEnterPip && activity != null) {
            hudInteractionNonce++
            controller.endTemporarySpeed()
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
            controller.importExternalSubtitle(subUri, label)
        }
    }

    // Prepare media whenever item changes
    LaunchedEffect(item.playbackId, item.uri) {
        bufferedPositionMs = 0L
        controller.prepare(item, settings, rememberedEngineForFile = latestRememberedEngine)
    }

    LaunchedEffect(settings) {
        controller.updateSettings(settings)
    }

    // Keep subtitles cleanly above bottom controls while controls are visible
    LaunchedEffect(controlsVisible, isLocked, isInPipMode, uiState.fatalErrorTitle) {
        controller.setSubtitleControlsInsetActive(
            controlsVisible && !isLocked && !isInPipMode && uiState.fatalErrorTitle == null
        )
    }

    // Track real ExoPlayer buffered position passively for timeline display
    LaunchedEffect(uiState.activeEngine, exoPlayerViewRef) {
        while (isActive) {
            if (uiState.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
                val buf = exoPlayerViewRef?.player?.bufferedPosition ?: 0L
                if (buf >= 0L) bufferedPositionMs = buf
            } else {
                bufferedPositionMs = 0L
            }
            delay(250L)
        }
    }

    // Sleep Timer Countdown
    LaunchedEffect(sleepTimerMinutes) {
        var remaining = sleepTimerMinutes ?: return@LaunchedEffect
        while (remaining > 0) {
            delay(60_000L)
            remaining--
            sleepTimerMinutes = remaining
        }
        controller.endTemporarySpeed()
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

    LaunchedEffect(useAutoSensor, isLandscape) {
        controller.endTemporarySpeed()
        activity?.requestedOrientation = when {
            useAutoSensor -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            isLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // Lifecycle & temporary 2x safety observer
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                controller.endTemporarySpeed()
                controller.persistProgressNow()
                if (!isInPipMode) {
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
        DisposableEffect(activity, uiState.isPlaying) {
            val act = activity
            if (act != null && act is androidx.activity.ComponentActivity) {
                val hintListener = Runnable {
                    if (uiState.isPlaying) {
                        controller.endTemporarySpeed()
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

    // Auto-hide HUD after ~3.5s while playing; never hides while scrubbing, paused, in sheet, or showing error
    LaunchedEffect(
        controlsVisible,
        uiState.isPlaying,
        activeDialog,
        isLocked,
        isScrubbing,
        uiState.fatalErrorTitle,
        hudInteractionNonce,
    ) {
        if (controlsVisible &&
            uiState.isPlaying &&
            activeDialog == ActivePlayerDialog.NONE &&
            !isScrubbing &&
            uiState.fatalErrorTitle == null
        ) {
            delay(3_500L)
            controlsVisible = false
        }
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
            else -> {
                controller.endTemporarySpeed()
                controller.persistProgressNow()
                onExit()
            }
        }
    }

    val pipModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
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
                builder.setAutoEnterEnabled(uiState.isPlaying && uiState.fatalErrorTitle == null)
            }
            runCatching { activity.setPictureInPictureParams(builder.build()) }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(pipModifier),
    ) {
        // Active Engine Video Surface
        when (uiState.activeEngine) {
            PlaybackEngineType.MEDIA3_EXOPLAYER -> {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            useController = false
                            keepScreenOn = true
                            exoPlayerViewRef = this
                            controller.attachExoPlayerView(this)
                        }
                    },
                    update = { pv ->
                        exoPlayerViewRef = pv
                        controller.attachExoPlayerView(pv)
                    },
                    onRelease = { pv ->
                        if (exoPlayerViewRef === pv) exoPlayerViewRef = null
                        controller.detachExoPlayerView(pv)
                    },
                )
            }

            PlaybackEngineType.LIBVLC -> {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VLCVideoLayout(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            keepScreenOn = true
                            controller.attachVlcLayout(this)
                        }
                    },
                    update = { layout ->
                        controller.attachVlcLayout(layout)
                    },
                    onRelease = { layout ->
                        controller.detachVlcLayout(layout)
                    },
                )
            }
        }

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
                onLongPressStart = { controller.beginTemporarySpeed(settings.longPressSpeed) },
                onLongPressEnd = { controller.endTemporarySpeed() },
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

        // Auto-Fallback Banner Glass Pill
        val bannerMsg = uiState.fallbackBannerMessage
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
                TextButton(onClick = controller::dismissBanner) {
                    Text("OK", color = hudAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Honest Non-Seekable File Warning Banner
        val seekWarnMsg = uiState.seekWarningMessage
        AnimatedVisibility(
            visible = !isInPipMode && seekWarnMsg != null && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = if (bannerMsg != null) 128.dp else 74.dp, start = 16.dp, end = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xD90E0E12))
                    .border(1.dp, palette.amber.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Seeking unavailable",
                    tint = palette.amber,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = seekWarnMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFF5F5F7),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(onClick = controller::dismissSeekWarning) {
                    Text("OK", color = palette.amber, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Cinema Error State Card
        uiState.fatalErrorTitle?.let { errTitle ->
            val altEngine = if (uiState.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
                PlaybackEngineType.LIBVLC
            } else {
                PlaybackEngineType.MEDIA3_EXOPLAYER
            }
            CinemaErrorCard(
                errorTitle = errTitle,
                errorDetail = uiState.fatalErrorDetail.orEmpty(),
                activeEngine = uiState.activeEngine,
                altEngine = altEngine,
                onTryOtherEngine = { controller.switchEngineManual(altEngine, DecoderPreference.SOFTWARE) },
                onRetrySameEngine = { controller.switchEngineManual(uiState.activeEngine) },
                onBack = {
                    controller.persistProgressNow()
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
                    onBack = {
                        controller.endTemporarySpeed()
                        controller.persistProgressNow()
                        onExit()
                    },
                    onEngineBadgeClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.ENGINE
                    },
                    onEnterPip = enterPip,
                    onOpenSettings = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.SETTINGS
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                CinemaCenterTransport(
                    isPlaying = uiState.isPlaying,
                    onRewind10 = {
                        hudInteractionNonce++
                        controller.seekBy(-10_000L)
                    },
                    onTogglePlayPause = {
                        hudInteractionNonce++
                        controller.togglePlayPause()
                    },
                    onForward10 = {
                        hudInteractionNonce++
                        controller.seekBy(10_000L)
                    },
                    modifier = Modifier.align(Alignment.Center),
                )

                CinemaBottomControlsPanel(
                    uiState = uiState,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    bufferedPositionMs = bufferedPositionMs,
                    sleepTimerMinutes = sleepTimerMinutes,
                    isLandscape = isLandscape,
                    canEnterPip = canEnterPip,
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
                        controller.seekTo(target, fromUserSeekCommit = true)
                    },
                    onToggleOrientation = {
                        hudInteractionNonce++
                        useAutoSensor = false
                        isLandscape = !isLandscape
                    },
                    onLockClick = {
                        controller.endTemporarySpeed()
                        isLocked = true
                        controlsVisible = true
                        hudInteractionNonce++
                    },
                    onSpeedClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.SPEED
                    },
                    onSubtitlesClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.SUBTITLES
                    },
                    onAudioClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.AUDIO
                    },
                    onAspectClick = {
                        hudInteractionNonce++
                        controller.cycleScaleMode()
                    },
                    onEngineClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.ENGINE
                    },
                    onPipClick = enterPip,
                    onMoreClick = {
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        activeDialog = ActivePlayerDialog.SETTINGS
                    },
                    onNextClick = { next ->
                        hudInteractionNonce++
                        controller.endTemporarySpeed()
                        controller.persistProgressNow()
                        onSelectNextItem(next)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    when (activeDialog) {
        ActivePlayerDialog.SUBTITLES -> SubtitleManagementDialog(
            uiState = uiState,
            settings = settings,
            onSelectSubtitle = controller::selectSubtitleTrack,
            onImportSubtitleClick = {
                subtitlePicker.launch(
                    arrayOf("text/*", "application/x-subrip", "application/octet-stream")
                )
            },
            onUpdateSubtitleStyle = onUpdateSubtitleStyle,
            onAdjustSubtitleDelayMs = controller::setSubtitleDelayMs,
            onSwitchToLibVlc = {
                activeDialog = ActivePlayerDialog.NONE
                controller.switchEngineManual(PlaybackEngineType.LIBVLC)
            },
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.AUDIO -> AudioManagementDialog(
            uiState = uiState,
            onSelectAudioTrack = controller::selectAudioTrack,
            onAdjustAudioDelayMs = controller::setAudioDelayMs,
            onSetSafeBoostPercent = controller::setSafeAudioBoost,
            onSwitchToLibVlc = {
                activeDialog = ActivePlayerDialog.NONE
                controller.switchEngineManual(PlaybackEngineType.LIBVLC)
            },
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
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.ENGINE -> EngineSelectionDialog(
            uiState = uiState,
            onSelectEnginePreference = controller::switchEnginePreference,
            onSelectDecoder = controller::switchDecoderMode,
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.SETTINGS -> PlayerQuickSettingsDialog(
            uiState = uiState,
            settings = settings,
            sleepRemainingMinutes = sleepTimerMinutes,
            onSelectEnginePreference = controller::switchEnginePreference,
            onSelectDecoder = controller::switchDecoderMode,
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
