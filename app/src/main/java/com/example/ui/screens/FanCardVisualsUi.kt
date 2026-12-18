package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.theme.CinetraTheme
import com.example.data.LocalFanProfileState
import com.example.profile.FanCardColorTheme
import com.example.profile.FanCardIdFormatter
import com.example.profile.FanCardTierCalculator
import com.example.profile.WatchedCategoryBreakdown
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FanCardFlipWidget(
    profile: LocalFanProfileState,
    breakdown: WatchedCategoryBreakdown,
    recentlyViewed: List<RecentlyViewedEntry>,
    colorTheme: FanCardColorTheme,
    isExportingPng: Boolean,
    onSelectColor: (FanCardColorTheme) -> Unit,
    onDownloadPng: () -> Unit,
    onSharePng: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    var isFlipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "fan_card_flip_rotation",
    )
    val density = LocalDensity.current.density
    val tierProgress = remember(breakdown.totalWatched) {
        FanCardTierCalculator.evaluate(breakdown.totalWatched)
    }
    val groupedId = remember(profile.profileId) {
        FanCardIdFormatter.formatGrouped(profile.profileId)
    }
    val memberSince = remember(profile.createdAtMs) {
        FanCardIdFormatter.formatMemberSince(profile.createdAtMs)
    }
    val posters = remember(recentlyViewed) { recentlyViewed.take(4) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 14f * density
                }
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (isFlipped) "Show Fan Card front" else "Flip Fan Card to see stats",
                ) { isFlipped = !isFlipped }
                .testTag("fan_card_interactive_surface"),
        ) {
            if (rotation <= 90f) {
                FanCardFrontFace(
                    profile = profile,
                    groupedId = groupedId,
                    memberSince = memberSince,
                    tierLabel = tierProgress.currentTier.label,
                    tierBadgeColor = tierProgress.currentTier.badgeColor,
                    tierBadgeTextColor = tierProgress.currentTier.badgeTextColor,
                    theme = colorTheme,
                    recentPosters = posters,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f },
                ) {
                    FanCardBackFace(
                        profile = profile,
                        memberSince = memberSince,
                        breakdown = breakdown,
                        tierProgress = tierProgress,
                        theme = colorTheme,
                    )
                }
            }
        }

        // Card Colour Picker
        FanCardColorPickerRow(
            selectedKey = colorTheme.key,
            onSelect = onSelectColor,
        )

        // PNG Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onDownloadPng,
                enabled = !isExportingPng,
                modifier = Modifier.weight(1f).height(48.dp).testTag("fan_card_download_png_button"),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = palette.goldStar, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Download PNG", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onSharePng,
                enabled = !isExportingPng,
                modifier = Modifier.weight(1f).height(48.dp).testTag("fan_card_share_png_button"),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = palette.goldStar, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share Card", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FanCardFrontFace(
    profile: LocalFanProfileState,
    groupedId: String,
    memberSince: String,
    tierLabel: String,
    tierBadgeColor: Color,
    tierBadgeTextColor: Color,
    theme: FanCardColorTheme,
    recentPosters: List<RecentlyViewedEntry>,
) {
    val palette = CinetraTheme.palette
    val cardBrush = Brush.linearGradient(
        colors = listOf(theme.gradientStart, theme.gradientMid, theme.gradientEnd),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cardBrush, RoundedCornerShape(22.dp))
            .border(1.5.dp, theme.borderAccent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("fan_card_front"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Brand + Tier + Chip Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FanCardChipGraphic(modifier = Modifier.size(width = 40.dp, height = 28.dp))
                    Column {
                        Text(
                            text = "CINETRA",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.8.sp,
                            color = Color.White,
                        )
                        Text(
                            text = "OFFICIAL FAN PASS",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                            color = theme.borderAccent,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(tierBadgeColor)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${tierLabel.uppercase()} TIER",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tierBadgeTextColor,
                        )
                    }
                    FanAvatarBadge(
                        avatarId = profile.avatarId,
                        localPhotoPath = profile.localAvatarPhotoPath,
                        fallbackInitial = profile.displayName.ifBlank { "C" },
                        size = 38.dp,
                        accentBorder = true,
                    )
                }
            }

            // Middle: CT-ID + Name + Member Since
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = groupedId,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp,
                    color = Color(0xFFFFD54F),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.displayName.ifBlank { "Cinetra Fan" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "SINCE $memberSince",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Flip,
                            contentDescription = null,
                            tint = palette.goldStar.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Tap to flip",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            // Bottom 4-Poster Film Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (slot in 0 until 4) {
                    val item = recentPosters.getOrNull(slot)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.36f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item != null && item.posterUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "REEL ${slot + 1}",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.42f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FanCardBackFace(
    profile: LocalFanProfileState,
    memberSince: String,
    breakdown: WatchedCategoryBreakdown,
    tierProgress: com.example.profile.FanCardTierProgress,
    theme: FanCardColorTheme,
) {
    val cardBrush = Brush.linearGradient(
        colors = listOf(theme.gradientEnd, theme.gradientMid, theme.gradientStart),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cardBrush, RoundedCornerShape(22.dp))
            .border(1.5.dp, theme.borderAccent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("fan_card_back"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.displayName.ifBlank { "Cinetra Fan" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Member since $memberSince • ${profile.profileId}",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
                Text(
                    text = "cinetra.site",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.borderAccent,
                )
            }

            // 4 Watched Category Counts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BackStatCell(label = "Movie", count = breakdown.movies, modifier = Modifier.weight(1f))
                BackStatCell(label = "Series", count = breakdown.series, modifier = Modifier.weight(1f))
                BackStatCell(label = "Drama", count = breakdown.drama, modifier = Modifier.weight(1f))
                BackStatCell(label = "Anime", count = breakdown.anime, modifier = Modifier.weight(1f))
            }

            // Tier Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val nextLabel = tierProgress.nextTier?.let {
                        "${tierProgress.currentTier.label} -> ${it.label}"
                    } ?: "${tierProgress.currentTier.label} VIP"
                    Text(
                        text = nextLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = theme.borderAccent,
                    )
                    val remainingLabel = tierProgress.nextTier?.let {
                        "${tierProgress.remainingToNext} more to unlock"
                    } ?: "${tierProgress.watchedCount} watched"
                    Text(
                        text = remainingLabel,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
                LinearProgressIndicator(
                    progress = { tierProgress.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = theme.borderAccent,
                    trackColor = Color.White.copy(alpha = 0.18f),
                )
            }

            // Encoded Barcode for CT-XXXXXX
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FanCardBarcodeCanvas(
                    code = profile.profileId.ifBlank { "CT-CINETRA" },
                    modifier = Modifier.fillMaxWidth().height(26.dp),
                )
            }
        }
    }
}

