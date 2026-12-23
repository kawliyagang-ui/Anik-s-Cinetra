package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.example.profile.AvatarCategory
import com.example.profile.AvatarEmblemKind
import com.example.profile.BuiltInAvatar
import com.example.profile.FanCardAvatarCatalog
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FanAvatarBadge(
    avatarId: String?,
    localPhotoPath: String?,
    fallbackInitial: String,
    size: Dp = 44.dp,
    accentBorder: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val photoFile = remember(localPhotoPath) {
        localPhotoPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    }
    val builtIn = remember(avatarId) { FanCardAvatarCatalog.findById(avatarId) }
    val borderColor = if (accentBorder) palette.accentBright else palette.glassBorder

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, borderColor, CircleShape)
            .background(builtIn?.backgroundColor ?: Color(0xFF18181D)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            photoFile != null -> {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "Profile photo avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            }
            builtIn != null -> {
                BuiltInAvatarEmblemCanvas(
                    avatar = builtIn,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                val letter = fallbackInitial.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
                Text(
                    text = letter,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.accentBright,
                )
            }
        }
    }
}

@Composable
fun BuiltInAvatarEmblemCanvas(
    avatar: BuiltInAvatar,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val brush = Brush.radialGradient(
            colors = listOf(avatar.secondaryColor, avatar.backgroundColor),
            center = Offset(size.width * 0.35f, size.height * 0.30f),
            radius = size.maxDimension * 0.85f,
        )
        drawCircle(brush = brush)
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.28f
        val stroke = Stroke(width = (size.minDimension * 0.065f).coerceAtLeast(1.8f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val glyph = avatar.glyphColor

        when (avatar.emblem) {
            AvatarEmblemKind.FILM_REEL -> {
                drawCircle(color = glyph, radius = r * 1.05f, center = Offset(cx, cy), style = stroke)
                drawCircle(color = glyph, radius = r * 0.22f, center = Offset(cx, cy))
                for (i in 0 until 4) {
                    val angle = i * (PI / 2.0)
                    val px = cx + (r * 0.60f * cos(angle)).toFloat()
                    val py = cy + (r * 0.60f * sin(angle)).toFloat()
                    drawCircle(color = glyph, radius = r * 0.16f, center = Offset(px, py))
                }
            }
            AvatarEmblemKind.DIRECTOR_CAM -> {
                val bw = r * 1.25f
                val bh = r * 0.88f
                drawRoundRect(
                    color = glyph,
                    topLeft = Offset(cx - bw * 0.62f, cy - bh * 0.45f),
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(r * 0.2f, r * 0.2f),
                    style = stroke,
                )
                val lens = Path().apply {
                    moveTo(cx + bw * 0.40f, cy - bh * 0.12f)
                    lineTo(cx + bw * 0.78f, cy - bh * 0.36f)
                    lineTo(cx + bw * 0.78f, cy + bh * 0.36f)
                    lineTo(cx + bw * 0.40f, cy + bh * 0.12f)
                    close()
                }
                drawPath(lens, color = glyph, style = stroke)
            }
            AvatarEmblemKind.CLAPPER -> {
                drawRoundRect(
                    color = glyph,
                    topLeft = Offset(cx - r * 0.9f, cy - r * 0.4f),
                    size = Size(r * 1.8f, r * 1.15f),
                    cornerRadius = CornerRadius(r * 0.16f, r * 0.16f),
                    style = stroke,
                )
                drawLine(glyph, Offset(cx - r * 0.9f, cy - r * 0.4f), Offset(cx + r * 0.7f, cy - r * 0.95f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(glyph, Offset(cx - r * 0.3f, cy - r * 0.6f), Offset(cx - r * 0.05f, cy - r * 0.4f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            AvatarEmblemKind.POPCORN_STAR -> {
                drawFivePointStar(cx, cy, r * 1.05f, r * 0.46f, glyph)
            }
            AvatarEmblemKind.CYBER_VISOR -> {
                drawRoundRect(
                    color = glyph,
                    topLeft = Offset(cx - r * 1.05f, cy - r * 0.45f),
                    size = Size(r * 2.1f, r * 0.88f),
                    cornerRadius = CornerRadius(r * 0.4f, r * 0.4f),
                    style = stroke,
                )
                drawLine(glyph, Offset(cx - r * 0.65f, cy), Offset(cx + r * 0.65f, cy), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            AvatarEmblemKind.GALAXY_ORBIT -> {
                drawCircle(color = glyph, radius = r * 0.36f, center = Offset(cx, cy))
                drawOval(
                    color = glyph,
                    topLeft = Offset(cx - r * 1.15f, cy - r * 0.46f),
                    size = Size(r * 2.3f, r * 0.92f),
                    style = stroke,
                )
            }
            AvatarEmblemKind.BOLT_HERO -> {
                val bolt = Path().apply {
                    moveTo(cx + r * 0.16f, cy - r * 1.05f)
                    lineTo(cx - r * 0.56f, cy + r * 0.10f)
                    lineTo(cx + r * 0.04f, cy + r * 0.10f)
                    lineTo(cx - r * 0.18f, cy + r * 1.05f)
                    lineTo(cx + r * 0.58f, cy - r * 0.12f)
                    lineTo(cx - r * 0.02f, cy - r * 0.12f)
                    close()
                }
                drawPath(bolt, color = glyph)
            }
            AvatarEmblemKind.MECHA_SHIELD -> {
                val shield = Path().apply {
                    moveTo(cx, cy - r * 1.05f)
                    lineTo(cx + r * 0.88f, cy - r * 0.62f)
                    lineTo(cx + r * 0.72f, cy + r * 0.32f)
                    lineTo(cx, cy + r * 1.05f)
                    lineTo(cx - r * 0.72f, cy + r * 0.32f)
                    lineTo(cx - r * 0.88f, cy - r * 0.62f)
                    close()
                }
                drawPath(shield, color = glyph, style = stroke)
            }
            AvatarEmblemKind.NOIR_HAT -> {
                drawLine(glyph, Offset(cx - r * 1.1f, cy + r * 0.35f), Offset(cx + r * 1.1f, cy + r * 0.35f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                val crown = Path().apply {
                    moveTo(cx - r * 0.64f, cy + r * 0.35f)
                    lineTo(cx - r * 0.42f, cy - r * 0.55f)
                    lineTo(cx, cy - r * 0.32f)
                    lineTo(cx + r * 0.42f, cy - r * 0.55f)
                    lineTo(cx + r * 0.64f, cy + r * 0.35f)
                    close()
                }
                drawPath(crown, color = glyph, style = stroke)
            }
            AvatarEmblemKind.CROWN_VIP -> {
                val crown = Path().apply {
                    moveTo(cx - r * 0.92f, cy + r * 0.58f)
                    lineTo(cx - r * 0.92f, cy - r * 0.42f)
                    lineTo(cx - r * 0.42f, cy + r * 0.05f)
                    lineTo(cx, cy - r * 0.70f)
                    lineTo(cx + r * 0.42f, cy + r * 0.05f)
                    lineTo(cx + r * 0.92f, cy - r * 0.42f)
                    lineTo(cx + r * 0.92f, cy + r * 0.58f)
                    close()
                }
                drawPath(crown, color = glyph, style = stroke)
            }
            AvatarEmblemKind.VINYL_WAVE -> {
                drawCircle(color = glyph, radius = r * 1.0f, center = Offset(cx, cy), style = stroke)
                drawCircle(color = glyph, radius = r * 0.48f, center = Offset(cx, cy), style = Stroke(width = stroke.width * 0.7f))
                drawCircle(color = glyph, radius = r * 0.16f, center = Offset(cx, cy))
            }
            AvatarEmblemKind.LANTERN_MYSTERY -> {
                drawRoundRect(
                    color = glyph,
                    topLeft = Offset(cx - r * 0.62f, cy - r * 0.65f),
                    size = Size(r * 1.24f, r * 1.45f),
                    cornerRadius = CornerRadius(r * 0.25f, r * 0.25f),
                    style = stroke,
                )
                drawCircle(color = glyph, radius = r * 0.22f, center = Offset(cx, cy + r * 0.08f))
            }
            AvatarEmblemKind.MONOGRAM_C -> {
                drawArc(
                    color = glyph,
                    startAngle = 42f,
                    sweepAngle = 276f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.85f, cy - r * 0.85f),
                    size = Size(r * 1.7f, r * 1.7f),
                    style = Stroke(width = stroke.width * 1.35f, cap = StrokeCap.Round),
                )
            }
            AvatarEmblemKind.GOLD_DIAMOND -> {
                val diamond = Path().apply {
                    moveTo(cx, cy - r * 1.05f)
                    lineTo(cx + r * 0.92f, cy)
                    lineTo(cx, cy + r * 1.05f)
                    lineTo(cx - r * 0.92f, cy)
                    close()
                }
                drawPath(diamond, color = glyph, style = stroke)
            }
            AvatarEmblemKind.PRISM_WAVE -> {
                val tri = Path().apply {
                    moveTo(cx, cy - r * 0.98f)
                    lineTo(cx + r * 0.94f, cy + r * 0.76f)
                    lineTo(cx - r * 0.94f, cy + r * 0.76f)
                    close()
                }
                drawPath(tri, color = glyph, style = stroke)
            }
            AvatarEmblemKind.AURORA_RING -> {
                drawCircle(color = glyph, radius = r * 0.95f, center = Offset(cx, cy), style = stroke)
                drawCircle(color = glyph.copy(alpha = 0.55f), radius = r * 0.55f, center = Offset(cx, cy), style = stroke)
            }
        }
    }
}

private fun DrawScope.drawFivePointStar(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float,
    color: Color,
) {
    val path = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) outerR else innerR
        val angle = -PI / 2.0 + i * (PI / 5.0)
        val x = cx + (radius * cos(angle)).toFloat()
        val y = cy + (radius * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

@Composable
fun AvatarPickerStrip(
    selectedAvatarId: String,
    localPhotoPath: String?,
    fallbackInitial: String,
    onSelectBuiltIn: (String) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onClearLocalPhoto: () -> Unit,
) {
    val palette = CinetraTheme.palette
    var showAllSheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPhotoPicked(uri)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("avatar_picker_strip"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Avatar Emblem",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            if (!localPhotoPath.isNullOrBlank()) {
                OutlinedButton(
                    onClick = onClearLocalPhoto,
                    modifier = Modifier.height(48.dp).testTag("avatar_remove_photo_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.roseError)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Remove Photo", color = palette.roseError, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(FanCardAvatarCatalog.QUICK_ROW, key = { it.id }) { item ->
                val isSelected = localPhotoPath.isNullOrBlank() && selectedAvatarId == item.id
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) palette.accentBright else palette.glassBorder,
                            shape = CircleShape,
                        )
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = "Select ${item.label} avatar",
                        ) {
                            onSelectBuiltIn(item.id)
                        }
                        .semantics { contentDescription = "${item.label} avatar" }
                        .testTag("avatar_quick_${item.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    BuiltInAvatarEmblemCanvas(
                        avatar = item,
                        modifier = Modifier.fillMaxSize().padding(3.dp).clip(CircleShape),
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(CinetraColorMath.solidAccentContainer(palette)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = CinetraColorMath.solidAccentContent(palette),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("avatar_use_photo_button"),
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accentBright)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Use My Photo", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { showAllSheet = true },
                modifier = Modifier.weight(1f).height(48.dp).testTag("avatar_all_button"),
            ) {
                Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.accentBright)
                Spacer(modifier = Modifier.width(6.dp))
                Text("All Avatars", color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (showAllSheet) {
        AllAvatarsBottomSheet(
            selectedAvatarId = selectedAvatarId,
            localPhotoPath = localPhotoPath,
            fallbackInitial = fallbackInitial,
            onSelectBuiltIn = {
                onSelectBuiltIn(it)
                showAllSheet = false
            },
            onPickPhotoClick = {
                showAllSheet = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onClearPhotoClick = {
                onClearLocalPhoto()
                showAllSheet = false
            },
            onDismiss = { showAllSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllAvatarsBottomSheet(
    selectedAvatarId: String,
    localPhotoPath: String?,
    fallbackInitial: String,
    onSelectBuiltIn: (String) -> Unit,
    onPickPhotoClick: () -> Unit,
    onClearPhotoClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf<AvatarCategory?>(null) }

    val filtered = remember(selectedCategory) {
        if (selectedCategory == null) FanCardAvatarCatalog.ALL
        else FanCardAvatarCatalog.ALL.filter { it.category == selectedCategory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF141418) else Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("all_avatars_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FanAvatarBadge(
                        avatarId = selectedAvatarId,
                        localPhotoPath = localPhotoPath,
                        fallbackInitial = fallbackInitial,
                        size = 44.dp,
                    )
                    Column {
                        Text(
                            text = "Choose Avatar",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (!localPhotoPath.isNullOrBlank()) "Using custom photo" else "16 original Cinetra emblems",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close avatars", tint = palette.textPrimary)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinetraColorMath.solidAccentContainer(palette),
                            selectedLabelColor = CinetraColorMath.solidAccentContent(palette),
                        ),
                    )
                }
                items(AvatarCategory.entries) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinetraColorMath.solidAccentContainer(palette),
                            selectedLabelColor = CinetraColorMath.solidAccentContent(palette),
                        ),
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxWidth().height(290.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { avatar ->
                    val active = localPhotoPath.isNullOrBlank() && selectedAvatarId == avatar.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectBuiltIn(avatar.id) }
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) palette.accentBright else palette.glassBorder,
                                    shape = CircleShape,
                                ),
                        ) {
                            BuiltInAvatarEmblemCanvas(avatar = avatar, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = avatar.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) palette.accentBright else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickPhotoClick,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick Custom Photo", color = palette.textPrimary)
                }
                if (!localPhotoPath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onClearPhotoClick,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Clear Photo", color = palette.roseError)
                    }
                }
            }
        }
    }
}
