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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraColors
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101014),
        contentColor = CinetraColors.Chalk,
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
                Text("Available Tracks", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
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
                        color = CinetraColors.Ash,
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
                OutlinedButton(
                    onClick = onImportSubtitleClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("import_subtitle_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = CinetraColors.CrimsonBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Subtitle (.SRT / .ASS / .VTT)", color = CinetraColors.Chalk)
                }
            }

            SheetGlassSection {
                Text(
                    "Text Size • ${settings.subtitleSizeSp.toInt()}sp",
                    style = MaterialTheme.typography.titleSmall,
                    color = CinetraColors.CrimsonBright,
                )
                Slider(
                    value = settings.subtitleSizeSp,
                    onValueChange = { onUpdateSubtitleStyle(it, settings.subtitleColorArgb, settings.subtitleBottomFraction) },
                    valueRange = 12f..32f,
                    colors = SliderDefaults.colors(thumbColor = CinetraColors.CrimsonBright, activeTrackColor = CinetraColors.Crimson),
                )

                Text("Color", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerSettingsState.SUBTITLE_COLORS.forEach { (name, argb) ->
                        val selected = settings.subtitleColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(argb.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) CinetraColors.CrimsonBright else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onUpdateSubtitleStyle(settings.subtitleSizeSp, argb, settings.subtitleBottomFraction)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = name, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Bottom Offset • ${(settings.subtitleBottomFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = CinetraColors.CrimsonBright,
                )
                Slider(
                    value = settings.subtitleBottomFraction,
                    onValueChange = { onUpdateSubtitleStyle(settings.subtitleSizeSp, settings.subtitleColorArgb, it) },
                    valueRange = 0.02f..0.28f,
                    colors = SliderDefaults.colors(thumbColor = CinetraColors.CrimsonBright, activeTrackColor = CinetraColors.Crimson),
                )
            }

            SheetGlassSection {
                Text("Subtitle Sync Delay", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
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
                        color = CinetraColors.Ash,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = onSwitchToLibVlc, shape = RoundedCornerShape(10.dp)) {
                        Text("Switch to LibVLC at Current Timestamp", color = CinetraColors.CrimsonBright)
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101014),
        contentColor = CinetraColors.Chalk,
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
                Text("Audio Track Selection", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.height(6.dp))
                if (uiState.audioTracks.isEmpty()) {
                    Text("Default audio track", style = MaterialTheme.typography.bodySmall, color = CinetraColors.Ash)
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
                    color = CinetraColors.CrimsonBright,
                )
                Text(
                    text = "Hardware-safe gain cap (+8 dB / 150%) prevents clipping.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CinetraColors.Ash,
                )
                Slider(
                    value = uiState.audioBoostPercent.toFloat(),
                    onValueChange = { onSetSafeBoostPercent(it.toInt()) },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(thumbColor = CinetraColors.CrimsonBright, activeTrackColor = CinetraColors.Crimson),
                )
            }

            SheetGlassSection {
                Text("Audio Lip-Sync Delay", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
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
                        color = CinetraColors.Ash,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(onClick = onSwitchToLibVlc, shape = RoundedCornerShape(10.dp)) {
                        Text("Switch to LibVLC at Current Timestamp", color = CinetraColors.CrimsonBright)
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DelayStepControl(
    delayMs: Long,
    onAdjust: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Current offset: ${if (delayMs >= 0) "+" else ""}$delayMs ms",
            color = CinetraColors.Chalk,
            fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onAdjust(delayMs - 250L) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                Text("-250ms", color = CinetraColors.Chalk)
            }
            OutlinedButton(onClick = { onAdjust(0L) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                Text("Reset", color = CinetraColors.CrimsonBright)
            }
            OutlinedButton(onClick = { onAdjust(delayMs + 250L) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                Text("+250ms", color = CinetraColors.Chalk)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101014),
        contentColor = CinetraColors.Chalk,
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
                        .background(CinetraColors.GlassSurface)
                        .border(1.dp, CinetraColors.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Detected Media Stream", style = MaterialTheme.typography.labelLarge, color = CinetraColors.Chalk)
                        Text(
                            text = insp.capabilitySummary.ifBlank { insp.containerLabel },
                            style = MaterialTheme.typography.bodySmall,
                            color = CinetraColors.Ash,
                        )
                        Text(
                            text = "Active: ${uiState.activeEngine.displayName} • ${uiState.decoderModeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CinetraColors.Emerald,
                        )
                    }
                }
            }

            // Engine & Decoder Section
            SheetGlassSection {
                Text("Playback Engine", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackEngineType.entries.forEach { engine ->
                        val selected = uiState.activeEngine == engine
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectEngine(engine) },
                            label = { Text(engine.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Decoder Mode", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecoderPreference.entries.forEach { dec ->
                        FilterChip(
                            selected = uiState.decoderModeLabel.contains(dec.label.substringBefore(" "), ignoreCase = true),
                            onClick = { onSelectDecoder(dec) },
                            label = { Text(dec.label.removeSuffix(" decoding")) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            // Speed & Long Press Speed Section
            SheetGlassSection {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(18.dp))
                    Text("Playback Speed (${uiState.normalSpeed}x)", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerSettingsState.ALLOWED_SPEEDS.forEach { speed ->
                        FilterChip(
                            selected = uiState.normalSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                            label = { Text("${speed}x") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Long-Press Hold Speed (${settings.longPressSpeed}x)", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { lpSpeed ->
                        FilterChip(
                            selected = settings.longPressSpeed == lpSpeed,
                            onClick = { onSelectLongPressSpeed(lpSpeed) },
                            label = { Text("${lpSpeed}x") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            // Aspect Ratio & Screen Orientation + Quick Links
            if (onSelectScaleMode != null || onToggleOrientation != null || onOpenSubtitles != null || onOpenAudio != null) {
                SheetGlassSection {
                    if (onSelectScaleMode != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AspectRatio, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(18.dp))
                            Text("Aspect Ratio (${uiState.scaleMode.label})", style = MaterialTheme.typography.titleSmall, color = CinetraColors.CrimsonBright)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoScaleMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = uiState.scaleMode == mode,
                                    onClick = { onSelectScaleMode(mode) },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CinetraColors.Crimson,
                                        selectedLabelColor = Color.White,
                                    ),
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
                                Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(18.dp))
                                Text("Screen Orientation", color = CinetraColors.Chalk)
                            }
                            TextButton(onClick = onToggleOrientation) {
                                Text(if (isLandscape) "Landscape" else "Portrait / Auto", color = CinetraColors.CrimsonBright)
                            }
                        }
                    }

                    if (onOpenSubtitles != null && onOpenAudio != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenSubtitles, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                Text("Subtitle Options", color = CinetraColors.Chalk)
                            }
                            OutlinedButton(onClick = onOpenAudio, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                Text("Audio Options", color = CinetraColors.Chalk)
                            }
                        }
                    }
                }
            }

            // Sleep Timer
            SheetGlassSection {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (sleepRemainingMinutes != null) "Sleep Timer (${sleepRemainingMinutes}m left)" else "Sleep Timer",
                        style = MaterialTheme.typography.titleSmall,
                        color = CinetraColors.CrimsonBright,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf<Int?>(null, 15, 30, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = sleepRemainingMinutes == mins,
                            onClick = { onSelectSleepMinutes(mins) },
                            label = { Text(mins?.let { "${it}m" } ?: "Off") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.Crimson,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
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
                    .background(CinetraColors.Crimson.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = CinetraColors.CrimsonBright, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
        }
        StatusPill(label = badge, color = CinetraColors.CrimsonBright)
    }
}

@Composable
private fun SheetGlassSection(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CinetraColors.GlassSurface)
            .border(1.dp, CinetraColors.GlassBorder, RoundedCornerShape(16.dp))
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
                selectedColor = CinetraColors.CrimsonBright,
                unselectedColor = CinetraColors.Ash,
            ),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Column {
            Text(title, color = CinetraColors.Chalk, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = CinetraColors.Ash, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
