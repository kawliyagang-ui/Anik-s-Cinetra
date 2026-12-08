package com.example.ui.player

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
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill
import com.example.player.DecoderPreference
import com.example.player.PlaybackEngineType
import com.example.player.PlayerSettingsState
import com.example.player.UnifiedPlayerUiState
import com.example.player.UnifiedTrackInfo
import com.example.player.VideoScaleMode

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
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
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
                title = "Subtitles & Appearance",
                badge = "${uiState.subtitleTracks.size} tracks",
            )

            SheetGlassSection {
                Text("Available Tracks", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))

                val anySubSelected = uiState.subtitleTracks.any { it.isSelected }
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
                        text = "No embedded subtitles found. Import an .SRT, .ASS, .SSA, or .VTT file below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    uiState.subtitleTracks.forEach { track ->
                        val subMeta = listOfNotNull(
                            if (track.isExternal) "External" else "Embedded",
                            track.language,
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

                Spacer(modifier = Modifier.height(8.dp))
                GlassButton(
                    onClick = onImportSubtitleClick,
                    accentGlow = false,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("import_subtitle_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Subtitle (.SRT / .ASS / .VTT)", color = palette.textPrimary)
                }
            }

            SheetGlassSection {
                Text(
                    "Text Size • ${settings.subtitleSizeSp.toInt()}sp",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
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

                Text("Color", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerSettingsState.SUBTITLE_COLORS.forEach { (name, argb) ->
                        val selected = settings.subtitleColorArgb == argb
                        val swatchColor = Color(argb.toInt())
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBright else palette.glassBorder,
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
                    "Bottom Offset • ${(settings.subtitleBottomFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                )
                Slider(
                    value = settings.subtitleBottomFraction,
                    onValueChange = { onUpdateSubtitleStyle(settings.subtitleSizeSp, settings.subtitleColorArgb, it) },
                    valueRange = 0.02f..0.28f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
            }

            SheetGlassSection {
                Text("Subtitle Sync Delay", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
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
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassButton(
                        onClick = onSwitchToLibVlc,
                        accentGlow = false,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Switch to LibVLC at Current Timestamp", color = palette.accentBright)
                    }
                }
            }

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
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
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
                title = "Audio & Volume Boost",
                badge = "${uiState.audioTracks.size.coerceAtLeast(1)} track(s)",
            )

            SheetGlassSection {
                Text("Audio Track Selection", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
                if (uiState.audioTracks.isEmpty()) {
                    Text("Default audio track", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                } else {
                    uiState.audioTracks.forEach { track ->
                        TrackChoiceRow(
                            title = track.label,
                            subtitle = track.codec.orEmpty(),
                            selected = track.isSelected,
                            onClick = {
                                onSelectAudioTrack(track)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            SheetGlassSection {
                Text(
                    text = "Safe Loudness Boost (+${uiState.audioBoostPercent}%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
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
                Text("Audio Lip-Sync Delay", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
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
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassButton(
                        onClick = onSwitchToLibVlc,
                        accentGlow = false,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Switch to LibVLC at Current Timestamp", color = palette.accentBright)
                    }
                }
            }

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
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                onClick = { onAdjust(delayMs - 250L) },
                accentGlow = false,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("-250ms", color = palette.textPrimary)
            }
            GlassButton(
                onClick = { onAdjust(0L) },
                accentGlow = false,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Reset", color = palette.accentBright)
            }
            GlassButton(
                onClick = { onAdjust(delayMs + 250L) },
                accentGlow = false,
                modifier = Modifier.weight(1f),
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
    onSelectEngine: (PlaybackEngineType) -> Unit,
    onSelectDecoder: (DecoderPreference) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectLongPressSpeed: (Float) -> Unit,
    onSelectSleepMinutes: (Int?) -> Unit,
    isLandscape: Boolean = false,
    onToggleOrientation: (() -> Unit)? = null,
    onSelectScaleMode: ((VideoScaleMode) -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.verticalGradient(
                                if (palette.isDark) {
                                    listOf(palette.accent.copy(alpha = 0.14f), Color(0x4D140A10))
                                } else {
                                    listOf(palette.accent.copy(alpha = 0.08f), Color.White.copy(alpha = 0.85f))
                                }
                            )
                        )
                        .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Detected Media Stream", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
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
                Text("Playback Engine", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackEngineType.entries.forEach { engine ->
                        val selected = uiState.activeEngine == engine
                        GlassChip(
                            selected = selected,
                            onClick = { onSelectEngine(engine) },
                            label = engine.displayName,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Decoder Mode", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DecoderPreference.entries.forEach { dec ->
                        GlassChip(
                            selected = uiState.decoderModeLabel.contains(dec.label.substringBefore(" "), ignoreCase = true),
                            onClick = { onSelectDecoder(dec) },
                            label = dec.label.removeSuffix(" decoding"),
                        )
                    }
                }
            }

            // Speed & Long Press Speed Section
            SheetGlassSection {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Text("Playback Speed (${uiState.normalSpeed}x)", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerSettingsState.ALLOWED_SPEEDS.forEach { speed ->
                        GlassChip(
                            selected = uiState.normalSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                            label = "${speed}x",
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Long-Press Hold Speed (${settings.longPressSpeed}x)", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        GlassChip(
                            selected = settings.longPressSpeed == lpSpeed,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                            label = "${lpSpeed}x",
                        )
                    }
                }
            }

            // Aspect Ratio & Screen Orientation + Quick Links
            if (onSelectScaleMode != null || onToggleOrientation != null || onOpenSubtitles != null || onOpenAudio != null) {
                SheetGlassSection {
                    if (onSelectScaleMode != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AspectRatio, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                            Text("Aspect Ratio (${uiState.scaleMode.label})", style = MaterialTheme.typography.titleSmall, color = palette.accentBright)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VideoScaleMode.entries.forEach { mode ->
                                GlassChip(
                                    selected = uiState.scaleMode == mode,
                                    onClick = { onSelectScaleMode(mode) },
                                    label = mode.label,
                                )
                            }
                        }
                    }

                    if (onToggleOrientation != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                                Text("Screen Orientation", color = palette.textPrimary)
                            }
                            TextButton(onClick = onToggleOrientation) {
                                Text(if (isLandscape) "Landscape" else "Portrait / Auto", color = palette.accentBright)
                            }
                        }
                    }

                    if (onOpenSubtitles != null && onOpenAudio != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                onClick = onOpenSubtitles,
                                accentGlow = false,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Subtitle Options", color = palette.textPrimary)
                            }
                            GlassButton(
                                onClick = onOpenAudio,
                                accentGlow = false,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Audio Options", color = palette.textPrimary)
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
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf<Int?>(null, 15, 30, 45, 60).forEach { mins ->
                        GlassChip(
                            selected = sleepRemainingMinutes == mins,
                            onClick = { onSelectSleepMinutes(mins) },
                            label = mins?.let { "${it}m" } ?: "Off",
                        )
                    }
                }
            }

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
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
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
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = if (palette.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.03f),
                            Color(0x38180A12),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.90f),
                            Color.White.copy(alpha = 0.78f),
                        )
                    }
                )
            )
            .border(1.dp, palette.glassBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        content()
    }
}

@Composable
private fun TrackChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = palette.accentBright,
                unselectedColor = palette.textSecondary,
            ),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Column {
            Text(title, color = palette.textPrimary, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
