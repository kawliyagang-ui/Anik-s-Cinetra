package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraTheme
import com.example.player.PlaybackProgressPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

private enum class ActiveGestureKind {
    NONE,
    LONG_PRESS_SPEED,
    HORIZONTAL_SEEK,
    BRIGHTNESS,
    VOLUME,
}

@Composable
fun PlayerGesturesOverlay(
    modifier: Modifier = Modifier,
    isLocked: Boolean,
    modalOpen: Boolean,
    isTimelineScrubbing: Boolean = false,
    longPressSpeed: Float,
    isLongPressActive: Boolean,
    skipStepSeconds: Int = 10,
    brightnessGestureEnabled: Boolean = true,
    volumeGestureEnabled: Boolean = true,
    swipeSeekGestureEnabled: Boolean = true,
    doubleTapSkipGestureEnabled: Boolean = true,
    holdSpeedGestureEnabled: Boolean = true,
    pinchZoomGestureEnabled: Boolean = true,
    currentPositionMs: Long,
    durationMs: Long,
    initialBrightness: Float,
    getVolumeRatio: () -> Float,
    onSetBrightness: (Float) -> Unit,
    onSetVolumeRatio: (Float) -> Float,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (deltaMs: Long) -> Unit,
    onSwipeSeekCommit: (targetMs: Long) -> Unit,
    onPinchZoomToggle: (zoomIn: Boolean) -> Unit = {},
    onAnyInteraction: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent

    val lockedState by rememberUpdatedState(isLocked)
    val modalState by rememberUpdatedState(modalOpen)
    val scrubbingState by rememberUpdatedState(isTimelineScrubbing)
    val posState by rememberUpdatedState(currentPositionMs)
    val durState by rememberUpdatedState(durationMs)
    val lpSpeedState by rememberUpdatedState(longPressSpeed)
    val skipStepState by rememberUpdatedState(skipStepSeconds.coerceAtLeast(1))
    val brightnessEnabledState by rememberUpdatedState(brightnessGestureEnabled)
    val volumeEnabledState by rememberUpdatedState(volumeGestureEnabled)
    val swipeSeekEnabledState by rememberUpdatedState(swipeSeekGestureEnabled)
    val doubleTapEnabledState by rememberUpdatedState(doubleTapSkipGestureEnabled)
    val holdSpeedEnabledState by rememberUpdatedState(holdSpeedGestureEnabled)
    val pinchZoomEnabledState by rememberUpdatedState(pinchZoomGestureEnabled)
    val getVolumeRatioState by rememberUpdatedState(getVolumeRatio)
    val onSetBrightnessState by rememberUpdatedState(onSetBrightness)
    val onSetVolumeRatioState by rememberUpdatedState(onSetVolumeRatio)
    val onLongPressStartState by rememberUpdatedState(onLongPressStart)
    val onLongPressEndState by rememberUpdatedState(onLongPressEnd)
    val onSingleTapState by rememberUpdatedState(onSingleTap)
    val onDoubleTapSeekState by rememberUpdatedState(onDoubleTapSeek)
    val onSwipeSeekCommitState by rememberUpdatedState(onSwipeSeekCommit)
    val onPinchZoomToggleState by rememberUpdatedState(onPinchZoomToggle)
    val onAnyInteractionState by rememberUpdatedState(onAnyInteraction)

    var hudText by remember { mutableStateOf<String?>(null) }
    var hudSecondaryText by remember { mutableStateOf<String?>(null) }
    var hudMetaText by remember { mutableStateOf<String?>(null) }
    var hudIconKind by remember { mutableStateOf<ActiveGestureKind>(ActiveGestureKind.NONE) }
    var hudFraction by remember { mutableFloatStateOf(-1f) }
    var doubleTapBurst by remember { mutableStateOf<Triple<Boolean, Long, Long>?>(null) } // isForward, totalDeltaMs, timestamp

    var brightnessTracker by remember { mutableFloatStateOf(initialBrightness.coerceIn(0.05f, 1f)) }

    // Hide transient HUD indicators automatically
    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(1100L)
            hudText = null
            hudSecondaryText = null
            hudMetaText = null
            hudFraction = -1f
        }
    }
    LaunchedEffect(doubleTapBurst) {
        if (doubleTapBurst != null) {
            delay(850L)
            doubleTapBurst = null
        }
    }

    // Safety guarantee: cancel long-press whenever screen locks, scrubbing starts, or a menu/dialog opens
    LaunchedEffect(isLocked, modalOpen, isTimelineScrubbing) {
        if (isLocked || modalOpen || isTimelineScrubbing) {
            onLongPressEndState()
        }
    }

    var singleTapJob by remember { mutableStateOf<Job?>(null) }
    var lastTapMs by remember { mutableLongStateOf(-10_000L) }
    var lastTapWasRight by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = true)
                    if (scrubbingState || firstDown.isConsumed) return@awaitEachGesture
                    val downTime = firstDown.uptimeMillis
                    val downX = firstDown.position.x
                    val downY = firstDown.position.y
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)

                    var gestureKind = ActiveGestureKind.NONE
                    var startPosAtDrag = posState
                    var targetSeekMs = posState
                    var volTracker = getVolumeRatioState()
                    var lpJob: Job? = null
                    var lastEventUptime = downTime
                    var stolenByChild = false

                    if (!lockedState && !modalState && !scrubbingState && holdSpeedEnabledState) {
                        lpJob = scope.launch {
                            delay(340L)
                            if (!lockedState && !modalState && !scrubbingState && !stolenByChild && gestureKind == ActiveGestureKind.NONE && holdSpeedEnabledState) {
                                gestureKind = ActiveGestureKind.LONG_PRESS_SPEED
                                singleTapJob?.cancel()
                                onLongPressStartState()
                            }
                        }
                    }

                    var multiTouchAborted = false
                    var movedBeyondSlop = false
                    var gestureCancelled = false
                    var initialPinchDist = -1f
                    var pinchTriggered = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressedList = event.changes.filter { it.pressed }
                            val activePointers = pressedList.size

                            if (activePointers > 1) {
                                // Multiple touches: abort long-press & prevent accidental single-finger seeks
                                multiTouchAborted = true
                                lpJob?.cancel()
                                if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                                    onLongPressEndState()
                                    gestureKind = ActiveGestureKind.NONE
                                }
                                if (activePointers == 2 && !lockedState && !modalState && pinchZoomEnabledState && !pinchTriggered) {
                                    val p0 = pressedList[0].position
                                    val p1 = pressedList[1].position
                                    val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                                    if (initialPinchDist <= 0f) {
                                        initialPinchDist = dist
                                    } else if (initialPinchDist > 40f) {
                                        val ratio = dist / initialPinchDist
                                        if (ratio > 1.15f) {
                                            pinchTriggered = true
                                            onPinchZoomToggleState(true)
                                            hudIconKind = ActiveGestureKind.HORIZONTAL_SEEK
                                            hudText = "Fill / Zoom"
                                            hudSecondaryText = "Pinch"
                                            hudMetaText = null
                                            hudFraction = -1f
                                            onAnyInteractionState()
                                        } else if (ratio < 0.85f) {
                                            pinchTriggered = true
                                            onPinchZoomToggleState(false)
                                            hudIconKind = ActiveGestureKind.HORIZONTAL_SEEK
                                            hudText = "Fit Screen"
                                            hudSecondaryText = "Pinch"
                                            hudMetaText = null
                                            hudFraction = -1f
                                            onAnyInteractionState()
                                        }
                                    }
                                    pressedList.forEach { it.consume() }
                                }
                            }

                            val primary = event.changes.firstOrNull { it.id == firstDown.id }
                            if (primary == null) {
                                // Pointer vanished without clean UP -> treat as cancelled
                                gestureCancelled = true
                                break
                            }
                            lastEventUptime = primary.uptimeMillis
                            if (!primary.pressed) {
                                break
                            }

                        // Yield cleanly if a child control (timeline slider / button) consumed this touch
                        if (primary.isConsumed || scrubbingState) {
                            stolenByChild = true
                            lpJob?.cancel()
                            singleTapJob?.cancel()
                            if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                                onLongPressEndState()
                            }
                            gestureKind = ActiveGestureKind.NONE
                            continue
                        }

                        if (lockedState || modalState || multiTouchAborted || stolenByChild) {
                            continue
                        }

                        val totalDx = primary.position.x - downX
                        val totalDy = primary.position.y - downY

                        if (!movedBeyondSlop && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                            movedBeyondSlop = true
                            // If dragging before long-press activated, cancel long-press cleanly
                            if (gestureKind == ActiveGestureKind.NONE) {
                                lpJob?.cancel()
                                singleTapJob?.cancel()
                                gestureKind = when {
                                    abs(totalDx) > abs(totalDy) * 1.15f -> {
                                        if (swipeSeekEnabledState) {
                                            startPosAtDrag = posState
                                            targetSeekMs = posState
                                            ActiveGestureKind.HORIZONTAL_SEEK
                                        } else {
                                            ActiveGestureKind.NONE
                                        }
                                    }
                                    downX < widthPx * 0.5f -> {
                                        if (brightnessEnabledState) ActiveGestureKind.BRIGHTNESS else ActiveGestureKind.NONE
                                    }
                                    else -> {
                                        if (volumeEnabledState) ActiveGestureKind.VOLUME else ActiveGestureKind.NONE
                                    }
                                }
                            }
                        }

                        when (gestureKind) {
                            ActiveGestureKind.HORIZONTAL_SEEK -> {
                                primary.consume()
                                val deltaFraction = totalDx / widthPx
                                val spanMs = (durState.coerceAtLeast(120_000L)).coerceAtMost(300_000L)
                                val deltaMs = (deltaFraction * spanMs).toLong()
                                targetSeekMs = if (durState > 0L) {
                                    (startPosAtDrag + deltaMs).coerceIn(0L, durState)
                                } else {
                                    (startPosAtDrag + deltaMs).coerceAtLeast(0L)
                                }
                                val sign = if (deltaMs >= 0) "+" else "-"
                                hudIconKind = ActiveGestureKind.HORIZONTAL_SEEK
                                hudText = formatDurationMs(targetSeekMs)
                                hudSecondaryText = "$sign${abs(deltaMs) / 1000L}s"
                                hudMetaText = if (durState > 0L) {
                                    PlaybackProgressPolicy.formatScrubPreview(targetSeekMs, durState)
                                } else {
                                    null
                                }
                                hudFraction = if (durState > 0L) targetSeekMs.toFloat() / durState.toFloat() else -1f
                            }

                            ActiveGestureKind.BRIGHTNESS -> {
                                primary.consume()
                                val deltaY = -(primary.position.y - primary.previousPosition.y) / (heightPx * 0.65f)
                                brightnessTracker = (brightnessTracker + deltaY).coerceIn(0.05f, 1.0f)
                                onSetBrightnessState(brightnessTracker)
                                hudIconKind = ActiveGestureKind.BRIGHTNESS
                                hudText = "${(brightnessTracker * 100).toInt()}%"
                                hudSecondaryText = "Brightness"
                                hudMetaText = null
                                hudFraction = brightnessTracker
                            }

                            ActiveGestureKind.VOLUME -> {
                                primary.consume()
                                val deltaY = -(primary.position.y - primary.previousPosition.y) / (heightPx * 0.65f)
                                volTracker = (volTracker + deltaY).coerceIn(0f, 1f)
                                val actual = onSetVolumeRatioState(volTracker)
                                hudIconKind = ActiveGestureKind.VOLUME
                                hudText = "${(actual * 100).toInt()}%"
                                hudSecondaryText = "Volume"
                                hudMetaText = null
                                hudFraction = actual
                            }

                            ActiveGestureKind.LONG_PRESS_SPEED -> {
                                primary.consume()
                            }

                            ActiveGestureKind.NONE -> Unit
                        }
                        }
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        gestureCancelled = true
                        lpJob?.cancel()
                        if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                            onLongPressEndState()
                        }
                        throw ce
                    }

                    // Pointer UP / CANCEL: ALWAYS terminate temporary 2x cleanly
                    lpJob?.cancel()
                    if (stolenByChild) {
                        // Child control (e.g. timeline slider) owned this gesture; never override its seek/tap
                    } else if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                        onLongPressEndState()
                        onAnyInteractionState()
                    } else if (gestureKind == ActiveGestureKind.HORIZONTAL_SEEK && !multiTouchAborted && !gestureCancelled) {
                        onSwipeSeekCommitState(targetSeekMs)
                        onAnyInteractionState()
                    } else if (gestureKind == ActiveGestureKind.BRIGHTNESS || gestureKind == ActiveGestureKind.VOLUME) {
                        onAnyInteractionState()
                    } else if (!modalState && !movedBeyondSlop && !multiTouchAborted && !gestureCancelled && gestureKind == ActiveGestureKind.NONE) {
                        val upTime = lastEventUptime
                        val tapElapsed = upTime - downTime
                        if (tapElapsed < 320L) {
                            if (lockedState || !doubleTapEnabledState) {
                                onSingleTapState()
                                onAnyInteractionState()
                            } else {
                                val tapRight = downX >= widthPx * 0.5f
                                if (upTime - lastTapMs < 270L && lastTapWasRight == tapRight) {
                                    singleTapJob?.cancel()
                                    lastTapMs = -10_000L
                                    val stepMs = skipStepState * 1000L
                                    val delta = if (tapRight) stepMs else -stepMs
                                    onDoubleTapSeekState(delta)
                                    onAnyInteractionState()
                                    val prev = doubleTapBurst
                                    val totalDelta = if (prev != null && prev.first == tapRight && (upTime - prev.third) < 900L) {
                                        prev.second + delta
                                    } else {
                                        delta
                                    }
                                    doubleTapBurst = Triple(tapRight, totalDelta, upTime)
                                } else {
                                    lastTapMs = upTime
                                    lastTapWasRight = tapRight
                                    singleTapJob?.cancel()
                                    singleTapJob = scope.launch {
                                        delay(240L)
                                        onSingleTapState()
                                        onAnyInteractionState()
                                    }
                                }
                            }
                        }
                    }
                }
            },
    ) {
        // MX-Style Long Press Speed Indicator (compact glass pill anchored near top safe area)
        AnimatedVisibility(
            visible = isLongPressActive,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = tween(150)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.90f, animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 14.dp),
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "speed_pulse")
            val pulseAlpha by infiniteTransition.animateFloat(
                initialValue = 0.65f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(550),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "speed_icon_alpha",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xD90E0E12))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.accent.copy(alpha = 0.16f),
                                Color.Transparent,
                            )
                        )
                    )
                    .border(1.dp, hudAccent.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("long_press_speed_indicator"),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "Fast playback",
                        tint = hudAccent,
                        modifier = Modifier
                            .size(12.dp)
                            .alpha(pulseAlpha),
                    )
                }
                Text(
                    text = "${formatSpeedBadge(lpSpeedState)}x SPEED",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Sleek Frosted Glass HUD Pill for Brightness / Volume / Horizontal Swipe Seek
        AnimatedVisibility(
            visible = hudText != null && !isLongPressActive,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.92f, animationSpec = tween(110)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .width(if (hudMetaText != null) 256.dp else 196.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xD90E0E12))
                    .border(1.dp, hudAccent.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val icon = when (hudIconKind) {
                        ActiveGestureKind.BRIGHTNESS -> Icons.Default.BrightnessHigh
                        ActiveGestureKind.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
                        else -> Icons.Default.FastForward
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = hudAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    hudSecondaryText?.let { sub ->
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFB6B6C2),
                        )
                    }
                    Text(
                        text = hudText.orEmpty(),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                hudMetaText?.let { meta ->
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = hudAccent,
                        maxLines = 1,
                    )
                }
                if (hudFraction in 0f..1f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(hudFraction.coerceIn(0f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(palette.accent, hudAccent)
                                    )
                                ),
                        )
                    }
                }
            }
        }

        // Stylish Double-Tap Side Seek Indicator with accumulated seconds skipped
        AnimatedVisibility(
            visible = doubleTapBurst != null,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.86f, animationSpec = tween(140)),
            exit = fadeOut(tween(190)) + scaleOut(targetScale = 0.92f, animationSpec = tween(160)),
            modifier = Modifier
                .align(if (doubleTapBurst?.first == true) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 32.dp),
        ) {
            val isForward = doubleTapBurst?.first == true
            val totalSeconds = abs(doubleTapBurst?.second ?: 10_000L) / 1000L
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = 0.28f),
                                Color(0xD60C0C11),
                            )
                        )
                    )
                    .border(1.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp)
                    .testTag(if (isForward) "double_tap_forward_hud" else "double_tap_rewind_hud"),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
                        contentDescription = if (isForward) "Skipped forward $totalSeconds seconds" else "Skipped back $totalSeconds seconds",
                        tint = hudAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = if (isForward) "+${totalSeconds}s" else "−${totalSeconds}s",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
