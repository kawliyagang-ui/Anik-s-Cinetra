package com.example.ui.player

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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.example.player.PlaybackEnginePreference
import com.example.player.PlaybackEngineType
import com.example.player.PlaybackProgressPolicy
import com.example.player.UnifiedPlayerUiState
import com.example.player.UniversalPlaybackItem
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

private val GlassSurfaceDark = Color(0x9E0D0D12)
private val GlassBorderSubtle = Color(0x2EFFFFFF)

@Composable
internal fun CinemaTopBar(
    item: UniversalPlaybackItem,
    uiState: UnifiedPlayerUiState,
    canEnterPip: Boolean,
    onBack: () -> Unit,
    onEngineBadgeClick: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val titleShadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 6f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.90f),
                        Color.Black.copy(alpha = 0.50f),
                        Color.Transparent,
                    )
                )
            )
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(GlassSurfaceDark)
                        .border(1.dp, GlassBorderSubtle, CircleShape)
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
                        style = MaterialTheme.typography.titleMedium.copy(shadow = titleShadow),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaLine = buildString {
                        if (item.subtitle.isNotBlank()) append(item.subtitle)
                        uiState.inspection?.containerLabel?.takeIf { it.isNotBlank() && it != "Unknown" }?.let { container ->
                            if (isNotEmpty()) append(" • ")
                            append(container)
                        }
                    }
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall.copy(shadow = titleShadow),
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Tappable Engine Badge (Auto · Media3 / Auto · LibVLC / Media3 / LibVLC)
                val shortEngine = if (uiState.activeEngine == PlaybackEngineType.LIBVLC) "LibVLC" else "Media3"
                val badgeLabel = when (uiState.selectedEnginePreference) {
                    PlaybackEnginePreference.AUTO -> "Auto · $shortEngine"
                    PlaybackEnginePreference.MEDIA3_EXOPLAYER -> "Media3"
                    PlaybackEnginePreference.LIBVLC -> "LibVLC"
                }
                val isVlc = uiState.activeEngine == PlaybackEngineType.LIBVLC
                val dotColor = if (isVlc) palette.amber else hudAccent

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(GlassSurfaceDark)
                        .border(1.dp, dotColor.copy(alpha = 0.50f), RoundedCornerShape(999.dp))
                        .clickable(onClick = onEngineBadgeClick)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("player_engine_badge"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(GlassSurfaceDark)
                        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(999.dp)),
                ) {
                    if (canEnterPip) {
                        IconButton(
                            onClick = onEnterPip,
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
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_more_options_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Player Settings",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CinemaCenterTransport(
    isPlaying: Boolean,
    onRewind10: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward10: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CinemaSkipButton(
            icon = Icons.Default.Replay10,
            label = "-10s",
            contentDescription = "Rewind 10 seconds",
            testTag = "universal_player_rewind_10",
            onClick = onRewind10,
        )

        CinemaPlayPauseButton(
            isPlaying = isPlaying,
            onClick = onTogglePlayPause,
        )

        CinemaSkipButton(
            icon = Icons.Default.Forward10,
            label = "+10s",
            contentDescription = "Forward 10 seconds",
            testTag = "universal_player_forward_10",
            onClick = onForward10,
        )
    }
}

@Composable
private fun CinemaSkipButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "skip_btn_scale",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xB316161D), Color(0x990A0A0E))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White),
                    onClick = onClick,
                )
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = "tnum",
                shadow = Shadow(color = Color.Black.copy(alpha = 0.9f), blurRadius = 4f),
            ),
            color = Color.White.copy(alpha = 0.82f),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun CinemaPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "play_btn_scale",
    )

    Box(
        modifier = Modifier
            .size(90.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = 0.34f),
                        palette.accent.copy(alpha = 0.12f),
                        Color.Transparent,
                    )
                )
            )
            .border(1.5.dp, hudAccent.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.accentDeep, palette.accent, hudAccent)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White),
                    onClick = onClick,
                )
                .testTag("universal_player_play_pause"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

@Composable
internal fun CinemaBottomControlsPanel(
    uiState: UnifiedPlayerUiState,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    bufferedPositionMs: Long,
    sleepTimerMinutes: Int?,
    isLandscape: Boolean,
    canEnterPip: Boolean,
    nextPlaylistItem: UniversalPlaybackItem?,
    onScrubStart: (Long) -> Unit,
    onScrubUpdate: (Long) -> Unit,
    onScrubCancel: () -> Unit,
    onScrubCommit: (Long) -> Unit,
    onToggleOrientation: () -> Unit,
    onLockClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitlesClick: () -> Unit,
    onAudioClick: () -> Unit,
    onAspectClick: () -> Unit,
    onEngineClick: () -> Unit,
    onPipClick: () -> Unit,
    onMoreClick: () -> Unit,
    onNextClick: (UniversalPlaybackItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val hasValidDuration = uiState.durationMs > 0L
    val safeDur = uiState.durationMs.coerceAtLeast(1L)
    val shownPos = if (isScrubbing) scrubPositionMs else uiState.currentPositionMs
    val remainingMs = if (hasValidDuration) (uiState.durationMs - shownPos).coerceAtLeast(0L) else 0L
    val progressFraction = if (hasValidDuration) (shownPos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (hasValidDuration) (bufferedPositionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.56f),
                        Color.Black.copy(alpha = 0.94f),
                    )
                )
            )
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 26.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Timeline + Floating Scrub Time Bubble
        CinemaTimelineWithScrubBubble(
            progress = progressFraction,
            buffered = bufferedFraction,
            isScrubbing = isScrubbing,
            scrubPositionMs = scrubPositionMs,
            durationMs = uiState.durationMs,
            onScrubStart = onScrubStart,
            onScrubUpdate = onScrubUpdate,
            onScrubCancel = onScrubCancel,
            onScrubCommit = onScrubCommit,
        )

        // Current / Total / Remaining timestamps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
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
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "/",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.42f),
                )
                Text(
                    text = formatDurationMs(uiState.durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = Color.White.copy(alpha = 0.72f),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (sleepTimerMinutes != null) {
                    Text(
                        text = "${sleepTimerMinutes}m sleep",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = hudAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x990D0D12))
                            .border(1.dp, hudAccent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                if (hasValidDuration) {
                    Text(
                        text = "−${formatDurationMs(remainingMs)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.74f),
                    )
                }
            }
        }

        // Responsive Bottom Action Row (decluttered on compact portrait)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 640.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isWide) 6.dp else 2.dp),
                ) {
                    CinemaActionChip(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        label = "Audio",
                        showLabel = isWide,
                        onClick = onAudioClick,
                    )
                    CinemaActionChip(
                        icon = Icons.Default.Subtitles,
                        label = "Subs",
                        showLabel = isWide,
                        highlighted = uiState.subtitleTracks.any { it.isSelected },
                        onClick = onSubtitlesClick,
                    )
                    CinemaActionChip(
                        icon = Icons.Default.Speed,
                        label = "${formatSpeedBadge(uiState.normalSpeed)}x",
                        showLabel = true,
                        highlighted = uiState.normalSpeed != 1.0f,
                        onClick = onSpeedClick,
                    )
                    if (isWide) {
                        CinemaActionChip(
                            icon = Icons.Default.AspectRatio,
                            label = uiState.scaleMode.label,
                            showLabel = true,
                            onClick = onAspectClick,
                        )
                        CinemaActionChip(
                            icon = Icons.Default.Tune,
                            label = uiState.selectedEnginePreference.label,
                            showLabel = true,
                            onClick = onEngineClick,
                        )
                        if (canEnterPip) {
                            CinemaActionChip(
                                icon = Icons.Default.PictureInPictureAlt,
                                label = "PiP",
                                showLabel = true,
                                onClick = onPipClick,
                            )
                        }
                    }
                    CinemaActionChip(
                        icon = Icons.Default.LockOpen,
                        label = "Lock",
                        showLabel = isWide,
                        onClick = onLockClick,
                    )
                    if (!isWide) {
                        CinemaActionChip(
                            icon = Icons.Default.MoreHoriz,
                            label = "More",
                            showLabel = false,
                            onClick = onMoreClick,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (nextPlaylistItem != null) {
                        GlassButton(
                            onClick = { onNextClick(nextPlaylistItem) },
                            accentGlow = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Next", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next Episode",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleOrientation,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GlassSurfaceDark)
                            .border(1.dp, GlassBorderSubtle, CircleShape),
                    ) {
                        Icon(
                            imageVector = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isLandscape) "Exit Fullscreen" else "Rotate to Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaTimelineWithScrubBubble(
    progress: Float,
    buffered: Float,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    durationMs: Long,
    onScrubStart: (Long) -> Unit,
    onScrubUpdate: (Long) -> Unit,
    onScrubCancel: () -> Unit,
    onScrubCommit: (Long) -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    val safeDur by rememberUpdatedState(durationMs)
    val density = LocalDensity.current

    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 7.dp else 4.dp,
        animationSpec = tween(140),
        label = "timeline_track_height",
    )
    val thumbSize by animateDpAsState(
        targetValue = if (isScrubbing) 22.dp else 14.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "timeline_thumb_size",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val clampedProgress = progress.coerceIn(0f, 1f)
        val clampedBuffered = buffered.coerceIn(clampedProgress, 1f)

        // Floating Scrub Time Bubble (only while scrubbing; clamped to stay inside screen bounds)
        AnimatedVisibility(
            visible = isScrubbing && durationMs > 0L,
            enter = fadeIn(tween(90)) + scaleIn(initialScale = 0.88f, animationSpec = tween(100)),
            exit = fadeOut(tween(110)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    val bubbleWidthPx = with(density) { 176.dp.toPx() }
                    val rawX = clampedProgress * totalWidthPx - (bubbleWidthPx / 2f)
                    val maxOffsetX = (totalWidthPx - bubbleWidthPx).coerceAtLeast(0f)
                    IntOffset(x = rawX.coerceIn(0f, maxOffsetX).roundToInt(), y = with(density) { (-38).dp.roundToPx() })
                },
        ) {
            val remaining = (durationMs - scrubPositionMs).coerceAtLeast(0L)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .widthIn(min = 152.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEB0D0D12))
                    .border(1.dp, hudAccent.copy(alpha = 0.70f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("player_scrub_preview_pill"),
            ) {
                Text(
                    text = formatDurationMs(scrubPositionMs),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "• −${formatDurationMs(remaining)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = hudAccent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Minimum 48dp hit target consuming drag events so PlayerGesturesOverlay never steals scrubbing
        Box(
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
                                    cancelled = true
                                    break
                                }
                                if (!pointer.pressed) {
                                    lastX = pointer.position.x
                                    pointer.consume()
                                    break
                                }
                                lastX = pointer.position.x
                                pointer.consume()
                                onScrubUpdate(positionToMs(lastX))
                            }
                        } catch (ce: CancellationException) {
                            cancelled = true
                            onScrubCancel()
                            throw ce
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
            // Remaining Track Background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                // Buffered Track
                if (buffered > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(clampedBuffered)
                            .height(trackHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.44f)),
                    )
                }
                // Played Track in Cinetra Red Gradient
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedProgress)
                        .height(trackHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(palette.accentDeep, palette.accent, hudAccent)
                            )
                        ),
                )
            }

            // Glowing Circular Thumb with Halo
            val thumbOuterSize = if (isScrubbing) 34.dp else 20.dp
            val outerRadiusPx = with(density) { (thumbOuterSize / 2).toPx() }
            val thumbOffsetX = ((clampedProgress * totalWidthPx) - outerRadiusPx).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(x = thumbOffsetX, y = 0) }
                    .size(thumbOuterSize)
                    .clip(CircleShape)
                    .background(if (isScrubbing) palette.accent.copy(alpha = 0.34f) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(hudAccent)
                        .border(2.dp, Color.White, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun CinemaActionChip(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) palette.accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = if (showLabel) 10.dp else 12.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) hudAccent else Color.White,
            modifier = Modifier.size(20.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                color = if (highlighted) hudAccent else Color(0xFFF3F3F7),
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CinemaStatusPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD90C0C11))
            .border(1.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 20.dp, vertical = 11.dp)
            .testTag("player_status_pill"),
    ) {
        CircularProgressIndicator(
            color = hudAccent,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun CinemaLockPill(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val hudAccent = if (palette.isDark) palette.accentBright else palette.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xD90C0C11))
            .border(1.dp, hudAccent.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
            .clickable(onClick = onUnlock)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("player_unlock_button"),
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Unlock player controls",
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

@Composable
internal fun CinemaErrorCard(
    errorTitle: String,
    errorDetail: String,
    activeEngine: PlaybackEngineType,
    altEngine: PlaybackEngineType,
    onTryOtherEngine: () -> Unit,
    onRetrySameEngine: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        if (palette.isDark) {
                            listOf(Color(0xF5151218), Color(0xF50A0A0E))
                        } else {
                            listOf(Color(0xFAFFFFFF), Color(0xF2F7F7FA))
                        }
                    )
                )
                .border(1.dp, palette.accent.copy(alpha = 0.48f), RoundedCornerShape(26.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.18f))
                    .border(1.dp, palette.accentBright.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Playback Error",
                    tint = palette.accentBright,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = errorTitle,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = errorDetail,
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
                    onClick = onTryOtherEngine,
                    accentGlow = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("player_try_other_engine_button"),
                ) {
                    Text(
                        text = "Try ${altEngine.displayName}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassButton(
                    onClick = onBack,
                    accentGlow = false,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("player_error_back_button"),
                ) {
                    Text("Back", color = palette.textPrimary)
                }
            }
            TextButton(
                onClick = onRetrySameEngine,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry ${activeEngine.displayName}", color = palette.textSecondary)
            }
        }
    }
}
