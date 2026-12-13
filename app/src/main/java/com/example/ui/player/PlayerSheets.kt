package com.example.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.StatusPill
import com.example.player.DecoderPreference
import com.example.player.PlaybackEnginePreference
import com.example.player.PlayerSettingsState
import com.example.player.UnifiedPlayerUiState
import com.example.player.UnifiedTrackInfo
import com.example.player.VideoScaleMode

private val CinemaSheetContainer = Color(0xF50B0B10)
private val CinemaSheetBorder = Color(0x28FFFFFF)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleManagementDialog(
    uiState: UnifiedPlayerUiState,
    settings: PlayerSettingsState,
    onSelectSubtitle: (UnifiedTrackInfo?) -> Unit,
    onImportSubtitleClick: () -> Unit,
    onUpdateSubtitleStyle: (sizeSp: Float, colorArgb: Long, bottomFraction: Float) -> Unit,
    onAdjustSubtitleDelayMs: (Long) -> Unit,
    onSwitchToLibVlc: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = 560.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Subtitles,
                title = "Subtitles",
                badge = "${uiState.subtitleTracks.size} track${if (uiState.subtitleTracks.size == 1) "" else "s"}",
            )

            SheetGlassSection {
                Text(
                    "Available Tracks",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))

                val anySubSelected = uiState.subtitleTracks.any { it.isSelected }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TrackChoiceRow(
                        title = "Off",
                        subtitle = "Hide captions",
                        selected = !anySubSelected,
                        onClick = {
                            onSelectSubtitle(null)
                            onDismiss()
                        },
                    )

                    if (uiState.subtitleTracks.isEmpty()) {
                        Text(
                            text = "No embedded subtitles found. Import an .SRT, .ASS, .SSA, .VTT, .SUB, or .SUP file below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        )
                    } else {
                        uiState.subtitleTracks.forEach { track ->
                            val subMeta = listOfNotNull(
                                if (track.isExternal) "External" else "Embedded",
                                track.language?.uppercase(),
                                track.codec?.takeIf { it.isNotBlank() },
                            ).joinToString(" • ")
                            TrackChoiceRow(
                                title = track.label,
                                subtitle = subMeta,
                                selected = track.isSelected,
                                onClick = {
                                    onSelectSubtitle(track)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                GlassButton(
                    onClick = onImportSubtitleClick,
                    accentGlow = false,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("import_subtitle_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Subtitle (.SRT / .ASS / .VTT / .SUB)", color = palette.textPrimary)
                }
            }

            SheetGlassSection {
                Text(
                    "Text Size • ${settings.subtitleSizeSp.toInt()}sp",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = settings.subtitleSizeSp,
                    onValueChange = { onUpdateSubtitleStyle(it, settings.subtitleColorArgb, settings.subtitleBottomFraction) },
                    valueRange = 12f..32f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )

                Text(
                    "Caption Color",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerSettingsState.SUBTITLE_COLORS.forEach { (name, argb) ->
                        val selected = settings.subtitleColorArgb == argb
                        val swatchColor = Color(argb.toInt())
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBright else CinemaSheetBorder,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onUpdateSubtitleStyle(settings.subtitleSizeSp, argb, settings.subtitleBottomFraction)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = name,
                                    tint = CinetraColorMath.contrastingForeground(swatchColor),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Bottom Clearance • ${(settings.subtitleBottomFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = settings.subtitleBottomFraction,
                    onValueChange = { onUpdateSubtitleStyle(settings.subtitleSizeSp, settings.subtitleColorArgb, it) },
                    valueRange = 0.04f..0.28f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
            }

            SheetGlassSection {
                Text(
                    "Subtitle Sync Delay",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.capabilities.supportsSubtitleDelay) {
                    DelayStepControl(
                        delayMs = uiState.subtitleDelayMs,
                        onAdjust = onAdjustSubtitleDelayMs,
                    )
                } else {
                    Text(
                        "Live subtitle timing shift requires the LibVLC engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassButton(
                        onClick = onSwitchToLibVlc,
                        accentGlow = false,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Switch to LibVLC at Current Timestamp", color = palette.accentBright)
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioManagementDialog(
    uiState: UnifiedPlayerUiState,
    onSelectAudioTrack: (UnifiedTrackInfo) -> Unit,
    onAdjustAudioDelayMs: (Long) -> Unit,
    onSetSafeBoostPercent: (Int) -> Unit,
    onSwitchToLibVlc: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = 560.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = "Audio & Boost",
                badge = "${uiState.audioTracks.size.coerceAtLeast(1)} track${if (uiState.audioTracks.size <= 1) "" else "s"}",
            )

            SheetGlassSection {
                Text(
                    "Audio Tracks",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.audioTracks.isEmpty()) {
                    TrackChoiceRow(
                        title = "Default audio track",
                        subtitle = uiState.inspection?.audioTracks?.firstOrNull()?.mimeType.orEmpty(),
                        selected = true,
                        onClick = onDismiss,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.audioTracks.forEach { track ->
                            val details = listOfNotNull(
                                track.language?.uppercase(),
                                track.codec?.takeIf { it.isNotBlank() },
                            ).joinToString(" • ")
                            TrackChoiceRow(
                                title = track.label,
                                subtitle = details,
                                selected = track.isSelected,
                                onClick = {
                                    onSelectAudioTrack(track)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }

            SheetGlassSection {
                Text(
                    text = "Safe Loudness Boost (+${uiState.audioBoostPercent}%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Hardware-safe gain cap (+8 dB / 150%) prevents clipping.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Slider(
                    value = uiState.audioBoostPercent.toFloat(),
                    onValueChange = { onSetSafeBoostPercent(it.toInt()) },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
            }

            SheetGlassSection {
                Text(
                    "Audio Lip-Sync Delay",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.capabilities.supportsAudioDelay) {
                    DelayStepControl(
                        delayMs = uiState.audioDelayMs,
                        onAdjust = onAdjustAudioDelayMs,
                    )
                } else {
                    Text(
                        "Live audio delay compensation requires the LibVLC engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassButton(
                        onClick = onSwitchToLibVlc,
                        accentGlow = false,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Switch to LibVLC at Current Timestamp", color = palette.accentBright)
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss)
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
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = 520.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Speed,
                title = "Playback Speed",
                badge = "${formatSpeedBadge(currentSpeed)}x",
            )

            SheetGlassSection {
                Text(
                    "Normal Speed",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val coreSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    coreSpeeds.forEach { speed ->
                        CinemaSelectablePill(
                            label = "${formatSpeedBadge(speed)}x",
                            selected = currentSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.25f, 1.75f).forEach { extraSpeed ->
                        CinemaSelectablePill(
                            label = "${formatSpeedBadge(extraSpeed)}x",
                            selected = currentSpeed == extraSpeed,
                            onClick = { onSelectSpeed(extraSpeed) },
                        )
                    }
                }
            }

            SheetGlassSection {
                Text(
                    "Long-Press Hold Boost (${formatSpeedBadge(longPressSpeed)}x)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        CinemaSelectablePill(
                            label = "${formatSpeedBadge(lpSpeed)}x",
                            selected = longPressSpeed == lpSpeed,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                        )
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EngineSelectionDialog(
    uiState: UnifiedPlayerUiState,
    onSelectEnginePreference: (PlaybackEnginePreference) -> Unit,
    onSelectDecoder: (DecoderPreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = 560.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Tune,
                title = "Playback Engine",
                badge = uiState.activeEngine.displayName,
            )

            SheetGlassSection {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackEnginePreference.entries.forEach { pref ->
                        val selected = uiState.selectedEnginePreference == pref
                        TrackChoiceRow(
                            title = pref.label,
                            subtitle = pref.subtitle,
                            selected = selected,
                            onClick = { onSelectEnginePreference(pref) },
                            modifier = Modifier.testTag("player_engine_chip_${pref.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Active now: ${uiState.activeEngine.displayName} • ${uiState.decoderModeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.emerald,
                )
            }

            SheetGlassSection {
                Text(
                    "Decoder Mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DecoderPreference.entries.forEach { dec ->
                        CinemaSelectablePill(
                            label = dec.label.removeSuffix(" decoding"),
                            selected = uiState.decoderModeLabel.contains(dec.label.substringBefore(" "), ignoreCase = true),
                            onClick = { onSelectDecoder(dec) },
                        )
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss)
        }
    }
}

@Composable
private fun DelayStepControl(
    delayMs: Long,
    onAdjust: (Long) -> Unit,
) {
    val palette = CinetraTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Current offset: ${if (delayMs >= 0) "+" else ""}$delayMs ms",
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                onClick = { onAdjust(delayMs - 250L) },
                accentGlow = false,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("-250ms", color = palette.textPrimary)
            }
            GlassButton(
                onClick = { onAdjust(0L) },
                accentGlow = false,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Reset", color = palette.accentBright)
            }
            GlassButton(
                onClick = { onAdjust(delayMs + 250L) },
                accentGlow = false,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("+250ms", color = palette.textPrimary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerQuickSettingsDialog(
    uiState: UnifiedPlayerUiState,
    settings: PlayerSettingsState,
    sleepRemainingMinutes: Int?,
    onSelectEnginePreference: (PlaybackEnginePreference) -> Unit,
    onSelectDecoder: (DecoderPreference) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectSleepMinutes: (Int?) -> Unit,
    isLandscape: Boolean = false,
    onToggleOrientation: (() -> Unit)? = null,
    onSelectScaleMode: ((VideoScaleMode) -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) CinemaSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = 0.62f),
        sheetMaxWidth = 560.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Default.Settings,
                title = "Player Settings",
                badge = uiState.activeEngine.displayName,
            )

            // Detected Stream Inspection Banner
            uiState.inspection?.let { insp ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                if (palette.isDark) {
                                    listOf(palette.accent.copy(alpha = 0.16f), Color(0x55120A0E))
                                } else {
                                    listOf(palette.accent.copy(alpha = 0.08f), Color.White.copy(alpha = 0.85f))
                                }
                            )
                        )
                        .border(1.dp, palette.accent.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Stream & Format Details", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        Text(
                            text = insp.capabilitySummary.ifBlank { insp.containerLabel },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = "Active: ${uiState.activeEngine.displayName} • ${uiState.decoderModeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.emerald,
                        )
                    }
                }
            }

            // Engine & Decoder Section
            SheetGlassSection {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Playback Engine",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Active: ${uiState.activeEngine.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.emerald,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlaybackEnginePreference.entries.forEach { pref ->
                        CinemaSelectablePill(
                            label = pref.label,
                            selected = uiState.selectedEnginePreference == pref,
                            onClick = { onSelectEnginePreference(pref) },
                            modifier = Modifier.testTag("player_engine_chip_${pref.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.selectedEnginePreference.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Decoder Mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DecoderPreference.entries.forEach { dec ->
                        CinemaSelectablePill(
                            label = dec.label.removeSuffix(" decoding"),
                            selected = uiState.decoderModeLabel.contains(dec.label.substringBefore(" "), ignoreCase = true),
                            onClick = { onSelectDecoder(dec) },
                        )
                    }
                }
            }

            // Speed & Long Press Speed Section
            SheetGlassSection {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Text(
                        "Playback Speed (${formatSpeedBadge(uiState.normalSpeed)}x)",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        CinemaSelectablePill(
                            label = "${formatSpeedBadge(speed)}x",
                            selected = uiState.normalSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Long-Press Hold Boost (${formatSpeedBadge(settings.longPressSpeed)}x)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        CinemaSelectablePill(
                            label = "${formatSpeedBadge(lpSpeed)}x",
                            selected = settings.longPressSpeed == lpSpeed,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                        )
                    }
                }
            }

            // Aspect Ratio, Screen Orientation, PiP & Track Shortcuts
            if (onSelectScaleMode != null || onToggleOrientation != null || onOpenSubtitles != null || onOpenAudio != null || onEnterPip != null) {
                SheetGlassSection {
                    if (onSelectScaleMode != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AspectRatio, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                            Text(
                                "Aspect Ratio (${uiState.scaleMode.label})",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.accentBright,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VideoScaleMode.entries.forEach { mode ->
                                CinemaSelectablePill(
                                    label = mode.label,
                                    selected = uiState.scaleMode == mode,
                                    onClick = { onSelectScaleMode(mode) },
                                )
                            }
                        }
                    }

                    if (onToggleOrientation != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                                Text("Screen Orientation", color = palette.textPrimary)
                            }
                            TextButton(
                                onClick = onToggleOrientation,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text(if (isLandscape) "Landscape" else "Portrait / Auto", color = palette.accentBright)
                            }
                        }
                    }

                    if (onEnterPip != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                                Text("Picture in Picture", color = palette.textPrimary)
                            }
                            TextButton(
                                onClick = onEnterPip,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Open PiP", color = palette.accentBright)
                            }
                        }
                    }

                    if (onOpenSubtitles != null && onOpenAudio != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                onClick = onOpenSubtitles,
                                accentGlow = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Subtitles", color = palette.textPrimary)
                            }
                            GlassButton(
                                onClick = onOpenAudio,
                                accentGlow = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Audio", color = palette.textPrimary)
                            }
                        }
                    }
                }
            }

            // Sleep Timer
            SheetGlassSection {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (sleepRemainingMinutes != null) "Sleep Timer (${sleepRemainingMinutes}m left)" else "Sleep Timer",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf<Int?>(null, 15, 30, 45, 60).forEach { mins ->
                        CinemaSelectablePill(
                            label = mins?.let { "${it}m" } ?: "Off",
                            selected = sleepRemainingMinutes == mins,
                            onClick = { onSelectSleepMinutes(mins) },
                        )
                    }
                }
            }

            SheetDoneButton(onDismiss = onDismiss)
        }
    }
}

@Composable
private fun SheetDoneButton(onDismiss: () -> Unit) {
    val palette = CinetraTheme.palette
    GlassButton(
        onClick = onDismiss,
        accentGlow = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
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
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.20f))
                    .border(1.dp, palette.accentBright.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        }
        StatusPill(label = badge, color = palette.accentBright)
    }
}

@Composable
private fun SheetGlassSection(content: @Composable () -> Unit) {
    val palette = CinetraTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (palette.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.03f),
                            Color(0x40160A0E),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            Color.White.copy(alpha = 0.80f),
                        )
                    }
                )
            )
            .border(1.dp, if (palette.isDark) CinemaSheetBorder else palette.glassBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        content()
    }
}

@Composable
private fun CinemaSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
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
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = palette.accentBright,
                modifier = Modifier.size(16.dp),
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
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = if (selected) Color.White else palette.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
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
                    modifier = Modifier.size(14.dp),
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
