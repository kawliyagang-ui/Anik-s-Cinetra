package com.cinetra.shared.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinetra.shared.R
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.theme.CinetraTheme
import java.util.Locale

val LocalCompactChipsEnabled = staticCompositionLocalOf { false }

/**
 * Global reusable Luxury Red Glassmorphism + Frosted Glass background.
 * Renders deep obsidian with dark crimson red glowing smoke clouds and ambient light effects
 * in Dark mode, and clean frosted daylight in Light mode.
 */
@Composable
fun CinetraGlassBackground(
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = CinetraTheme.palette
    val darkBase = remember(palette) { Color(0xFF050507) }
    val lightBase = remember { Color(0xFFF7F7FA) }
    val accent = palette.accent
    val accentDeep = palette.accentDeep
    val isDark = palette.isDark
    val glowScale = if (accent.luminance() > 0.85f) 0.22f else 1f

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val w = size.width
                val h = size.height
                if (isDark) {
                    drawRect(color = darkBase)
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.42f * glowScale), accentDeep.copy(alpha = 0.18f * glowScale), Color.Transparent),
                            center = Offset(w * 0.04f, h * 0.06f),
                            radius = w * 0.85f,
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.50f * glowScale), accentDeep.copy(alpha = 0.22f * glowScale), Color.Transparent),
                            center = Offset(w * 0.94f, h * 0.10f),
                            radius = w * 0.92f,
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.34f * glowScale), accentDeep.copy(alpha = 0.15f * glowScale), Color.Transparent),
                            center = Offset(0f, h * 0.44f),
                            radius = w * 0.82f,
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.28f * glowScale), accentDeep.copy(alpha = 0.11f * glowScale), Color.Transparent),
                            center = Offset(w, h * 0.58f),
                            radius = w * 0.72f,
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.40f * glowScale), accentDeep.copy(alpha = 0.16f * glowScale), Color.Transparent),
                            center = Offset(w * 0.08f, h * 0.92f),
                            radius = w * 0.88f,
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.48f * glowScale), accentDeep.copy(alpha = 0.20f * glowScale), Color.Transparent),
                            center = Offset(w * 0.90f, h * 0.90f),
                            radius = w * 0.95f,
                        )
                    )
                    if (scrimAlpha > 0f) {
                        drawRect(color = Color.Black.copy(alpha = scrimAlpha))
                    }
                } else {
                    drawRect(color = lightBase)
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.08f * glowScale), Color.Transparent),
                            center = Offset(w * 0.85f, h * 0.10f),
                            radius = w * 0.85f,
                        )
                    )
                    if (scrimAlpha > 0f) {
                        drawRect(color = Color.White.copy(alpha = scrimAlpha * 0.5f))
                    }
                }
            },
        content = content,
    )
}

@Composable
fun CinetraLogoBadge(
    modifier: Modifier = Modifier,
    logoSize: Dp = 34.dp,
    title: String = "Cinetra",
    subtitle: String? = null,
) {
    val palette = CinetraTheme.palette
    val markShape = RoundedCornerShape(10.dp)
    val badgeLetterColor = palette.onAccent
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(logoSize)
                .clip(markShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.accentBright, palette.accent, palette.accentDeep)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.25f), markShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "C",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = badgeLetterColor,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.textPrimary,
                maxLines = 1,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                        lineHeight = 10.sp,
                    ),
                    color = palette.accentBright,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Premium Luxury Frosted Glass card with translucent surface and subtle frosted borders.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = CinetraTheme.palette
    val borderColor = if (accentBorder) palette.glassBorderAccent else palette.glassBorder
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (palette.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.02f),
                            Color(0x4718181D),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.90f),
                            Color.White.copy(alpha = 0.78f),
                        )
                    }
                )
            )
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = { Column(content = content) },
    )
}

/**
 * Transparent frosted glass button with subtle border and optional red accent glow.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentGlow: Boolean = false,
    shape: Shape = RoundedCornerShape(14.dp),
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = CinetraTheme.palette
    val isLightMonochrome = !palette.isDark && palette.accent.luminance() > 0.85f
    val borderColor = if (accentGlow) palette.glassBorderAccent else palette.glassBorder
    val bgBrush = if (accentGlow) {
        if (isLightMonochrome) {
            Brush.horizontalGradient(
                listOf(Color(0xFFE6E6EC), Color(0xFFD6D6DE))
            )
        } else {
            Brush.horizontalGradient(
                listOf(
                    palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.85f),
                    palette.accentDeep.copy(alpha = if (palette.isDark) 0.20f else 0.70f),
                )
            )
        }
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (palette.isDark) 0.12f else 0.85f),
                Color.White.copy(alpha = if (palette.isDark) 0.04f else 0.70f),
            )
        )
    }
    Surface(
        onClick = onClick,
        modifier = modifier.clip(shape),
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Category/Genre filter chip with luxury frosted glass treatment.
 */
@Composable
fun GlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    testTag: String? = null,
    compact: Boolean = LocalCompactChipsEnabled.current,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(999.dp)
    val isLightMonochrome = !palette.isDark && palette.accent.luminance() > 0.85f
    val borderColor = if (selected) {
        if (isLightMonochrome) palette.accentBright else palette.accent
    } else {
        palette.glassBorder
    }
    val bgBrush = if (selected) {
        if (isLightMonochrome) {
            Brush.horizontalGradient(
                listOf(Color(0xFFE6E6EC), Color(0xFFD6D6DE))
            )
        } else {
            Brush.horizontalGradient(
                listOf(
                    palette.accent.copy(alpha = if (palette.isDark) 0.90f else 0.90f),
                    palette.accentDeep.copy(alpha = if (palette.isDark) 0.80f else 0.85f),
                )
            )
        }
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.85f),
                Color.White.copy(alpha = if (palette.isDark) 0.04f else 0.70f),
            )
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 5.dp else 8.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) palette.onAccent else palette.accentBright,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) palette.onAccent else palette.textPrimary,
            )
        }
    }
}