@Composable
private fun BackStatCell(label: String, count: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = count.toString(),
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFFFD54F),
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.78f),
        )
    }
}

@Composable
private fun FanCardChipGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val chipBrush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFE082), Color(0xFFFFC107), Color(0xFFB28704)),
        )
        drawRoundRect(
            brush = chipBrush,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(h * 0.22f, h * 0.22f),
        )
        val linePaintColor = Color(0xFF4B3800).copy(alpha = 0.55f)
        val stroke = 1.6f
        drawRoundRect(
            color = linePaintColor,
            topLeft = Offset(w * 0.08f, h * 0.10f),
            size = Size(w * 0.84f, h * 0.80f),
            cornerRadius = CornerRadius(h * 0.16f, h * 0.16f),
            style = Stroke(width = stroke),
        )
        drawLine(linePaintColor, Offset(w * 0.34f, h * 0.10f), Offset(w * 0.34f, h * 0.90f), strokeWidth = stroke)
        drawLine(linePaintColor, Offset(w * 0.66f, h * 0.10f), Offset(w * 0.66f, h * 0.90f), strokeWidth = stroke)
        drawLine(linePaintColor, Offset(w * 0.08f, h * 0.50f), Offset(w * 0.34f, h * 0.50f), strokeWidth = stroke)
        drawLine(linePaintColor, Offset(w * 0.66f, h * 0.50f), Offset(w * 0.92f, h * 0.50f), strokeWidth = stroke)
    }
}

@Composable
private fun FanCardBarcodeCanvas(code: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pattern = buildBarcodeBars(code)
        val totalUnits = pattern.sum().coerceAtLeast(1)
        val unitWidth = size.width / totalUnits.toFloat()
        var cursor = 0f
        pattern.forEachIndexed { idx, units ->
            val barWidth = units * unitWidth
            if (idx % 2 == 0) {
                drawRect(
                    color = Color(0xFF101218),
                    topLeft = Offset(cursor, 0f),
                    size = Size(barWidth.coerceAtLeast(1f), size.height),
                )
            }
            cursor += barWidth
        }
    }
}

internal fun buildBarcodeBars(code: String): List<Int> {
    val clean = code.trim().ifBlank { "CT-000000" }
    val bars = mutableListOf(2, 1, 1, 2, 1, 1) // start guard
    clean.forEach { ch ->
        val bits = ch.code
        for (shift in 0 until 5) {
            val wide = ((bits shr shift) and 1) == 1
            bars.add(if (wide) 3 else 1)
        }
    }
    bars.addAll(listOf(2, 1, 1, 2, 1)) // end guard
    return bars
}

