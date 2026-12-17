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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.cinetra.shared.ui.StatusPill
import com.example.BuildConfig
import com.example.player.DecoderPreference
import com.example.player.PlayerSettingsState
import com.example.player.ScreenOrientationPref
import com.example.player.SubtitleFontFamily
import com.example.player.SubtitleStyleSettings
import com.example.player.VideoScaleMode
import com.example.viewmodel.MainViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val palette = CinetraTheme.palette
    val settings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val subStyle = settings.subtitleStyle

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
                        Text("Cinetra Player Settings", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                        Text("Single FFmpeg / libmpv playback core", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                StatusPill(label = "v${BuildConfig.VERSION_NAME}", color = palette.accent)
            }
        }

        // 1. Decoder Mode
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Text("Decoder Acceleration", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Auto uses MediaCodec hardware decoding and falls back seamlessly to software decoding inside Cinetra Player if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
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

        // 2. Speed & Long-Press 2x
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

        // 3. Screen & Resume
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
                SettingToggleRow("Autoplay Next Episode", "Automatically start the next episode in a playlist", settings.autoplayNext) {
                    viewModel.updateAutoplayNext(it)
                }
                SettingToggleRow(
                    "Data Saver (720p on Mobile)",
                    "Cap streaming quality to 720p and throttle HLS bitrate on metered networks",
                    settings.dataSaverEnabled,
                ) {
                    viewModel.updateDataSaverEnabled(it)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Default Video Scale", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VideoScaleMode.entries.forEach { mode ->
                        GlassChip(
                            selected = settings.defaultScaleMode == mode,
                            onClick = { viewModel.updateDefaultScaleMode(mode) },
                            label = mode.label,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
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

        // 4. Subtitle Defaults with Live Preview
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Subtitles, contentDescription = null, tint = palette.accentBright)
                        Text("Subtitle Appearance", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    }
                    TextButton(
                        onClick = { viewModel.resetSubtitleStyle() },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", color = palette.accentBright)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SubtitleLivePreviewBox(style = subStyle)
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    "Auto-Detect Matching Subtitles",
                    "Load matching .SRT / .ASS / .VTT files from same folder",
                    settings.autoDetectSubtitles,
                ) {
                    viewModel.updateAutoDetectSubtitles(it)
                }
                SettingToggleRow(
                    "ASS/SSA: Respect Original Styling",
                    "Keep embedded typesetting when playing ASS/SSA tracks",
                    subStyle.assRespectOriginalStyle,
                ) {
                    viewModel.updateSubtitleStyle(subStyle.copy(assRespectOriginalStyle = it))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Font Size: ${subStyle.fontSizeSp.roundToInt()}sp", color = palette.textSecondary)
                Slider(
                    value = subStyle.fontSizeSp,
                    onValueChange = { viewModel.updateSubtitleStyle(subStyle.copy(fontSizeSp = it)) },
                    valueRange = SubtitleStyleSettings.MIN_FONT_SIZE_SP..SubtitleStyleSettings.MAX_FONT_SIZE_SP,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentBright,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.trackBackground,
                    ),
                )
                SettingToggleRow("Bold Subtitles", "Use heavier weight for readability", subStyle.bold) {
                    viewModel.updateSubtitleStyle(subStyle.copy(bold = it))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Font Family (Bengali fallback included)", color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SubtitleFontFamily.entries.forEach { family ->
                        GlassChip(
                            selected = subStyle.fontFamily == family,
                            onClick = { viewModel.updateSubtitleStyle(subStyle.copy(fontFamily = family)) },
                            label = family.label,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Text Color", color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleStyleSettings.TEXT_COLOR_PRESETS.forEach { (label, argb) ->
                        val selected = subStyle.textColorArgb == argb
                        val swatch = Color(argb.toInt())
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBright else Color.Gray,
                                    shape = CircleShape,
                                )
                                .clickable { viewModel.updateSubtitleStyle(subStyle.copy(textColorArgb = argb)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = label, tint = CinetraColorMath.contrastingForeground(swatch), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Full background, outline, shadow, placement, and per-file delay controls are also live inside the player.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }

        // 5. Audio Preferences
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
                    listOf("eng" to "English", "ben" to "Bengali", "hin" to "Hindi", "jpn" to "Japanese", "spa" to "Spanish", "" to "Default").forEach { (code, name) ->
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
                    "Live audio & subtitle sync delays are available directly in Cinetra Player.",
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
