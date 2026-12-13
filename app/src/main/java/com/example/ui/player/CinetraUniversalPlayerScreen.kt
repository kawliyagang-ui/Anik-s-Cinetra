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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.cinetra.shared.ui.GlassButton
import com.example.player.DecoderPreference
import com.example.player.PlaybackEngineType
import com.example.player.PlaybackProgressPolicy
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.player.UnifiedVideoController
import com.example.player.UniversalPlaybackItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActivePlayerDialog {
    NONE,
    SUBTITLES,
    AUDIO,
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
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    val controller = remember(context) {
        UnifiedVideoController(
            context = context,
            scope = scope,
            onPersistPosition = onSaveProgress,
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
        controller.prepare(item, settings)
    }

    LaunchedEffect(settings) {
        controller.updateSettings(settings)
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
        // Never leave long-press speed active across orientation shifts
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

    // Auto-hide HUD after ~3s while playing; stays visible while paused or actively interacting
    LaunchedEffect(controlsVisible, uiState.isPlaying, activeDialog, isLocked, isScrubbing, hudInteractionNonce) {
        if (controlsVisible && uiState.isPlaying && activeDialog == ActivePlayerDialog.NONE && !isScrubbing) {
            delay(3000L)
            controlsVisible = false
        }
    }

    BackHandler {
        if (activeDialog != ActivePlayerDialog.NONE) {
            activeDialog = ActivePlayerDialog.NONE
            hudInteractionNonce++
        } else if (isLocked) {
            controlsVisible = !controlsVisible
            hudInteractionNonce++
        } else {
            controller.endTemporarySpeed()
            controller.persistProgressNow()
            onExit()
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

        // Gesture Layer (only interactive when not in PiP mode)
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

        // Modern Loading / Buffering Glass Pill
        AnimatedVisibility(
            visible = (uiState.isPreparing || uiState.isBuffering) && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC0E0E12))
                    .border(1.dp, hudAccent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                CircularProgressIndicator(
                    color = hudAccent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (uiState.isPreparing) "Preparing stream..." else "Buffering...",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }

        // Fallback Banner Glass Pill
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

        // Redesigned Non-Corrupting Decoder / Format Error Card
        uiState.fatalErrorTitle?.let { errTitle ->
            val altEngine = if (uiState.activeEngine == PlaybackEngineType.MEDIA3_EXOPLAYER) {
                PlaybackEngineType.LIBVLC
            } else {
                PlaybackEngineType.MEDIA3_EXOPLAYER
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                if (palette.isDark) {
                                    listOf(Color(0xF2141418), Color(0xF50B0B0E))
                                } else {
                                    listOf(Color(0xFAFFFFFF), Color(0xF2F7F7FA))
                                }
                            )
                        )
                        .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.16f))
                            .border(1.dp, palette.accentBright.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Playback Error",
                            tint = palette.accentBright,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = errTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = uiState.fatalErrorDetail.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassButton(
                            onClick = { controller.switchEngineManual(uiState.activeEngine) },
                            accentGlow = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry", color = palette.textPrimary)
                        }
                        GlassButton(
                            onClick = { controller.switchEngineManual(altEngine, DecoderPreference.SOFTWARE) },
                            accentGlow = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.35f).defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(
                                text = "Try ${altEngine.displayName} (SW)",
                                color = if (palette.isDark) Color.White else palette.onAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            controller.persistProgressNow()
                            onExit()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Exit Player", color = palette.textSecondary)
                    }
                }
            }
        }

        // Screen-Locked Unlock Floating Pill
        AnimatedVisibility(
            visible = !isInPipMode && isLocked && controlsVisible && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC0E0E12))
                    .border(1.dp, hudAccent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .clickable {
                        isLocked = false
                        controlsVisible = true
                        hudInteractionNonce++
                    }
                    .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("player_unlock_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Unlock Controls",
                    tint = hudAccent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Unlock",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Cinema Player HUD Controls
        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible && !isLocked && uiState.fatalErrorTitle == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top & Bottom Cinematic Gradient Scrims (center frame stays crystal clear)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.84f),
                                    Color.Black.copy(alpha = 0.36f),
                                    Color.Transparent,
                                )
                            )
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f),
                                    Color.Black.copy(alpha = 0.92f),
                                )
                            )
                        ),
                )

                // 1. TOP NAVIGATION BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(
                            onClick = {
                                controller.endTemporarySpeed()
                                controller.persistProgressNow()
                                onExit()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0x990E0E12))
                                .border(1.dp, hudAccent.copy(alpha = 0.40f), CircleShape)
                                .testTag("universal_player_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val metaLine = buildString {
                                if (item.subtitle.isNotBlank()) append(item.subtitle).append(" • ")
                                append(uiState.activeEngine.displayName)
                                uiState.inspection?.containerLabel?.let { append(" • $it") }
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Minimal Frosted Right Capsule (Engine Pill, PiP, More Options)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x990E0E12))
                            .border(1.dp, hudAccent.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                            .padding(start = 10.dp, end = 2.dp),
                    ) {
                        val isVlc = uiState.activeEngine == PlaybackEngineType.LIBVLC
                        val vlcBadgeColor = Color(0xFFF59E0B)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isVlc) vlcBadgeColor.copy(alpha = 0.18f)
                                    else palette.accent.copy(alpha = 0.22f)
                                )
                                .clickable {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    activeDialog = ActivePlayerDialog.SETTINGS
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (isVlc) "VLC" else "EXO",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isVlc) vlcBadgeColor else hudAccent,
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                            IconButton(
                                onClick = {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    runCatching {
                                        activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build())
                                    }
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureInPictureAlt,
                                    contentDescription = "Picture in Picture",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                hudInteractionNonce++
                                controller.endTemporarySpeed()
                                activeDialog = ActivePlayerDialog.SETTINGS
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // 2. CENTER PLAYBACK CONTROLS
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CenterTransportCircleButton(
                        icon = Icons.Default.Replay10,
                        contentDescription = "Rewind 10s",
                        onClick = {
                            hudInteractionNonce++
                            controller.seekBy(-10_000L)
                        },
                    )

                    CenterPrimaryPlayButton(
                        isPlaying = uiState.isPlaying,
                        onClick = {
                            hudInteractionNonce++
                            controller.togglePlayPause()
                        },
                    )

                    CenterTransportCircleButton(
                        icon = Icons.Default.Forward10,
                        contentDescription = "Forward 10s",
                        onClick = {
                            hudInteractionNonce++
                            controller.seekBy(10_000L)
                        },
                    )
                }

                // 3. BOTTOM CONTROL PANEL (Timeline + Quick Settings Pill Bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val hasValidDuration = uiState.durationMs > 0L
                    val safeDur = uiState.durationMs.coerceAtLeast(1L)
                    val shownPos = if (isScrubbing) scrubPositionMs else uiState.currentPositionMs
                    val progressFraction = if (hasValidDuration) (shownPos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f
                    val bufferedFraction = if (hasValidDuration) (bufferedPositionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f

                    // Time Stamps + Active Seek Pill + Fullscreen Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = formatDurationMs(shownPos),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "/",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.45f),
                            )
                            Text(
                                text = formatDurationMs(uiState.durationMs),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }

                        AnimatedVisibility(
                            visible = isScrubbing,
                            enter = fadeIn(tween(100)),
                            exit = fadeOut(tween(120)),
                        ) {
                            Text(
                                text = PlaybackProgressPolicy.formatScrubPreview(scrubPositionMs, uiState.durationMs),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = hudAccent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xD90E0E12))
                                    .border(1.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                                    .testTag("player_scrub_preview_pill"),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (sleepTimerMinutes != null) {
                                Text(
                                    text = "${sleepTimerMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hudAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0x990E0E12))
                                        .border(1.dp, hudAccent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    hudInteractionNonce++
                                    useAutoSensor = false
                                    isLandscape = !isLandscape
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x990E0E12))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                            ) {
                                Icon(
                                    imageVector = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = if (isLandscape) "Exit Fullscreen" else "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    // Custom Interactive Cinema Timeline with Buffered Progress
                    CinetraCinemaTimeline(
                        progress = progressFraction,
                        buffered = bufferedFraction,
                        isScrubbing = isScrubbing,
                        durationMs = uiState.durationMs,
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
                    )

                    // Transparent Quick Settings Row + Optional Next Episode Pill (no outer box)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            QuickBarChip(
                                icon = Icons.Default.LockOpen,
                                label = "Lock",
                                onClick = {
                                    controller.endTemporarySpeed()
                                    isLocked = true
                                    controlsVisible = true
                                    hudInteractionNonce++
                                },
                            )
                            QuickBarChip(
                                icon = Icons.Default.Speed,
                                label = "${uiState.normalSpeed}x",
                                highlighted = uiState.normalSpeed != 1.0f,
                                onClick = {
                                    hudInteractionNonce++
                                    val speeds = PlayerSettingsState.ALLOWED_SPEEDS
                                    val next = speeds[(speeds.indexOf(uiState.normalSpeed) + 1) % speeds.size]
                                    controller.setNormalSpeed(next)
                                },
                            )
                            QuickBarChip(
                                icon = Icons.Default.Subtitles,
                                label = "Subtitles",
                                highlighted = uiState.subtitleTracks.any { it.isSelected },
                                onClick = {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    activeDialog = ActivePlayerDialog.SUBTITLES
                                },
                            )
                            QuickBarChip(
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                label = "Audio",
                                onClick = {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    activeDialog = ActivePlayerDialog.AUDIO
                                },
                            )
                            QuickBarChip(
                                icon = Icons.Default.AspectRatio,
                                label = uiState.scaleMode.label,
                                onClick = {
                                    hudInteractionNonce++
                                    controller.cycleScaleMode()
                                },
                            )
                            QuickBarChip(
                                icon = Icons.Default.Settings,
                                label = if (uiState.activeEngine == PlaybackEngineType.LIBVLC) "LibVLC" else "ExoPlayer",
                                onClick = {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    activeDialog = ActivePlayerDialog.SETTINGS
                                },
                            )
                        }

                        if (nextPlaylistItem != null) {
                            GlassButton(
                                onClick = {
                                    hudInteractionNonce++
                                    controller.endTemporarySpeed()
                                    controller.persistProgressNow()
                                    onSelectNextItem(nextPlaylistItem)
                                },
                                accentGlow = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                val nextFg = if (palette.isDark) Color.White else palette.onAccent
                                Text("Next", color = nextFg, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Next Episode",
                                    tint = nextFg,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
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

        ActivePlayerDialog.SETTINGS -> PlayerQuickSettingsDialog(
            uiState = uiState,
            settings = settings,
            sleepRemainingMinutes = sleepTimerMinutes,
            onSelectEngine = { engine ->
                controller.switchEngineManual(engine)
            },
            onSelectDecoder = { dec ->
                controller.switchDecoderMode(dec)
            },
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
            onDismiss = {
                activeDialog = ActivePlayerDialog.NONE
                hudInteractionNonce++
            },
        )

        ActivePlayerDialog.NONE -> Unit
    }
}

@Composable
private fun CenterTransportCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "transport_btn_scale",
    )

    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    Box(
        modifier = Modifier
            .size(56.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(Color(0x9E0E0E12))
            .border(1.dp, hudAccent.copy(alpha = 0.35f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = Color.White),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun CenterPrimaryPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "play_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(82.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(palette.accent.copy(alpha = 0.20f))
            .border(1.dp, hudAccent.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.accent, hudAccent)
                    )
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = true, color = palette.onAccent),
                    onClick = onClick,
                )
                .testTag("universal_player_play_pause"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = palette.onAccent,
                modifier = Modifier.size(38.dp),
            )
        }
    }
}

