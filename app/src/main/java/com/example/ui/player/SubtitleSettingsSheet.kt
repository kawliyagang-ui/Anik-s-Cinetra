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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.StatusPill
import com.example.R
import com.example.player.CinetraPlayerUiState
import com.example.player.CinetraSubtitleMapper
import com.example.player.SubtitleFontFamily
import com.example.player.SubtitleHorizontalAlign
import com.example.player.SubtitleStyleSettings
import com.example.player.SubtitleVerticalPlacement
import com.example.player.UnifiedTrackInfo
import java.util.Locale
import kotlin.math.roundToInt

private val SubSheetContainer = Color(0xF50B0B10)
private val SubSheetBorder = Color(0x28FFFFFF)

/**
 * Compact dark-glass Subtitle Customisation Sheet with live preview strip (including Bengali
 * conjuncts), two-column landscape layout (~62% width), per-file delay sync, ASS/SSA override
 * toggle, honest PGS/VobSub bitmap notice, and instant reset. Theme accent colours unchanged.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleSettingsSheet(
    uiState: CinetraPlayerUiState,
    style: SubtitleStyleSettings,
    subtitleDelayMs: Long,
    onSelectSubtitle: (UnifiedTrackInfo?) -> Unit,
    onImportSubtitleClick: () -> Unit,
    onUpdateStyle: (SubtitleStyleSettings) -> Unit,
    onAdjustDelayMs: (Long) -> Unit,
    onResetDefaults: () -> Unit,
    availableWidthDp: Dp = 0.dp,
    availableHeightDp: Dp = 0.dp,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clean = style.sanitized()
    val spec = computeCompactSheetSpec(availableWidthDp, availableHeightDp, portraitMaxWidth = 580.dp)

    val leftColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing)) {
            // Track Select + Import
            SubGlassCard(padding = spec.cardPadding) {
                Text("Subtitle Track", style = MaterialTheme.typography.titleSmall, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                val anySelected = uiState.subtitleTracks.any { it.isSelected }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SubTrackRow(
                        title = "Off",
                        subtitle = "Hide captions",
                        selected = !anySelected,
                        compact = spec.isLandscape,
                        onClick = { onSelectSubtitle(null) },
                        modifier = Modifier.testTag("subtitle_track_off"),
                    )
                    if (uiState.subtitleTracks.isEmpty()) {
                        Text(
                            text = "No embedded subtitles found. Import .SRT, .ASS, .SSA, .VTT, .SUB, or .SUP below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    } else {
                        uiState.subtitleTracks.forEach { track ->
                            val meta = listOfNotNull(
                                if (track.isExternal) "External" else "Embedded",
                                track.language?.uppercase(),
                                track.codec?.uppercase()?.takeIf { it.isNotBlank() },
                                if (track.isImageSubtitle) "Image" else if (track.isAssSubtitle) "Styled ASS" else null,
                            ).joinToString(" • ")
                            SubTrackRow(
                                title = track.label,
                                subtitle = meta,
                                selected = track.isSelected,
                                compact = spec.isLandscape,
                                onClick = { onSelectSubtitle(track) },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                GlassButton(
                    onClick = onImportSubtitleClick,
                    accentGlow = false,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = if (spec.isLandscape) 42.dp else 46.dp)
                        .testTag("import_subtitle_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Subtitle File", color = palette.textPrimary, fontSize = 13.sp)
                }
            }

            // Subtitle Sync Delay (per-file persisted)
            SubGlassCard(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sync Delay", style = MaterialTheme.typography.titleSmall, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = CinetraSubtitleMapper.formatDelayDisplay(subtitleDelayMs),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (subtitleDelayMs == 0L) palette.textSecondary else palette.accentBright,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("subtitle_delay_value"),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    DelayChip(
                        label = "-0.5s",
                        compact = spec.isLandscape,
                        onClick = { onAdjustDelayMs(CinetraSubtitleMapper.adjustDelayMs(subtitleDelayMs, -SubtitleStyleSettings.DELAY_STEP_COARSE_MS)) },
                        modifier = Modifier.weight(1f).testTag("subtitle_delay_minus_500"),
                    )
                    DelayChip(
                        label = "-0.1s",
                        compact = spec.isLandscape,
                        onClick = { onAdjustDelayMs(CinetraSubtitleMapper.adjustDelayMs(subtitleDelayMs, -SubtitleStyleSettings.DELAY_STEP_FINE_MS)) },
                        modifier = Modifier.weight(1f).testTag("subtitle_delay_minus_100"),
                    )
                    DelayChip(
                        label = "0",
                        highlighted = subtitleDelayMs != 0L,
                        compact = spec.isLandscape,
                        onClick = { onAdjustDelayMs(0L) },
                        modifier = Modifier.weight(0.7f).testTag("subtitle_delay_reset"),
                    )
                    DelayChip(
                        label = "+0.1s",
                        compact = spec.isLandscape,
                        onClick = { onAdjustDelayMs(CinetraSubtitleMapper.adjustDelayMs(subtitleDelayMs, SubtitleStyleSettings.DELAY_STEP_FINE_MS)) },
                        modifier = Modifier.weight(1f).testTag("subtitle_delay_plus_100"),
                    )
                    DelayChip(
                        label = "+0.5s",
                        compact = spec.isLandscape,
                        onClick = { onAdjustDelayMs(CinetraSubtitleMapper.adjustDelayMs(subtitleDelayMs, SubtitleStyleSettings.DELAY_STEP_COARSE_MS)) },
                        modifier = Modifier.weight(1f).testTag("subtitle_delay_plus_500"),
                    )
                }
                Text(
                    text = "Range ±15.0s • Per-file saved.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // ASS/SSA Original Styling Toggle
            SubGlassCard(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("ASS/SSA Original Style", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (clean.assRespectOriginalStyle) {
                                "Keeps embedded fonts, colors & typesetting."
                            } else {
                                "Overrides ASS/SSA with your custom style."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                    Switch(
                        checked = clean.assRespectOriginalStyle,
                        onCheckedChange = { onUpdateStyle(clean.copy(assRespectOriginalStyle = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accent,
                        ),
                        modifier = Modifier.testTag("subtitle_ass_respect_toggle"),
                    )
                }
            }
        }
    }

    val rightColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(spec.sectionSpacing)) {
            // Typography (Size, Bold, Font Family)
            SubGlassCard(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Font Size",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${clean.fontSizeSp.roundToInt()}sp",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                    )
                }
                ThinAccentSlider(
                    value = clean.fontSizeSp,
                    onValueChange = { onUpdateStyle(clean.copy(fontSizeSp = it)) },
                    valueRange = SubtitleStyleSettings.MIN_FONT_SIZE_SP..SubtitleStyleSettings.MAX_FONT_SIZE_SP,
                    modifier = Modifier.testTag("subtitle_size_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Bold Text", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = clean.bold,
                        onCheckedChange = { onUpdateStyle(clean.copy(bold = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accent,
                        ),
                        modifier = Modifier.testTag("subtitle_bold_toggle"),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text("Font Family (Bengali fallback)", style = MaterialTheme.typography.labelLarge, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SubtitleFontFamily.entries.forEach { family ->
                        SubPill(
                            label = family.label,
                            selected = clean.fontFamily == family,
                            compact = spec.isLandscape,
                            onClick = { onUpdateStyle(clean.copy(fontFamily = family)) },
                        )
                    }
                }
            }

            // Text Color & Opacity
            SubGlassCard(padding = spec.cardPadding) {
                Text("Text Color", style = MaterialTheme.typography.titleSmall, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SubtitleStyleSettings.TEXT_COLOR_PRESETS.forEach { (name, argb) ->
                        ColorSwatchCircle(
                            color = Color(argb.toInt()),
                            label = name,
                            selected = clean.textColorArgb == argb,
                            compact = spec.isLandscape,
                            onClick = { onUpdateStyle(clean.copy(textColorArgb = argb)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Text Opacity", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text("${(clean.textOpacity * 100f).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.textPrimary)
                }
                ThinAccentSlider(
                    value = clean.textOpacity,
                    onValueChange = { onUpdateStyle(clean.copy(textOpacity = it)) },
                    valueRange = 0.25f..1.0f,
                )
            }

            // Background, Outline & Shadow
            SubGlassCard(padding = spec.cardPadding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Background Box", style = MaterialTheme.typography.titleSmall, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = clean.backgroundEnabled,
                        onCheckedChange = { onUpdateStyle(clean.copy(backgroundEnabled = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accent,
                        ),
                        modifier = Modifier.testTag("subtitle_bg_toggle"),
                    )
                }
                if (clean.backgroundEnabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SubtitleStyleSettings.BG_COLOR_PRESETS.forEach { (name, argb) ->
                            ColorSwatchCircle(
                                color = Color(argb.toInt()),
                                label = name,
                                selected = clean.backgroundColorArgb == argb,
                                compact = spec.isLandscape,
                                onClick = { onUpdateStyle(clean.copy(backgroundColorArgb = argb)) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Background Opacity", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Text("${(clean.backgroundOpacity * 100f).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.textPrimary)
                    }
                    ThinAccentSlider(
                        value = clean.backgroundOpacity,
                        onValueChange = { onUpdateStyle(clean.copy(backgroundOpacity = it)) },
                        valueRange = 0.0f..1.0f,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Outline Thickness", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text(String.format(Locale.US, "%.1f", clean.outlineThickness), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.textPrimary)
                }
                ThinAccentSlider(
                    value = clean.outlineThickness,
                    onValueChange = { onUpdateStyle(clean.copy(outlineThickness = it)) },
                    valueRange = SubtitleStyleSettings.MIN_OUTLINE_THICKNESS..SubtitleStyleSettings.MAX_OUTLINE_THICKNESS,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Drop Shadow", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Switch(
                        checked = clean.shadowEnabled,
                        onCheckedChange = { onUpdateStyle(clean.copy(shadowEnabled = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accent,
                        ),
                    )
                }
                if (clean.shadowEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Shadow Strength", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Text(String.format(Locale.US, "%.1f", clean.shadowStrength), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.textPrimary)
                    }
                    ThinAccentSlider(
                        value = clean.shadowStrength,
                        onValueChange = { onUpdateStyle(clean.copy(shadowStrength = it)) },
                        valueRange = SubtitleStyleSettings.MIN_SHADOW_STRENGTH..SubtitleStyleSettings.MAX_SHADOW_STRENGTH,
                    )
                }
            }

            // Placement & Alignment
            SubGlassCard(padding = spec.cardPadding) {
                Text("Vertical Position", style = MaterialTheme.typography.titleSmall, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtitleVerticalPlacement.entries.forEach { placement ->
                        SubPill(
                            label = placement.label,
                            selected = clean.verticalPlacement == placement,
                            compact = spec.isLandscape,
                            onClick = { onUpdateStyle(clean.copy(verticalPlacement = placement)) },
                        )
                    }
                }
                if (clean.verticalPlacement != SubtitleVerticalPlacement.CENTER) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Edge Offset", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Text("${(clean.bottomOffsetFraction * 100f).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.textPrimary)
                    }
                    ThinAccentSlider(
                        value = clean.bottomOffsetFraction,
                        onValueChange = { onUpdateStyle(clean.copy(bottomOffsetFraction = it)) },
                        valueRange = SubtitleStyleSettings.MIN_BOTTOM_OFFSET..SubtitleStyleSettings.MAX_BOTTOM_OFFSET,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Horizontal Alignment", style = MaterialTheme.typography.labelLarge, color = palette.accentBright, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtitleHorizontalAlign.entries.forEach { align ->
                        SubPill(
                            label = align.label,
                            selected = clean.horizontalAlignment == align,
                            compact = spec.isLandscape,
                            onClick = { onUpdateStyle(clean.copy(horizontalAlignment = align)) },
                        )
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) SubSheetContainer else palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        scrimColor = Color.Black.copy(alpha = 0.65f),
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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(if (spec.isLandscape) 32.dp else 36.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.20f))
                            .border(1.dp, palette.accentBright.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Subtitles, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(if (spec.isLandscape) 17.dp else 19.dp))
                    }
                    Text(
                        "Subtitle Settings",
                        style = if (spec.isLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                StatusPill(
                    label = "${uiState.subtitleTracks.size} track${if (uiState.subtitleTracks.size == 1) "" else "s"}",
                    color = palette.accentBright,
                )
            }

            // Compact Live Preview Strip (with Bengali conjunct support)
            SubtitleLivePreviewBox(
                style = clean,
                isImageSubtitle = uiState.activeSubtitleIsImage,
                assRespectingOriginal = uiState.activeSubtitleIsAss && clean.assRespectOriginalStyle,
            )

            // Honest Bitmap Subtitle (PGS/VobSub) Limitation Banner
            if (uiState.activeSubtitleIsImage) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.amber.copy(alpha = 0.14f))
                        .border(1.dp, palette.amber.copy(alpha = 0.50f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("subtitle_bitmap_notice"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Image subtitle styling note",
                        tint = palette.amber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Image subtitle (PGS / VobSub) detected. Custom font, color, background, outline, and shadow styles cannot apply to bitmap images — track selection, Off, delay, and vertical placement still work.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                    )
                }
            }

            if (spec.isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spec.sectionSpacing),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(modifier = Modifier.weight(0.95f)) { leftColumn() }
                    Box(modifier = Modifier.weight(1.05f)) { rightColumn() }
                }
            } else {
                leftColumn()
                rightColumn()
            }

            // Reset & Done row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .defaultMinSize(minHeight = if (spec.isLandscape) 44.dp else 48.dp)
                        .testTag("subtitle_reset_defaults_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Defaults", color = palette.textSecondary, fontSize = 13.sp)
                }
                GlassButton(
                    onClick = onDismiss,
                    accentGlow = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = if (spec.isLandscape) 44.dp else 48.dp),
                ) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SubtitleLivePreviewBox(
    style: SubtitleStyleSettings,
    isImageSubtitle: Boolean = false,
    assRespectingOriginal: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bengaliFont = remember { FontFamily(Font(R.font.noto_sans_bengali)) }
    val composeFontFamily = remember(style.fontFamily, bengaliFont) {
        when (style.fontFamily) {
            SubtitleFontFamily.BENGALI -> bengaliFont
            SubtitleFontFamily.SERIF -> FontFamily.Serif
            SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
            SubtitleFontFamily.SANS -> FontFamily.SansSerif
            SubtitleFontFamily.DEFAULT -> FontFamily.Default
        }
    }

    val textColor = Color(style.textColorArgb.toInt()).copy(alpha = style.textOpacity.coerceIn(0.25f, 1f))
    val bgColor = if (style.backgroundEnabled && style.backgroundOpacity > 0.01f) {
        Color(style.backgroundColorArgb.toInt()).copy(alpha = style.backgroundOpacity.coerceIn(0f, 1f))
    } else {
        Color.Transparent
    }
    val textAlign = when (style.horizontalAlignment) {
        SubtitleHorizontalAlign.LEFT -> TextAlign.Start
        SubtitleHorizontalAlign.CENTER -> TextAlign.Center
        SubtitleHorizontalAlign.RIGHT -> TextAlign.End
    }
    val contentAlignment = when (style.verticalPlacement) {
        SubtitleVerticalPlacement.TOP -> when (style.horizontalAlignment) {
            SubtitleHorizontalAlign.LEFT -> Alignment.TopStart
            SubtitleHorizontalAlign.CENTER -> Alignment.TopCenter
            SubtitleHorizontalAlign.RIGHT -> Alignment.TopEnd
        }
        SubtitleVerticalPlacement.CENTER -> when (style.horizontalAlignment) {
            SubtitleHorizontalAlign.LEFT -> Alignment.CenterStart
            SubtitleHorizontalAlign.CENTER -> Alignment.Center
            SubtitleHorizontalAlign.RIGHT -> Alignment.CenterEnd
        }
        SubtitleVerticalPlacement.BOTTOM -> when (style.horizontalAlignment) {
            SubtitleHorizontalAlign.LEFT -> Alignment.BottomStart
            SubtitleHorizontalAlign.CENTER -> Alignment.BottomCenter
            SubtitleHorizontalAlign.RIGHT -> Alignment.BottomEnd
        }
    }
    val shadow = if (style.shadowEnabled && style.shadowStrength > 0.05f) {
        Shadow(
            color = Color.Black.copy(alpha = (0.55f + style.shadowStrength / 10f).coerceIn(0.35f, 0.92f)),
            offset = Offset(style.shadowStrength * 1.1f, style.shadowStrength * 1.1f),
            blurRadius = style.shadowStrength * 2.2f,
        )
    } else null

    val previewSp = (style.fontSizeSp * 0.64f).coerceIn(11f, 20f).sp
    val fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp, max = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A1418), Color(0xFF0A0A0E), Color(0xFF141822)),
                ),
            )
            .border(1.dp, SubSheetBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("subtitle_live_preview"),
        contentAlignment = contentAlignment,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bgColor)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            if (style.outlineThickness > 0.2f && !style.backgroundEnabled) {
                Text(
                    text = SubtitleStyleSettings.PREVIEW_SAMPLE_TEXT,
                    maxLines = 2,
                    style = TextStyle(
                        fontFamily = composeFontFamily,
                        fontSize = previewSp,
                        fontWeight = fontWeight,
                        textAlign = textAlign,
                        color = Color.Black.copy(alpha = style.textOpacity.coerceIn(0.5f, 1f)),
                        drawStyle = Stroke(
                            miter = 4f,
                            width = (style.outlineThickness * 1.4f).coerceIn(1f, 8f),
                            join = StrokeJoin.Round,
                        ),
                    ),
                )
            }
            Text(
                text = SubtitleStyleSettings.PREVIEW_SAMPLE_TEXT,
                maxLines = 2,
                style = TextStyle(
                    fontFamily = composeFontFamily,
                    fontSize = previewSp,
                    fontWeight = fontWeight,
                    textAlign = textAlign,
                    color = textColor,
                    shadow = shadow,
                ),
            )
        }

        if (isImageSubtitle || assRespectingOriginal) {
            Text(
                text = if (isImageSubtitle) "Preview only (bitmap sub)" else "ASS original style kept",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun SubGlassCard(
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
                    if (palette.isDark) {
                        listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f), Color(0x4016161B))
                    } else {
                        listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.80f))
                    },
                ),
            )
            .border(1.dp, if (palette.isDark) SubSheetBorder else palette.glassBorder, RoundedCornerShape(14.dp))
            .padding(padding),
    ) {
        content()
    }
}

@Composable
private fun SubTrackRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
        animationSpec = tween(150),
        label = "sub_track_bg",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) 42.dp else 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, if (selected) palette.accentBright.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = if (selected) Color.White else palette.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = "Selected", tint = palette.accentBright, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SubPill(
    label: String,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 38.dp else 44.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (selected) palette.accentBright else Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 13.dp, vertical = if (compact) 5.dp else 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = if (compact) 12.sp else 13.sp),
            color = if (selected) Color.White else palette.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun DelayChip(
    label: String,
    highlighted: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 40.dp else 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) palette.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (highlighted) palette.accentBright else Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compact) 11.sp else 12.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (highlighted) palette.accentBright else palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ColorSwatchCircle(
    color: Color,
    label: String,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Box(
        modifier = Modifier
            .size(if (compact) 40.dp else 46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 34.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) palette.accentBright else SubSheetBorder,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = label,
                    tint = CinetraColorMath.contrastingForeground(color),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
