package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraAccentPreset
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.theme.CinetraThemeDefaults
import com.cinetra.shared.theme.CinetraThemeMode
import com.cinetra.shared.theme.buildCinetraPalette
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceAndThemeScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val palette = CinetraTheme.palette
    val themeState by viewModel.themeState.collectAsStateWithLifecycle()

    val savedHsv = remember(themeState.accentColorArgb) {
        CinetraColorMath.colorToHsv(themeState.accentColor)
    }

    var draftHue by remember { mutableFloatStateOf(savedHsv[0]) }
    var draftSat by remember { mutableFloatStateOf(savedHsv[1]) }
    var draftVal by remember { mutableFloatStateOf(savedHsv[2]) }
    var hexInput by remember { mutableStateOf(themeState.accentHex) }
    var hexError by remember { mutableStateOf<String?>(null) }
    var hasUnappliedCustomDraft by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(themeState.accentColorArgb) {
        val hsv = CinetraColorMath.colorToHsv(themeState.accentColor)
        draftHue = hsv[0]
        draftSat = hsv[1]
        draftVal = hsv[2]
        hexInput = themeState.accentHex
        hexError = null
        hasUnappliedCustomDraft = false
    }

    val draftColor = remember(draftHue, draftSat, draftVal) {
        CinetraColorMath.hsvToColor(draftHue, draftSat, draftVal)
    }
    val previewAccent = if (hasUnappliedCustomDraft) draftColor else themeState.accentColor

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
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
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .testTag("appearance_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Appearance & Theme",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${themeState.themeMode.label} • ${themeState.activePresetName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .border(2.dp, palette.textPrimary.copy(alpha = 0.25f), CircleShape),
                )
            }
        }

        // 1. Live Theme Preview Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = true,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = palette.accentBright,
                        )
                        Text(
                            text = "Theme Preview",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                    }
                    StatusPill(
                        label = if (hasUnappliedCustomDraft) "DRAFT PREVIEW" else "LIVE",
                        color = previewAccent,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                ThemeLivePreviewBox(
                    themeMode = themeState.themeMode,
                    accentColor = previewAccent,
                )
                if (hasUnappliedCustomDraft) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Previewing ${CinetraColorMath.formatColorHex(previewAccent)}. Tap Apply Color below to update the entire app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        // 2. Theme Mode Selection
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DarkMode,
                        contentDescription = null,
                        tint = palette.accentBright,
                    )
                    Text(
                        text = "Theme Mode",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Applies immediately across all screens and dialogs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CinetraThemeMode.entries.forEach { mode ->
                        val selected = themeState.themeMode == mode
                        ThemeModeOptionCard(
                            mode = mode,
                            selected = selected,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                    }
                }
            }
        }

        // 3. Accent Color Presets
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.ColorLens,
                        contentDescription = null,
                        tint = palette.accentBright,
                    )
                    Text(
                        text = "Accent Color",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose a signature Cinetra highlight color.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = 4,
                ) {
                    CinetraThemeDefaults.Presets.forEach { preset ->
                        val isSelected = !hasUnappliedCustomDraft &&
                            CinetraColorMath.argbLongFromColor(preset.color) == (themeState.accentColorArgb or 0xFF000000L)
                        AccentPresetSwatch(
                            preset = preset,
                            selected = isSelected,
                            onClick = {
                                hasUnappliedCustomDraft = false
                                viewModel.selectAccentPreset(preset.color)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 4. Custom Color Picker & HEX Input
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = palette.accentBright,
                        )
                        Text(
                            text = "Custom Color",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(draftColor)
                                .border(1.5.dp, palette.textPrimary.copy(alpha = 0.35f), CircleShape),
                        )
                        Text(
                            text = CinetraColorMath.formatColorHex(draftColor),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Saturation/Brightness Picker Box
                SaturationValueBox(
                    hue = draftHue,
                    saturation = draftSat,
                    value = draftVal,
                    onChange = { s, v ->
                        draftSat = s
                        draftVal = v
                        val c = CinetraColorMath.hsvToColor(draftHue, s, v)
                        hexInput = CinetraColorMath.formatColorHex(c)
                        hexError = null
                        hasUnappliedCustomDraft = true
                    },
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Hue Spectrum Bar
                HueSpectrumSlider(
                    hue = draftHue,
                    onHueChange = { newHue ->
                        draftHue = newHue
                        val c = CinetraColorMath.hsvToColor(newHue, draftSat, draftVal)
                        hexInput = CinetraColorMath.formatColorHex(c)
                        hexError = null
                        hasUnappliedCustomDraft = true
                    },
                )
                Spacer(modifier = Modifier.height(14.dp))

                // HEX Color Code Input
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { next ->
                        val sanitized = next.uppercase().take(9)
                        hexInput = sanitized
                        val parsed = CinetraColorMath.parseHexColorOrNull(sanitized)
                        if (parsed != null) {
                            val hsv = CinetraColorMath.colorToHsv(parsed)
                            draftHue = hsv[0]
                            draftSat = hsv[1]
                            draftVal = hsv[2]
                            hexError = null
                            hasUnappliedCustomDraft = true
                        } else if (sanitized.isNotBlank()) {
                            hexError = "Enter a valid 6-digit hex code (e.g. #FFFFFF)"
                        } else {
                            hexError = "Hex color cannot be empty"
                        }
                    },
                    label = { Text("HEX Color Code") },
                    placeholder = { Text("#FFFFFF") },
                    isError = hexError != null,
                    supportingText = hexError?.let { msg -> { Text(msg, color = palette.roseError) } },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(draftColor)
                                .border(1.dp, palette.glassBorder, CircleShape),
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.glassBorder,
                        focusedLabelColor = palette.accentBright,
                        unfocusedLabelColor = palette.textSecondary,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_hex_input"),
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasUnappliedCustomDraft) {
                        GlassButton(
                            onClick = {
                                val hsv = CinetraColorMath.colorToHsv(themeState.accentColor)
                                draftHue = hsv[0]
                                draftSat = hsv[1]
                                draftVal = hsv[2]
                                hexInput = themeState.accentHex
                                hexError = null
                                hasUnappliedCustomDraft = false
                            },
                            accentGlow = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                                .testTag("revert_custom_color_button"),
                        ) {
                            Text("Cancel", color = palette.textPrimary)
                        }
                    }
                    val draftOnAccent = remember(draftColor) {
                        CinetraColorMath.contrastingForeground(draftColor)
                    }
                    Button(
                        onClick = {
                            if (hexError == null) {
                                viewModel.applyCustomAccentColor(draftColor)
                                hasUnappliedCustomDraft = false
                            }
                        },
                        enabled = hexError == null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = draftColor,
                            contentColor = draftOnAccent,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("apply_custom_color_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Color", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. Reset to Default
        item {
            OutlinedButton(
                onClick = { showResetDialog = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.roseError.copy(alpha = if (palette.isDark) 0.12f else 0.08f),
                ),
                border = BorderStroke(1.dp, palette.roseError.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reset_theme_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = palette.roseError,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reset to Default Theme",
                    color = palette.roseError,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = if (palette.isDark) Color(0xF2121216) else palette.surface,
            title = {
                Text(
                    text = "Reset Theme to Default?",
                    color = palette.textPrimary,
                )
            },
            text = {
                Text(
                    text = "This restores Dark Mode and Monochrome (#FFFFFF) across the app.",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        hasUnappliedCustomDraft = false
                        viewModel.resetThemeToDefault()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    modifier = Modifier.testTag("confirm_reset_theme_button"),
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun ThemeModeOptionCard(
    mode: CinetraThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val icon: ImageVector = when (mode) {
        CinetraThemeMode.DARK -> Icons.Default.DarkMode
        CinetraThemeMode.LIGHT -> Icons.Default.LightMode
        CinetraThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.glassBorder,
        label = "mode_border",
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.09f) else palette.surfaceVariant.copy(alpha = 0.55f),
        label = "mode_bg",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("theme_mode_${mode.storageKey}"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val iconBg = if (selected) com.cinetra.shared.theme.CinetraColorMath.solidAccentContainer(palette) else palette.surface
            val iconFg = if (selected) com.cinetra.shared.theme.CinetraColorMath.solidAccentContent(palette) else palette.textPrimary
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBg)
                    .border(1.dp, palette.glassBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.label,
                    tint = iconFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = mode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = palette.accentBright,
                )
            }
        }
    }
}

@Composable
private fun AccentPresetSwatch(
    preset: CinetraAccentPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val checkTint = remember(preset.color) { CinetraColorMath.contrastingForeground(preset.color) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag("accent_preset_${preset.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(preset.color)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) palette.textPrimary else palette.glassBorder,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "${preset.name} selected",
                    tint = checkTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accentBright else palette.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SaturationValueBox(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (Float, Float) -> Unit,
) {
    val palette = CinetraTheme.palette
    val pureHueColor = remember(hue) { CinetraColorMath.hsvToColor(hue, 1f, 1f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, palette.glassBorder, RoundedCornerShape(16.dp))
            .pointerInput(hue) {
                detectTapGestures { offset ->
                    val s = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val v = (1f - (offset.y / size.height.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                    onChange(s, v)
                }
            }
            .pointerInput(hue) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val s = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val v = (1f - (change.position.y / size.height.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                    onChange(s, v)
                }
            }
            .testTag("custom_color_sv_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
            )
            val cx = (saturation.coerceIn(0f, 1f)) * size.width
            val cy = (1f - value.coerceIn(0f, 1f)) * size.height
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = 12.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 4.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = 10.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
    }
}

@Composable
private fun HueSpectrumSlider(
    hue: Float,
    onHueChange: (Float) -> Unit,
) {
    val palette = CinetraTheme.palette
    val spectrum = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, palette.glassBorder, RoundedCornerShape(999.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = ((offset.x / size.width.toFloat().coerceAtLeast(1f)) * 360f).coerceIn(0f, 360f)
                    onHueChange(h)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val h = ((change.position.x / size.width.toFloat().coerceAtLeast(1f)) * 360f).coerceIn(0f, 360f)
                    onHueChange(h)
                }
            }
            .testTag("custom_color_hue_slider"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                brush = Brush.horizontalGradient(spectrum),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
            val fraction = (hue / 360f).coerceIn(0f, 1f)
            val cx = fraction * size.width
            val cy = size.height / 2f
            drawCircle(
                color = Color.Black.copy(alpha = 0.4f),
                radius = 13.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 3.5.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = 11.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
    }
}

@Composable
private fun ThemeLivePreviewBox(
    themeMode: CinetraThemeMode,
    accentColor: Color,
) {
    val systemDark = isSystemInDarkTheme()
    val previewIsDark = when (themeMode) {
        CinetraThemeMode.DARK -> true
        CinetraThemeMode.LIGHT -> false
        CinetraThemeMode.SYSTEM -> systemDark
    }
    val p = remember(previewIsDark, accentColor) {
        buildCinetraPalette(isDark = previewIsDark, accent = accentColor)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(p.background)
            .border(1.dp, p.glassBorder, RoundedCornerShape(18.dp)),
    ) {
        // Mini Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "CINETRA",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.accent.copy(alpha = 0.16f))
                    .border(1.dp, p.accent.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (previewIsDark) "DARK" else "LIGHT",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.accentBright,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Mini Content Card + Sample Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.glassBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Interstellar Horizon",
                        style = MaterialTheme.typography.titleMedium,
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Sci-Fi • 2h 28m • 4K HDR",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textSecondary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = p.goldStar,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "8.9",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textPrimary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val previewCtaBg = com.cinetra.shared.theme.CinetraColorMath.solidAccentContainer(p)
                val previewCtaFg = com.cinetra.shared.theme.CinetraColorMath.solidAccentContent(p)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(previewCtaBg)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = previewCtaFg,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Watch Now",
                            style = MaterialTheme.typography.labelLarge,
                            color = previewCtaFg,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(0.8f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.surfaceVariant)
                        .border(1.dp, p.glassBorder, RoundedCornerShape(10.dp))
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mini Bottom Navigation Bar Preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.navBarContainer)
                .border(0.5.dp, p.glassBorder)
                .padding(vertical = 8.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                Triple(Icons.Default.Home, "Home", true),
                Triple(Icons.Default.Movie, "Movies", false),
                Triple(Icons.Default.LiveTv, "TV", false),
                Triple(Icons.Default.Settings, "Settings", false),
            ).forEach { (icon, label, active) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) p.navIndicator else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (active) p.accentBright else p.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) p.textPrimary else p.textSecondary,
                    )
                }
            }
        }
    }
}
