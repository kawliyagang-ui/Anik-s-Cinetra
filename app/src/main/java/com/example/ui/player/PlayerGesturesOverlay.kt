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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    val getVolumeRatioState by rememberUpdatedState(getVolumeRatio)
    val onSetBrightnessState by rememberUpdatedState(onSetBrightness)
    val onSetVolumeRatioState by rememberUpdatedState(onSetVolumeRatio)
    val onLongPressStartState by rememberUpdatedState(onLongPressStart)
    val onLongPressEndState by rememberUpdatedState(onLongPressEnd)
    val onSingleTapState by rememberUpdatedState(onSingleTap)
    val onDoubleTapSeekState by rememberUpdatedState(onDoubleTapSeek)
    val onSwipeSeekCommitState by rememberUpdatedState(onSwipeSeekCommit)
    val onAnyInteractionState by rememberUpdatedState(onAnyInteraction)

    var hudText by remember { mutableStateOf<String?>(null) }
    var hudSecondaryText by remember { mutableStateOf<String?>(null) }
    var hudIconKind by remember { mutableStateOf<ActiveGestureKind>(ActiveGestureKind.NONE) }
    var hudFraction by remember { mutableFloatStateOf(-1f) }
    var doubleTapBurst by remember { mutableStateOf<Pair<Boolean, Long>?>(null) } // isForward, timestamp

    var brightnessTracker by remember { mutableFloatStateOf(initialBrightness.coerceIn(0.05f, 1f)) }

    // Hide transient HUD indicators automatically
    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(1100L)
            hudText = null
            hudSecondaryText = null
            hudFraction = -1f
        }
    }
    LaunchedEffect(doubleTapBurst) {
        if (doubleTapBurst != null) {
            delay(750L)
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

                    if (!lockedState && !modalState && !scrubbingState) {
                        lpJob = scope.launch {
                            delay(340L)
                            if (!lockedState && !modalState && !scrubbingState && !stolenByChild && gestureKind == ActiveGestureKind.NONE) {
                                gestureKind = ActiveGestureKind.LONG_PRESS_SPEED
                                singleTapJob?.cancel()
                                onLongPressStartState()
                            }
                        }
                    }

                    var multiTouchAborted = false
                    var movedBeyondSlop = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val activePointers = event.changes.count { it.pressed }

                        if (activePointers > 1) {
                            // Multiple touches: abort long-press & prevent accidental speed toggles
                            multiTouchAborted = true
                            lpJob?.cancel()
                            if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                                onLongPressEndState()
                                gestureKind = ActiveGestureKind.NONE
                            }
                        }

                        val primary = event.changes.firstOrNull { it.id == firstDown.id } ?: event.changes.firstOrNull()
                        if (primary != null) {
                            lastEventUptime = primary.uptimeMillis
                        }
                        if (primary == null || !primary.pressed) {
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
                                        startPosAtDrag = posState
                                        targetSeekMs = posState
                                        ActiveGestureKind.HORIZONTAL_SEEK
                                    }
                                    downX < widthPx * 0.5f -> ActiveGestureKind.BRIGHTNESS
                                    else -> ActiveGestureKind.VOLUME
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
                                hudFraction = actual
                            }

                            ActiveGestureKind.LONG_PRESS_SPEED -> {
                                primary.consume()
                            }

                            ActiveGestureKind.NONE -> Unit
                        }
                    }

                    // Pointer UP / CANCEL: ALWAYS terminate temporary 2x cleanly
                    lpJob?.cancel()
                    if (stolenByChild) {
                        // Child control (e.g. timeline slider) owned this gesture; never override its seek/tap
                    } else if (gestureKind == ActiveGestureKind.LONG_PRESS_SPEED) {
                        onLongPressEndState()
                        onAnyInteractionState()
                    } else if (gestureKind == ActiveGestureKind.HORIZONTAL_SEEK && !multiTouchAborted) {
                        onSwipeSeekCommitState(targetSeekMs)
                        onAnyInteractionState()
                    } else if (gestureKind == ActiveGestureKind.BRIGHTNESS || gestureKind == ActiveGestureKind.VOLUME) {
                        onAnyInteractionState()
                    } else if (!modalState && !movedBeyondSlop && !multiTouchAborted && gestureKind == ActiveGestureKind.NONE) {
                        val upTime = lastEventUptime
                        val tapElapsed = upTime - downTime
                        if (tapElapsed < 320L) {
                            if (lockedState) {
                                onSingleTapState()
                                onAnyInteractionState()
                            } else {
                                val tapRight = downX >= widthPx * 0.5f
                                if (upTime - lastTapMs < 270L && lastTapWasRight == tapRight) {
                                    singleTapJob?.cancel()
                                    lastTapMs = -10_000L
                                    val delta = if (tapRight) 10_000L else -10_000L
                                    onDoubleTapSeekState(delta)
                                    onAnyInteractionState()
                                    doubleTapBurst = tapRight to upTime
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
                    text = "${lpSpeedState}x SPEED",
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
                    .width(196.dp)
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

        // Sleek Double-Tap +/- 10s Feedback Pill
        AnimatedVisibility(
            visible = doubleTapBurst != null,
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.85f, animationSpec = tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(if (doubleTapBurst?.first == true) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 36.dp),
        ) {
            val isForward = doubleTapBurst?.first == true
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xCC0E0E12))
                    .border(1.dp, hudAccent.copy(alpha = 0.38f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = if (isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
                    contentDescription = null,
                    tint = hudAccent,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (isForward) "+10 sec" else "-10 sec",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