/**
 * Frosted Glass Search Bar with 1dp border and search icon.
 */
@Composable
fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    placeholder: String = "Search movies, series, genres...",
    modifier: Modifier = Modifier,
    testTag: String = "glass_search_bar",
    onSearch: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.90f),
                        Color.White.copy(alpha = if (palette.isDark) 0.04f else 0.75f),
                    )
                )
            )
            .border(1.dp, palette.glassBorder, shape)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "Search",
            tint = palette.accentBright,
            modifier = Modifier.size(20.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                cursorBrush = SolidColor(palette.accent),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch?.invoke() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = onClear,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTag}_clear"),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear search",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Branded fallback shown when poster & backdrop are missing or image loading fails:
 * dark obsidian surface, red C mark, and the title text.
 */
@Composable
fun BrandedPosterPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val darkSurfaceTop = Color(0xFF16161A)
    val darkSurfaceBottom = Color(0xFF0A0A0D)
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(darkSurfaceTop, darkSurfaceBottom)
                )
            )
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1C1C22))
                    .border(1.4.dp, palette.accentBright.copy(alpha = 0.78f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "C",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Black,
                    ),
                    color = palette.accentBright,
                )
            }
            Text(
                text = title.ifBlank { "Cinetra" },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 15.sp,
                ),
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Frosted Glass Poster Card for movies and TV series.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    title: String,
    posterUrl: String,
    rating: Double,
    badgeLabel: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 136.dp,
    year: String? = null,
    backdropUrl: String = "",
    showAdultBadge: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = CinetraTheme.palette
    val cardBorderColor = if (palette.isDark) Color.White.copy(alpha = 0.24f) else palette.glassBorder
    val effectiveImageUrl = posterUrl.trim().ifBlank { backdropUrl.trim() }
    var loadFailed by remember(effectiveImageUrl) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0E0E12))
                .border(1.dp, cardBorderColor, RoundedCornerShape(16.dp)),
        ) {
            if (effectiveImageUrl.isNotBlank() && !loadFailed) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val request = remember(effectiveImageUrl, context) {
                    coil.request.ImageRequest.Builder(context)
                        .data(effectiveImageUrl)
                        .placeholder(R.drawable.ic_poster_placeholder)
                        .error(R.drawable.ic_poster_placeholder)
                        .fallback(R.drawable.ic_poster_placeholder)
                        .crossfade(false)
                        .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                        .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    onSuccess = { loadFailed = false },
                )
            } else {
                BrandedPosterPlaceholder(
                    title = title,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            startY = 140f,
                        )
                    )
            )

            // Frosted Glass Rating Badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = CinetraColors.GoldStar,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = String.format(Locale.US, "%.1f", rating),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            if (!badgeLabel.isNullOrBlank()) {
                val badgeBg = CinetraColorMath.solidAccentContainer(palette)
                val badgeFg = CinetraColorMath.solidAccentContent(palette)
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }

            if (showAdultBadge) {
                Text(
                    text = "18+",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xD9991B1B))
                        .border(0.8.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!year.isNullOrBlank()) {
            Text(
                text = year,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color? = null,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val resolvedBase = color ?: palette.accent
    val pillTextColor = when {
        color == null || color == palette.accent || color == CinetraColors.Crimson -> palette.accentBright
        !palette.isDark -> CinetraColorMath.deriveBrightAccent(resolvedBase, isDark = false)
        else -> resolvedBase
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = resolvedBase.copy(alpha = if (palette.isDark) 0.18f else 0.13f),
        border = BorderStroke(1.dp, resolvedBase.copy(alpha = if (palette.isDark) 0.5f else 0.42f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = pillTextColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun OfflineBanner(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    acknowledged: Boolean? = null,
    onAcknowledge: (() -> Unit)? = null,
) {
    val palette = CinetraTheme.palette
    var internalDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            internalDismissed = false
        }
    }

    val isDismissed = acknowledged ?: internalDismissed
    val handleAcknowledge = onAcknowledge ?: { internalDismissed = true }

    AnimatedVisibility(visible = !isConnected && !isDismissed) {
        val noticeSurface = if (palette.isDark) Color(0xF01C1C22) else palette.surfaceVariant
        val noticeAccent = palette.textPrimary
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("offline_banner"),
            color = noticeSurface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = "Offline",
                    tint = noticeAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Offline mode: showing cached catalog data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = handleAcknowledge,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.glassBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("offline_banner_ok_button"),
                ) {
                    Text(
                        text = "OK",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = noticeAccent,
                    )
                }
            }
        }
    }
}

@Composable
fun LoadingView(message: String = "Loading Cinetra...") {
    val palette = CinetraTheme.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = palette.accent)
            Text(text = message, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.Movie,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    GlassCard(modifier = modifier.fillMaxWidth(), accentBorder = true) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Error",
                tint = palette.roseError,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                ) {
                    Text("Retry")
                }
            }
        }
    }
}
