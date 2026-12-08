package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill
import com.example.player.DecoderPreference
import com.example.player.PlaybackEnginePreference
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val palette = CinetraTheme.palette
    val settings by viewModel.playerSettings.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .testTag("player_settings_back"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Universal Player Settings", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                        Text("Media3 ExoPlayer & LibVLC preferences", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                StatusPill(label = "ENGINE", color = palette.accent)
            }
        }

        // 1. Playback Engine
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = palette.accentBright)
                    Text("Playback Engine", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                PlaybackEnginePreference.entries.forEach { pref ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updatePlayerEngine(pref) }
                            .padding(vertical = 6.dp),
                    ) {
                        RadioButton(
                            selected = settings.enginePreference == pref,
                            onClick = { viewModel.updatePlayerEngine(pref) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = palette.accent,
                                unselectedColor = palette.textSecondary,
                            ),
                        )
                        Column {
                            Text(pref.label, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(pref.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                }
            }
        }

        // 2. Decoder
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Decoder Acceleration", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DecoderPreference.entries.forEach { dec ->
                        GlassChip(
                            selected = settings.decoderPreference == dec,
                            onClick = { viewModel.updatePlayerDecoder(dec) },
                            label = dec.label,
                        )
                    }
                }
            }
        }

        // 3. Speed & Long-Press 2x
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright)
                    Text("Playback & Long-Press Speed", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Default Speed: ${settings.defaultPlaybackSpeed}x", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerSettingsState.ALLOWED_SPEEDS.forEach { sp ->
                        GlassChip(
                            selected = settings.defaultPlaybackSpeed == sp,
                            onClick = { viewModel.updateDefaultPlaybackSpeed(sp) },
                            label = "${sp}x",
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Long-Press Hold Speed: ${settings.longPressSpeed}x", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlayerSettingsState.ALLOWED_LONG_PRESS_SPEEDS.forEach { sp ->
                        GlassChip(
                            selected = settings.longPressSpeed == sp,
                            onClick = { viewModel.updateLongPressSpeed(sp) },
                            label = "${sp}x",
                        )
                    }
                }
            }
        }

        // 4. Screen & Resume
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Screen & Behavior", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                SettingToggleRow("Resume Playback", "Continue from saved timestamp automatically", settings.resumePlayback) {
                    viewModel.updateResumePlayback(it)
                }
                SettingToggleRow("Auto Fullscreen", "Enter immersive edge-to-edge playback automatically", settings.autoFullscreen) {
                    viewModel.updateAutoFullscreen(it)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Screen Orientation", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScreenOrientationPref.entries.forEach { orient ->
                        GlassChip(
                            selected = settings.orientationPreference == orient,
                            onClick = { viewModel.updatePlayerOrientation(orient) },
                            label = orient.label,
                        )
                    }
                }
            }
        }

        // 5. Subtitle Preferences
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, tint = palette.accentBright)
                    Text("Subtitle Preferences", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                SettingToggleRow(
                    "Auto-Detect Matching Subtitles",
                    "Load matching .SRT / .ASS / .VTT files from same folder",
                    settings.autoDetectSubtitles,
                ) {
                    viewModel.updateAutoDetectSubtitles(it)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Font Size: ${settings.subtitleSizeSp.toInt()}sp", color = palette.textSecondary)
                Slider(
                    value = settings.subtitleSizeSp,
                    onValueChange = { viewModel.updateSubtitleStyle(it, settings.subtitleColorArgb, settings.subtitleBottomFraction) },
                    valueRange = 12f..32f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
                Text("Color", color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayerSettingsState.SUBTITLE_COLORS.forEach { (label, argb) ->
                        val selected = settings.subtitleColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(argb.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBright else Color.Gray,
                                    shape = CircleShape,
                                )
                                .clickable { viewModel.updateSubtitleStyle(settings.subtitleSizeSp, argb, settings.subtitleBottomFraction) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = label, tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // 6. Audio Preferences
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = palette.accentBright)
                    Text("Audio Preferences", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Preferred Language", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("eng" to "English", "hin" to "Hindi", "jpn" to "Japanese", "spa" to "Spanish", "" to "Default").forEach { (code, name) ->
                        GlassChip(
                            selected = settings.preferredAudioLanguage == code,
                            onClick = { viewModel.updatePreferredAudioLanguage(code) },
                            label = name,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Default Safe Audio Boost: +${settings.safeAudioBoostPercent}% (hardware-safe limit)",
                    color = palette.textSecondary,
                )
                Slider(
                    value = settings.safeAudioBoostPercent.toFloat(),
                    onValueChange = { viewModel.updateSafeAudioBoost(it.toInt()) },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
                Text(
                    "Note: Real-time Audio Delay & Subtitle Delay sliders are exposed when LibVLC is active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
            ),
        )
    }
}
