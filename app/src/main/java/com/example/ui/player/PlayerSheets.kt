package com.example.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.StatusPill
import com.example.player.AudioDelayPolicy
import com.example.player.CinetraPlayerUiState
import com.example.player.CinetraTrackSelector
import com.example.player.DecoderPreference
import com.example.player.PlayerSettingsState
import com.example.player.UnifiedTrackInfo
import com.example.player.VideoScaleMode
import java.util.Locale

private val CinemaSheetContainer = Color(0xF50B0B10)
private val CinemaSheetBorder = Color(0x28FFFFFF)

internal data class CompactSheetLayoutSpec(
    val isLandscape: Boolean,
    val sheetMaxWidth: Dp,
    val horizontalPadding: Dp,
    val bottomPadding: Dp,
    val sectionSpacing: Dp,
    val cardPadding: Dp,
)

internal fun computeCompactSheetSpec(
    availableWidthDp: Dp,
    availableHeightDp: Dp,
    portraitMaxWidth: Dp = 560.dp,
): CompactSheetLayoutSpec {
    val hasDimensions = availableWidthDp > 0.dp && availableHeightDp > 0.dp
    val isLandscape = hasDimensions && availableWidthDp > availableHeightDp && availableWidthDp >= 480.dp
    val maxWidth = if (isLandscape) {
        (availableWidthDp * 0.62f).coerceIn(440.dp, 680.dp)
    } else {
        portraitMaxWidth
    }
    return CompactSheetLayoutSpec(
        isLandscape = isLandscape,
        sheetMaxWidth = maxWidth,
        horizontalPadding = if (isLandscape) 14.dp else 18.dp,
        bottomPadding = if (isLandscape) 12.dp else 20.dp,
        sectionSpacing = if (isLandscape) 8.dp else 12.dp,
        cardPadding = if (isLandscape) 10.dp else 13.dp,
    )
}

@Composable
internal fun CompactSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.28f)),
        )
    }
}