@Composable
fun FanCardColorPickerRow(
    selectedKey: String,
    onSelect: (FanCardColorTheme) -> Unit,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().testTag("fan_card_color_picker"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Card Colour",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FanCardColorTheme.entries.forEach { theme ->
                val selected = theme.key == selectedKey
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = "Choose ${theme.label} card colour",
                        ) { onSelect(theme) }
                        .semantics { contentDescription = "${theme.label} card colour" }
                        .testTag("card_color_${theme.key}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(theme.swatchColor)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) palette.goldStar else palette.glassBorder,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

object FanCardPngExporter {
    fun renderCardBitmap(
        profile: LocalFanProfileState,
        breakdown: WatchedCategoryBreakdown,
        theme: FanCardColorTheme,
    ): Bitmap {
        val width = 1080
        val height = 680
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                intArrayOf(theme.gradientStart.toArgb(), theme.gradientMid.toArgb(), theme.gradientEnd.toArgb()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        val cardRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(cardRect, 44f, 44f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = theme.borderAccent.toArgb()
        }
        canvas.drawRoundRect(RectF(6f, 6f, width - 6f, height - 6f), 42f, 42f, borderPaint)

        // Gold Chip
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(64f, 64f, 184f, 148f, 0xFFFFE082.toInt(), 0xFFB28704.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(64f, 64f, 184f, 148f), 18f, 18f, chipPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("CINETRA", 210f, 108f, brandPaint)

        val subBrandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.borderAccent.toArgb()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        canvas.drawText("OFFICIAL FAN PASS", 210f, 140f, subBrandPaint)

        // Tier Pill
        val tierProgress = FanCardTierCalculator.evaluate(breakdown.totalWatched)
        val tierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tierProgress.currentTier.badgeColor.toArgb()
        }
        canvas.drawRoundRect(RectF(770f, 68f, 1016f, 130f), 31f, 31f, tierPaint)
        val tierTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tierProgress.currentTier.badgeTextColor.toArgb()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${tierProgress.currentTier.label.uppercase()} TIER", 893f, 108f, tierTextPaint)

        // Grouped CT-ID
        val idPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFD54F.toInt()
            textSize = 58f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(FanCardIdFormatter.formatGrouped(profile.profileId), 64f, 290f, idPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(profile.displayName.ifBlank { "Cinetra Fan" }, 64f, 365f, namePaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 26f
        }
        val since = FanCardIdFormatter.formatMemberSince(profile.createdAtMs)
        canvas.drawText(
            "SINCE $since  •  ${breakdown.totalWatched} WATCHED  •  cinetra.site",
            64f,
            414f,
            metaPaint,
        )

        // Bottom Strip
        val slotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x44000000 }
        val slotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x33FFFFFF
        }
        val slotWidth = 222f
        val gap = 21f
        for (i in 0 until 4) {
            val left = 64f + i * (slotWidth + gap)
            val rect = RectF(left, 476f, left + slotWidth, 614f)
            canvas.drawRoundRect(rect, 18f, 18f, slotPaint)
            canvas.drawRoundRect(rect, 18f, 18f, slotBorderPaint)
        }

        // Barcode inside bottom-right watermark bar
        val bars = buildBarcodeBars(profile.profileId)
        val totalUnits = bars.sum().coerceAtLeast(1)
        val barBox = RectF(64f, 492f, 460f, 598f)
        val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt() }
        canvas.drawRoundRect(barBox, 14f, 14f, barBg)
        val unitW = (barBox.width() - 32f) / totalUnits.toFloat()
        var x = barBox.left + 16f
        val darkBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF101218.toInt() }
        bars.forEachIndexed { idx, w ->
            val bw = w * unitW
            if (idx % 2 == 0) {
                canvas.drawRect(x, barBox.top + 16f, x + bw, barBox.bottom - 16f, darkBarPaint)
            }
            x += bw
        }

        return bmp
    }

    suspend fun saveToDownloads(
        context: Context,
        profile: LocalFanProfileState,
        breakdown: WatchedCategoryBreakdown,
        theme: FanCardColorTheme,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderCardBitmap(profile, breakdown, theme)
            val fileName = "cinetra_fan_card_${profile.profileId.ifBlank { "member" }}.png"
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "image/png")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Cinetra")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create download destination")
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: error("Unable to open download output stream")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    "Saved to Downloads/Cinetra/$fileName"
                } else {
                    val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.filesDir, "fan_cards")
                    val targetDir = File(fallbackDir, "Cinetra").apply { mkdirs() }
                    val file = File(targetDir, fileName)
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
                    "Saved to ${file.absolutePath}"
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun shareCardPng(
        context: Context,
        profile: LocalFanProfileState,
        breakdown: WatchedCategoryBreakdown,
        theme: FanCardColorTheme,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderCardBitmap(profile, breakdown, theme)
            val cacheFolder = File(context.cacheDir, "fan_cards").apply { mkdirs() }
            val outFile = File(cacheFolder, "cinetra_fan_card.png")
            try {
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                bitmap.recycle()
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "My Cinetra Fan Card (${profile.profileId}) • cinetra.site")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Cinetra Fan Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
