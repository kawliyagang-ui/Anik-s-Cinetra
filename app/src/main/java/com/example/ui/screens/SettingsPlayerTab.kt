package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.example.player.DecoderPreference
import com.example.player.DefaultQualityOption
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.player.SubtitleFontFamily
import com.example.player.SubtitleStyleSettings
import com.example.player.SubtitleVerticalPlacement
import com.example.player.VideoScaleMode
import com.example.ui.player.SubtitleLivePreviewBox
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPlayerTabContent(
    settings: PlayerSettingsState,
    onOpenLocalPlayer: () -> Unit,
    onUpdateAutoplayNext: (Boolean) -> Unit,
    onUpdateAutoplayOnOpen: (Boolean) -> Unit,
    onUpdatePipEnabled: (Boolean) -> Unit,
    onUpdateBackgroundPlay: (Boolean) -> Unit,
    onUpdateMiniPlayer: (Boolean) -> Unit,
    onUpdateDataSaver: (Boolean) -> Unit,
    onUpdateShowTimeLeft: (Boolean) -> Unit,
    onUpdateRotationLock: (Boolean) -> Unit,
    onUpdateResumePlayback: (Boolean) -> Unit,
    onUpdateAutoFullscreen: (Boolean) -> Unit,
    onUpdateAutoDetectSubtitles: (Boolean) -> Unit,
    onUpdateSubtitlesDefaultOn: (Boolean) -> Unit,
    onUpdateDefaultQuality: (DefaultQualityOption) -> Unit,
    onUpdateDefaultScaleMode: (VideoScaleMode) -> Unit,
    onUpdateOrientation: (ScreenOrientationPref) -> Unit,
    onUpdateDefaultSpeed: (Float) -> Unit,
    onUpdateLongPressSpeed: (Float) -> Unit,
    onUpdateSkipStepSeconds: (Int) -> Unit,
    onUpdatePreferredAudio: (String) -> Unit,
    onUpdateSafeAudioBoost: (Int) -> Unit,
    onUpdateDefaultAudioSyncMs: (Long) -> Unit,
    onUpdateDecoder: (DecoderPreference) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleSettings) -> Unit,
    onResetSubtitleStyle: () -> Unit,
    onUpdateGestureBrightness: (Boolean) -> Unit,
    onUpdateGestureVolume: (Boolean) -> Unit,
    onUpdateGestureSwipeSeek: (Boolean) -> Unit,
    onUpdateGestureDoubleTapSkip: (Boolean) -> Unit,
    onUpdateGestureHoldSpeed: (Boolean) -> Unit,
    onUpdateGesturePinchZoom: (Boolean) -> Unit,
    onResetAllPlayerSettings: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val subStyle = settings.subtitleStyle
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("settings_player_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Local Video Player Shortcut
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Local Video Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Text("Open MKV, MP4, AVI & local videos with Cinetra Player", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                OutlinedButton(
                    onClick = onOpenLocalPlayer,
                    modifier = Modifier.height(48.dp).testTag("player_tab_local_player_button"),
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open", color = palette.textPrimary)
                }
            }
        }

        // Playback & Behavior Toggles
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Playback & Behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            PlayerSwitchRow("Autoplay next episode", "Automatically start the next episode in playlists", settings.autoplayNext, onUpdateAutoplayNext, "switch_autoplay_next")
            PlayerSwitchRow("Autoplay on open", "Begin playback immediately when opening a video", settings.autoplayOnOpen, onUpdateAutoplayOnOpen, "switch_autoplay_open")
            PlayerSwitchRow("Picture-in-Picture", "Allow floating PiP window when leaving player", settings.pipEnabled, onUpdatePipEnabled, "switch_pip")
            PlayerSwitchRow("Background play", "Continue audio playback when screen is locked or minimized", settings.backgroundPlayEnabled, onUpdateBackgroundPlay, "switch_bg_play")
            PlayerSwitchRow("Mini player", "Show a compact mini bar when returning from player while playing", settings.miniPlayerEnabled, onUpdateMiniPlayer, "switch_mini_player")
            PlayerSwitchRow("Data saver on mobile data", "Cap streaming quality to 720p on metered mobile connections", settings.dataSaverEnabled, onUpdateDataSaver, "switch_data_saver")
            PlayerSwitchRow("Show time left", "Display remaining time (-mm:ss) on player HUD", settings.showTimeLeft, onUpdateShowTimeLeft, "switch_time_left")
            PlayerSwitchRow("Rotation lock", "Lock player orientation to chosen mode instead of auto-sensor", settings.rotationLockEnabled, onUpdateRotationLock, "switch_rotation_lock")
            PlayerSwitchRow("Resume playback", "Continue from saved position automatically", settings.resumePlayback, onUpdateResumePlayback, "switch_resume")
            PlayerSwitchRow("Auto fullscreen", "Hide system bars automatically during playback", settings.autoFullscreen, onUpdateAutoFullscreen, "switch_auto_fullscreen")
        }

        // Quality, Screen Fit, Decoder, Speed & Skip Step
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.HighQuality, contentDescription = null, tint = palette.accentBright)
                Text("Quality, Fit & Decoder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Default Quality", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DefaultQualityOption.entries.forEach { q ->
                    GlassChip(selected = settings.defaultQuality == q, onClick = { onUpdateDefaultQuality(q) }, label = q.label)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Screen Fit", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoScaleMode.entries.forEach { mode ->
                    GlassChip(selected = settings.defaultScaleMode == mode, onClick = { onUpdateDefaultScaleMode(mode) }, label = mode.label)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Screen Orientation", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenOrientationPref.entries.forEach { orient ->
                    GlassChip(selected = settings.orientationPreference == orient, onClick = { onUpdateOrientation(orient) }, label = orient.label)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Decoder", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecoderPreference.entries.forEach { dec ->
                    GlassChip(selected = settings.decoderPreference == dec, onClick = { onUpdateDecoder(dec) }, label = dec.label)
                }
            }
        }

        // Speed & Skip Step
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright)
                Text("Speed & Skip Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Default Speed (${settings.defaultPlaybackSpeed}x)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PlayerSettingsState.ALLOWED_SPEEDS.forEach { sp ->
                    GlassChip(selected = settings.defaultPlaybackSpeed == sp, onClick = { onUpdateDefaultSpeed(sp) }, label = "${sp}x")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Long-Press Speed (${settings.longPressSpeed}x)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { sp ->
                    GlassChip(selected = settings.longPressSpeed == sp, onClick = { onUpdateLongPressSpeed(sp) }, label = "${sp}x")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Skip Step (${settings.skipStepSeconds}s)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSettingsState.ALLOWED_SKIP_STEPS.forEach { sec ->
                    GlassChip(selected = settings.skipStepSeconds == sec, onClick = { onUpdateSkipStepSeconds(sec) }, label = "${sec}s")
                }
            }
        }

        // Audio Preferences
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = palette.accentBright)
                Text("Audio & Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Preferred Audio Language", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("eng" to "English", "ben" to "Bengali", "hin" to "Hindi", "jpn" to "Japanese", "spa" to "Spanish", "" to "Default").forEach { (code, name) ->
                    GlassChip(selected = settings.preferredAudioLanguage == code, onClick = { onUpdatePreferredAudio(code) }, label = name)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Safe Audio Boost (+${settings.safeAudioBoostPercent}%)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Slider(
                value = settings.safeAudioBoostPercent.toFloat(),
                onValueChange = { onUpdateSafeAudioBoost(it.toInt()) },
                valueRange = 0f..50f,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accentBright,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.trackBackground,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("Default Audio Sync (${settings.defaultAudioSyncMs} ms)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-500L, -250L, -100L, 0L, 100L, 250L, 500L).forEach { ms ->
                    val label = if (ms > 0L) "+${ms}ms" else "${ms}ms"
                    GlassChip(selected = settings.defaultAudioSyncMs == ms, onClick = { onUpdateDefaultAudioSyncMs(ms) }, label = label)
                }
            }
        }

        // Gestures Section
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Gesture, contentDescription = null, tint = palette.accentBright)
                Text("Player Gestures", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            PlayerSwitchRow("Brightness", "Vertical swipe on left half of screen", settings.gestureBrightnessEnabled, onUpdateGestureBrightness, "gesture_brightness")
            PlayerSwitchRow("Volume", "Vertical swipe on right half of screen", settings.gestureVolumeEnabled, onUpdateGestureVolume, "gesture_volume")
            PlayerSwitchRow("Swipe to seek", "Horizontal swipe anywhere to scrub", settings.gestureSwipeSeekEnabled, onUpdateGestureSwipeSeek, "gesture_swipe_seek")
            PlayerSwitchRow("Double-tap skip", "Double-tap left/right to jump by skip step", settings.gestureDoubleTapSkipEnabled, onUpdateGestureDoubleTapSkip, "gesture_double_tap")
            PlayerSwitchRow("Hold for speed", "Long-press video to boost playback speed", settings.gestureHoldSpeedEnabled, onUpdateGestureHoldSpeed, "gesture_hold_speed")
            PlayerSwitchRow("Pinch to zoom", "2-finger pinch switches Fit Screen / Fill Zoom", settings.gesturePinchZoomEnabled, onUpdateGesturePinchZoom, "gesture_pinch_zoom")
        }

        // Subtitles Customization Section (OFF by default)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = palette.accentBright)
                    Text("Subtitles & Styling", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                }
                TextButton(
                    onClick = onResetSubtitleStyle,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Style", color = palette.accentBright)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SubtitleLivePreviewBox(style = subStyle)
            Spacer(modifier = Modifier.height(10.dp))
            PlayerSwitchRow(
                "Subtitles on by default",
                "Off by default — turn on to auto-enable available subtitles on start",
                settings.subtitlesDefaultEnabled,
                onUpdateSubtitlesDefaultOn,
                "switch_subtitles_default_on",
            )
            PlayerSwitchRow(
                "Auto-detect matching subtitles",
                "Load matching .SRT / .ASS / .VTT files for local videos",
                settings.autoDetectSubtitles,
                onUpdateAutoDetectSubtitles,
                "switch_auto_detect_subs",
            )
            PlayerSwitchRow(
                "ASS/SSA original style",
                "Preserve embedded ASS/SSA typesetting",
                subStyle.assRespectOriginalStyle,
                { onUpdateSubtitleStyle(subStyle.copy(assRespectOriginalStyle = it)) },
                "switch_ass_original",
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("Font Size: ${subStyle.fontSizeSp.roundToInt()}sp", color = palette.textSecondary)
            Slider(
                value = subStyle.fontSizeSp,
                onValueChange = { onUpdateSubtitleStyle(subStyle.copy(fontSizeSp = it)) },
                valueRange = SubtitleStyleSettings.MIN_FONT_SIZE_SP..SubtitleStyleSettings.MAX_FONT_SIZE_SP,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accentBright,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.trackBackground,
                ),
            )
            PlayerSwitchRow(
                "Bold subtitles",
                "Use heavier font weight for clarity",
                subStyle.bold,
                { onUpdateSubtitleStyle(subStyle.copy(bold = it)) },
                "switch_sub_bold",
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text("Font Family (Bengali included)", color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleFontFamily.entries.forEach { family ->
                    GlassChip(
                        selected = subStyle.fontFamily == family,
                        onClick = { onUpdateSubtitleStyle(subStyle.copy(fontFamily = family)) },
                        label = family.label,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Text Color", color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SubtitleStyleSettings.TEXT_COLOR_PRESETS.forEach { (label, argb) ->
                    val selected = subStyle.textColorArgb == argb
                    val swatch = Color(argb.toInt())
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton, onClickLabel = "Subtitle color $label") {
                                onUpdateSubtitleStyle(subStyle.copy(textColorArgb = argb))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBright else Color.Gray,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            PlayerSwitchRow(
                "Subtitle background box",
                "Show translucent backdrop behind subtitles",
                subStyle.backgroundEnabled,
                { onUpdateSubtitleStyle(subStyle.copy(backgroundEnabled = it)) },
                "switch_sub_bg",
            )
            Text("Vertical Placement", color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleVerticalPlacement.entries.forEach { pos ->
                    GlassChip(
                        selected = subStyle.verticalPlacement == pos,
                        onClick = { onUpdateSubtitleStyle(subStyle.copy(verticalPlacement = pos)) },
                        label = pos.label,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Edge Outline (${String.format("%.1f", subStyle.outlineThickness)})", color = palette.textSecondary)
            Slider(
                value = subStyle.outlineThickness,
                onValueChange = { onUpdateSubtitleStyle(subStyle.copy(outlineThickness = it)) },
                valueRange = 0f..5f,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accentBright,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.trackBackground,
                ),
            )
        }

        // Reset Player Settings
        OutlinedButton(
            onClick = { showResetConfirm = true },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reset_player_settings_button"),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.roseError),
        ) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.roseError)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset Player Settings", fontWeight = FontWeight.Bold, color = palette.roseError)
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Reset Player Settings?", color = palette.textPrimary) },
            text = {
                Text(
                    "All playback, gesture, quality, audio sync, and subtitle style preferences will return to their defaults (Subtitles off by default).",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetAllPlayerSettings()
                    },
                    modifier = Modifier.testTag("confirm_reset_player_settings"),
                ) {
                    Text("Reset", color = palette.roseError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = palette.textSecondary) }
            },
        )
    }
}

@Composable
private fun PlayerSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
            ),
        )
    }
}