/**
 * Crisp thin-track (4.dp) + round-thumb (18.dp) Material 3 slider using the active Cinetra theme
 * accent (preserved unchanged). Keeps full 48.dp-class accessibility touch height.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThinAccentSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val inactiveTrackColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.20f)
    } else {
        palette.trackBackground
    }

    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        interactionSource = interactionSource,
        colors = SliderDefaults.colors(
            thumbColor = palette.accentBright,
            activeTrackColor = palette.accent,
            inactiveTrackColor = inactiveTrackColor,
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(palette.accentBright)
                    .border(2.dp, if (palette.isDark) CinemaSheetContainer else palette.surface, CircleShape),
            )
        },
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(inactiveTrackColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.accent),
                    )
                }
            }
        },
        modifier = modifier.height(34.dp),
    )
}

@Composable
internal fun DecoderSegmentedControl(
    selected: DecoderPreference,
    onSelect: (DecoderPreference) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val options = listOf(
        DecoderPreference.AUTOMATIC to "Auto",
        DecoderPreference.HARDWARE to "HW",
        DecoderPreference.SOFTWARE to "SW",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (palette.isDark) Color.White.copy(alpha = 0.06f) else palette.surfaceVariant)
            .border(1.dp, if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.glassBorder, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (pref, shortLabel) ->
            val isSelected = selected == pref
            val bg by animateColorAsState(
                targetValue = if (isSelected) palette.accent.copy(alpha = 0.30f) else Color.Transparent,
                animationSpec = tween(140),
                label = "decoder_seg_bg",
            )
            val border by animateColorAsState(
                targetValue = if (isSelected) palette.accentBright else Color.Transparent,
                animationSpec = tween(140),
                label = "decoder_seg_border",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(9.dp))
                    .clickable { onSelect(pref) }
                    .testTag("decoder_segment_${shortLabel.lowercase(Locale.US)}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) palette.accentBright else palette.textSecondary,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioManagementDialog(
    uiState: CinetraPlayerUiState,
    onSelectAudioTrack: (UnifiedTrackInfo) -> Unit,
    onAdjustAudioDelayMs: (Long) -> Unit,
    onSetSafeBoostPercent: (Int) -> Unit,
    decoderPreference: DecoderPreference = uiState.decoderPreference,
    onSelectDecoder: ((DecoderPreference) -> Unit)? = null,
    availableWidthDp: Dp = 0.dp,
    availableHeightDp: Dp = 0.dp,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spec = computeCompactSheetSpec(availableWidthDp, availableHeightDp, portraitMaxWidth = 560.dp)

    val tracksCard: @Composable () -> Unit = {
        SheetGlassSection(padding = spec.cardPadding) {
            Text(
                "Audio Tracks",
                style = MaterialTheme.typography.titleSmall,
                color = palette.accentBright,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (uiState.audioTracks.isEmpty()) {
                val fallbackSubtitle = uiState.audioCodecLabel.ifBlank {
                    uiState.inspection?.audioTracks?.firstOrNull()?.codecTag.orEmpty()
                }
                TrackChoiceRow(
                    title = "Default audio track",
                    subtitle = fallbackSubtitle,
                    selected = true,
                    compact = spec.isLandscape,
                    onClick = onDismiss,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    uiState.audioTracks.forEach { track ->
                        val (primaryLabel, secondaryLabel) = CinetraTrackSelector.formatAudioTrackDisplay(track)
                        TrackChoiceRow(
                            title = primaryLabel,
                            subtitle = secondaryLabel,
                            selected = track.isSelected,
                            compact = spec.isLandscape,
                            onClick = {
                                onSelectAudioTrack(track)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }

    val controlsColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing)) {
            SheetGlassSection(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Loudness Boost",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${100 + uiState.audioBoostPercent}% (+${uiState.audioBoostPercent}%)",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("audio_boost_percent_label"),
                    )
                }
                Text(
                    text = "Safe gain cap (150% max) prevents clipping.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                ThinAccentSlider(
                    value = uiState.audioBoostPercent.toFloat(),
                    onValueChange = { onSetSafeBoostPercent(it.toInt().coerceIn(0, 50)) },
                    valueRange = 0f..50f,
                    modifier = Modifier.testTag("audio_loudness_slider"),
                )
            }

            SheetGlassSection(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Lip-Sync Delay",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = AudioDelayPolicy.formatMs(uiState.audioDelayMs),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (uiState.audioDelayMs == 0L) palette.textSecondary else palette.accentBright,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("audio_delay_value"),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                DelayStepControl(
                    delayMs = uiState.audioDelayMs,
                    compact = spec.isLandscape,
                    onAdjust = onAdjustAudioDelayMs,
                )
            }

            if (onSelectDecoder != null) {
                SheetGlassSection(padding = spec.cardPadding) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Decoder Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accentBright,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = uiState.activeHwdecLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.emerald,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    DecoderSegmentedControl(
                        selected = decoderPreference,
                        onSelect = onSelectDecoder,
                    )
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = spec.sheetMaxWidth,
        dragHandle = { CompactSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spec.horizontalPadding)
                .padding(bottom = spec.bottomPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
        ) {
            SheetHeaderRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = "Audio & Sync",
                badge = "${uiState.audioTracks.size.coerceAtLeast(1)} track${if (uiState.audioTracks.size <= 1) "" else "s"}",
                compact = spec.isLandscape,
            )

            if (spec.isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) { tracksCard() }
                    Box(modifier = Modifier.weight(1.05f)) { controlsColumn() }
                }
            } else {
                tracksCard()
                controlsColumn()
            }

            SheetDoneButton(onDismiss = onDismiss, compact = spec.isLandscape)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedSelectionDialog(
    currentSpeed: Float,
    longPressSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    availableWidthDp: Dp = 0.dp,
    availableHeightDp: Dp = 0.dp,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spec = computeCompactSheetSpec(availableWidthDp, availableHeightDp, portraitMaxWidth = 520.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = spec.sheetMaxWidth,
        dragHandle = { CompactSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spec.horizontalPadding)
                .padding(bottom = spec.bottomPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Speed,
                title = "Playback Speed",
                badge = "${formatSpeedBadge(currentSpeed)}x",
                compact = spec.isLandscape,
            )

            SheetGlassSection(padding = spec.cardPadding) {
                Text(
                    "Normal Speed",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OrderedSpeedChipGrid(
                    currentSpeed = currentSpeed,
                    singleRow = spec.isLandscape,
                    compact = spec.isLandscape,
                    onSelectSpeed = onSelectSpeed,
                )
            }

            SheetGlassSection(padding = spec.cardPadding) {
                Text(
                    "Long-Press Hold Boost (${formatSpeedBadge(longPressSpeed)}x)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Separate speed while pressing and holding the video.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        SpeedGridChip(
                            label = "${formatSpeedBadge(lpSpeed)}x",
                            selected = longPressSpeed == lpSpeed,
                            compact = spec.isLandscape,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("long_press_speed_${formatSpeedBadge(lpSpeed)}"),
                        )
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss, compact = spec.isLandscape)
        }
    }
}

@Composable
private fun OrderedSpeedChipGrid(
    currentSpeed: Float,
    singleRow: Boolean,
    compact: Boolean,
    onSelectSpeed: (Float) -> Unit,
) {
    val speeds = CinetraTrackSelector.ORDERED_PLAYBACK_SPEEDS
    if (singleRow) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            speeds.forEach { speed ->
                SpeedGridChip(
                    label = "${formatSpeedBadge(speed)}x",
                    selected = currentSpeed == speed,
                    compact = true,
                    onClick = { onSelectSpeed(speed) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("speed_chip_${formatSpeedBadge(speed)}"),
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            speeds.chunked(4).forEach { rowSpeeds ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowSpeeds.forEach { speed ->
                        SpeedGridChip(
                            label = "${formatSpeedBadge(speed)}x",
                            selected = currentSpeed == speed,
                            compact = compact,
                            onClick = { onSelectSpeed(speed) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("speed_chip_${formatSpeedBadge(speed)}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedGridChip(
    label: String,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(140),
        label = "speed_chip_bg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) palette.accentBright else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(140),
        label = "speed_chip_border",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 44.dp else 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 2.dp else 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (compact) 12.sp else 13.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (selected) Color.White else palette.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun DelayStepControl(
    delayMs: Long,
    compact: Boolean,
    onAdjust: (Long) -> Unit,
) {
    val palette = CinetraTheme.palette
    val minH = if (compact) 44.dp else 48.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassButton(
            onClick = { onAdjust(AudioDelayPolicy.step(delayMs, -AudioDelayPolicy.STEP_MS)) },
            accentGlow = false,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = minH)
                .testTag("audio_delay_minus"),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Default.Remove, contentDescription = "Decrease audio delay", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("${AudioDelayPolicy.STEP_MS}", color = palette.textPrimary, fontSize = 12.sp, maxLines = 1)
        }
        GlassButton(
            onClick = { onAdjust(AudioDelayPolicy.reset()) },
            accentGlow = false,
            modifier = Modifier
                .weight(0.85f)
                .defaultMinSize(minHeight = minH)
                .testTag("audio_delay_reset"),
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(
                "Reset",
                color = if (delayMs == 0L) palette.textSecondary else palette.accentBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        GlassButton(
            onClick = { onAdjust(AudioDelayPolicy.step(delayMs, AudioDelayPolicy.STEP_MS)) },
            accentGlow = false,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = minH)
                .testTag("audio_delay_plus"),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = "Increase audio delay", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("${AudioDelayPolicy.STEP_MS}", color = palette.textPrimary, fontSize = 12.sp, maxLines = 1)
        }
    }
    Text(
        text = "Step ${AudioDelayPolicy.STEP_MS} ms • Range ±10 s",
        style = MaterialTheme.typography.labelSmall,
        color = palette.textSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerQuickSettingsDialog(
    uiState: CinetraPlayerUiState,
    settings: PlayerSettingsState,
    sleepRemainingMinutes: Int?,
    onSelectDecoder: (DecoderPreference) -> Unit,
    onSelectVideoTrack: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectSleepMinutes: (Int?) -> Unit,
    isLandscape: Boolean = false,
    onToggleOrientation: (() -> Unit)? = null,
    onSelectScaleMode: ((VideoScaleMode) -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    onToggleDataSaver: ((Boolean) -> Unit)? = null,
    onSelectServer: ((Int) -> Unit)? = null,
    onSwitchToEmbedServer: ((PlaybackServerOption) -> Unit)? = null,
    onReplayPlayerTour: (() -> Unit)? = null,
    availableWidthDp: Dp = 0.dp,
    availableHeightDp: Dp = 0.dp,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spec = computeCompactSheetSpec(availableWidthDp, availableHeightDp, portraitMaxWidth = 560.dp)
    val realVideoTracks = remember(uiState.videoTracks) {
        CinetraTrackSelector.filterSelectableVideoTracks(uiState.videoTracks)
    }

    val leftColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing)) {
            // Stream Info Card
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            if (palette.isDark) {
                                listOf(palette.accent.copy(alpha = 0.16f), Color(0x55121216))
                            } else {
                                listOf(palette.accent.copy(alpha = 0.08f), Color.White.copy(alpha = 0.85f))
                            }
                        )
                    )
                    .border(1.dp, palette.accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                    .padding(spec.cardPadding)
                    .testTag("player_stream_info_card"),
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Stream & Format Info", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    val container = uiState.inspection?.containerLabel?.takeIf { it.isNotBlank() } ?: "Auto-probed"
                    val res = if (uiState.videoWidth > 0 && uiState.videoHeight > 0) {
                        val fps = if (uiState.videoFps > 0f) " @ ${String.format(Locale.US, "%.2f", uiState.videoFps)} fps" else ""
                        "${uiState.videoWidth}×${uiState.videoHeight}$fps"
                    } else "Probing…"
                    Text(
                        text = "$container • $res",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    val vCodec = uiState.videoCodecLabel.ifBlank { "—" }
                    val aCodec = uiState.audioCodecLabel.ifBlank { "—" }
                    val ch = if (uiState.audioChannelCount > 0) " (${uiState.audioChannelCount}ch)" else ""
                    val sr = if (uiState.audioSampleRate > 0) " ${uiState.audioSampleRate / 1000}kHz" else ""
                    Text(
                        text = "V: $vCodec • A: $aCodec$ch$sr",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "Decoder: ${uiState.activeHwdecLabel} • ${realVideoTracks.size}V / ${uiState.audioTracks.size}A / ${uiState.subtitleTracks.size}S",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.emerald,
                    )
                }
            }

            // Multi-server Switcher (when multiple servers are available)
            if (uiState.serverOptions.size > 1) {
                SheetGlassSection(padding = spec.cardPadding) {
                    Text(
                        "Playback Servers",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        uiState.serverOptions.forEachIndexed { idx, srv ->
                            val label = buildString {
                                append(srv.label)
                                if (srv.quality.isNotBlank()) append(" (${srv.quality})")
                            }
                            CinemaSelectablePill(
                                label = label,
                                selected = idx == uiState.activeServerIndex,
                                compact = spec.isLandscape,
                                onClick = {
                                    if (srv.embedMode) {
                                        onDismiss()
                                        onSwitchToEmbedServer?.invoke(srv)
                                    } else {
                                        onSelectServer?.invoke(idx)
                                    }
                                },
                                modifier = Modifier.testTag("player_server_chip_$idx"),
                            )
                        }
                    }
                }
            }

            // Video Quality & Data Saver (real video tracks only — MKV attachments/cover art filtered out)
            if (realVideoTracks.size > 1 || onToggleDataSaver != null) {
                SheetGlassSection(padding = spec.cardPadding) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Video Quality",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accentBright,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (uiState.isDataSaverActive) {
                            StatusPill(label = "Data Saver 720p", color = palette.accentBright)
                        }
                    }
                    if (realVideoTracks.size > 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            realVideoTracks.forEach { track ->
                                CinemaSelectablePill(
                                    label = CinetraTrackSelector.formatVideoQualityLabel(track),
                                    selected = track.isSelected,
                                    compact = spec.isLandscape,
                                    onClick = { onSelectVideoTrack(track.index) },
                                )
                            }
                        }
                    }
                    if (onToggleDataSaver != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (uiState.isMeteredConnection) {
                                    "Mobile Data Saver (720p max)"
                                } else {
                                    "Data Saver (720p on mobile)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                            )
                            CinemaSelectablePill(
                                label = if (settings.dataSaverEnabled) "On" else "Off",
                                selected = settings.dataSaverEnabled,
                                compact = true,
                                onClick = { onToggleDataSaver(!settings.dataSaverEnabled) },
                                modifier = Modifier.testTag("player_sheet_data_saver_toggle"),
                            )
                        }
                    }
                }
            }

            // Decoder Preference (same core HW -> SW)
            SheetGlassSection(padding = spec.cardPadding) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                    Text(
                        "Decoder Mode",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                DecoderSegmentedControl(
                    selected = uiState.decoderPreference,
                    onSelect = onSelectDecoder,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "MediaCodec HW decoding with auto SW fallback inside Cinetra Player.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }

            // Sleep Timer
            SheetGlassSection(padding = spec.cardPadding) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (sleepRemainingMinutes != null) "Sleep Timer (${sleepRemainingMinutes}m)" else "Sleep Timer",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf<Int?>(null, 15, 30, 45, 60).forEach { mins ->
                        SpeedGridChip(
                            label = mins?.let { "${it}m" } ?: "Off",
                            selected = sleepRemainingMinutes == mins,
                            compact = spec.isLandscape,
                            onClick = { onSelectSleepMinutes(mins) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    val rightColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing)) {
            // Ordered Playback Speed + separate Long-Press Hold Boost
            SheetGlassSection(padding = spec.cardPadding) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                    Text(
                        "Speed (${formatSpeedBadge(uiState.normalSpeed)}x)",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OrderedSpeedChipGrid(
                    currentSpeed = uiState.normalSpeed,
                    singleRow = false,
                    compact = spec.isLandscape,
                    onSelectSpeed = onSelectSpeed,
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Long-Press Boost (${formatSpeedBadge(settings.longPressSpeed)}x)",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        SpeedGridChip(
                            label = "${formatSpeedBadge(lpSpeed)}x",
                            selected = settings.longPressSpeed == lpSpeed,
                            compact = spec.isLandscape,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Aspect Ratio, Screen Orientation, PiP & Track Shortcuts
            if (onSelectScaleMode != null || onToggleOrientation != null || onOpenSubtitles != null || onOpenAudio != null || onEnterPip != null) {
                SheetGlassSection(padding = spec.cardPadding) {
                    if (onSelectScaleMode != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AspectRatio, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                            Text(
                                "Aspect Ratio (${uiState.scaleMode.label})",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.accentBright,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            VideoScaleMode.entries.forEach { mode ->
                                SpeedGridChip(
                                    label = mode.label,
                                    selected = uiState.scaleMode == mode,
                                    compact = spec.isLandscape,
                                    onClick = { onSelectScaleMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    if (onToggleOrientation != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                                Text("Orientation", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(
                                onClick = onToggleOrientation,
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                            ) {
                                Text(if (isLandscape) "Landscape" else "Portrait / Auto", color = palette.accentBright, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (onEnterPip != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                                Text("Picture in Picture", color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(
                                onClick = onEnterPip,
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                            ) {
                                Text("Open PiP", color = palette.accentBright, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (onOpenSubtitles != null && onOpenAudio != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassButton(
                                onClick = onOpenSubtitles,
                                accentGlow = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = if (spec.isLandscape) 42.dp else 46.dp),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Subtitles", color = palette.textPrimary, fontSize = 13.sp)
                            }
                            GlassButton(
                                onClick = onOpenAudio,
                                accentGlow = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = if (spec.isLandscape) 42.dp else 46.dp),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Audio", color = palette.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = spec.sheetMaxWidth,
        dragHandle = { CompactSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spec.horizontalPadding)
                .padding(bottom = spec.bottomPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Settings,
                title = "Cinetra Player",
                badge = if (uiState.isUsingSoftwareFallback) "SW" else "HW",
                compact = spec.isLandscape,
            )

            if (spec.isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(1f)) { leftColumn() }
                    Box(modifier = Modifier.weight(1f)) { rightColumn() }
                }
            } else {
                leftColumn()
                rightColumn()
            }

            if (onReplayPlayerTour != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onReplayPlayerTour()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("player_tour_replay_btn"),
                ) {
                    Text(
                        text = "Player Tour (বাংলা গাইড)",
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            SheetDoneButton(onDismiss = onDismiss, compact = spec.isLandscape)
        }
    }
}

@Composable
private fun SheetDoneButton(onDismiss: () -> Unit, compact: Boolean = false) {
    val palette = CinetraTheme.palette
    GlassButton(
        onClick = onDismiss,
        accentGlow = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) 44.dp else 48.dp),
    ) {
        Text(
            "Done",
            color = if (palette.isDark) Color.White else palette.onAccent,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SheetHeaderRow(
    icon: ImageVector,
    title: String,
    badge: String,
    compact: Boolean = false,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(if (compact) 32.dp else 36.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.20f))
                    .border(1.dp, palette.accentBright.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(if (compact) 17.dp else 19.dp))
            }
            Text(
                title,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        StatusPill(label = badge, color = palette.accentBright)
    }
}

@Composable
private fun SheetGlassSection(
    padding: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (palette.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.03f),
                            Color(0x4016161B),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            Color.White.copy(alpha = 0.80f),
                        )
                    }
                )
            )
            .border(1.dp, if (palette.isDark) CinemaSheetBorder else palette.glassBorder, RoundedCornerShape(14.dp))
            .padding(padding),
    ) {
        content()
    }
}

@Composable
private fun CinemaSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(150),
        label = "pill_bg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) palette.accentBright else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(150),
        label = "pill_border",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 42.dp else 46.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 13.dp, vertical = if (compact) 6.dp else 8.dp),
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = palette.accentBright,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = if (selected) Color.White else palette.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TrackChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.04f),
        animationSpec = tween(150),
        label = "track_row_bg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) palette.accentBright.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f),
        animationSpec = tween(150),
        label = "track_row_border",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) 46.dp else 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 7.dp else 9.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = if (selected) Color.White else palette.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) palette.accent else Color.Transparent)
                .border(1.5.dp, if (selected) palette.accentBright else Color.White.copy(alpha = 0.30f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

internal fun formatSpeedBadge(speed: Float): String = when {
    speed == 1.0f -> "1"
    speed == 2.0f -> "2"
    speed == 3.0f -> "3"
    else -> speed.toString().trimEnd('0').trimEnd('.')
}