@Composable
private fun CinetraCinemaTimeline(
    progress: Float,
    buffered: Float,
    isScrubbing: Boolean,
    durationMs: Long,
    onScrubStart: (Long) -> Unit,
    onScrubUpdate: (Long) -> Unit,
    onScrubCancel: () -> Unit,
    onScrubCommit: (Long) -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val safeDur by rememberUpdatedState(durationMs)
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 6.dp else 4.dp,
        animationSpec = tween(140),
        label = "timeline_track_height",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isScrubbing) 18.dp else 13.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "timeline_thumb_size",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("player_timeline")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val currentDur = safeDur
                    if (currentDur <= 0L) return@awaitEachGesture
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val startX = down.position.x

                    fun positionToMs(xPx: Float): Long {
                        val frac = (xPx / widthPx).coerceIn(0f, 1f)
                        return PlaybackProgressPolicy.clampSeekTarget((frac * currentDur).toLong(), currentDur)
                    }

                    onScrubStart(positionToMs(startX))
                    var lastX = startX
                    var cancelled = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pointer = event.changes.firstOrNull { it.id == down.id }
                            if (pointer == null) {
                                // Gesture interrupted/cancelled without clean pointer UP
                                cancelled = true
                                break
                            }
                            if (!pointer.pressed) {
                                // Normal release
                                lastX = pointer.position.x
                                pointer.consume()
                                break
                            }
                            lastX = pointer.position.x
                            pointer.consume()
                            onScrubUpdate(positionToMs(lastX))
                        }
                    } catch (_: kotlinx.coroutines.CancellationException) {
                        cancelled = true
                        onScrubCancel()
                        throw kotlinx.coroutines.CancellationException()
                    }

                    if (cancelled) {
                        onScrubCancel()
                    } else {
                        onScrubCommit(positionToMs(lastX))
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val barWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val clampedProgress = progress.coerceIn(0f, 1f)
        val clampedBuffered = buffered.coerceIn(clampedProgress, 1f)

        // Track Background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.20f)),
        ) {
            // Buffered Progress
            if (buffered > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedBuffered)
                        .height(trackHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.42f)),
                )
            }
            // Active Played Track
            Box(
                modifier = Modifier
                    .fillMaxWidth(clampedProgress)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(palette.accent, hudAccent)
                        )
                    ),
            )
        }

        // Glowing Seek Thumb
        val thumbRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { (thumbSize / 2).toPx() }
        val thumbOffsetX = ((clampedProgress * barWidthPx) - thumbRadiusPx).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(x = thumbOffsetX, y = 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(hudAccent)
                .border(2.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun QuickBarChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) hudAccent else Color.White,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) hudAccent else Color(0xFFF5F5F7),
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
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
