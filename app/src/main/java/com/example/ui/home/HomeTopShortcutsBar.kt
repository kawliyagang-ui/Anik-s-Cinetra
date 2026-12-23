package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.StatusPill
import com.example.ui.tour.TourAnchorKey
import com.example.ui.tour.tourAnchor

@Composable
fun HomeTopShortcutsBar(
    unseen24hCount: Int,
    kidsProfileEnabled: Boolean,
    restrictAdultEnabled: Boolean,
    showPrivateZone: Boolean,
    callbacks: HomeShortcutCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val primaryItems = HomeTopShortcutsLogic.primaryShortcuts(unseen24hCount)
    val safetyBadge = HomeTopShortcutsLogic.safetyBadge(
        kidsProfileEnabled = kidsProfileEnabled,
        restrictAdultEnabled = restrictAdultEnabled,
    )
    val secondaryItems = HomeTopShortcutsLogic.secondaryShortcuts(
        showPrivateZone = showPrivateZone,
        kidsProfileEnabled = kidsProfileEnabled,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // First row: 4 equal-width prominent shortcut tiles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            primaryItems.forEach { item ->
                val tileModifier = Modifier
                    .weight(1f)
                    .let { base ->
                        if (item.action == HomePrimaryShortcutAction.LIVE_SPORTS) {
                            base.tourAnchor(TourAnchorKey.HOME_LIVE_SPORTS_CHIP)
                        } else {
                            base
                        }
                    }
                HomePrimaryShortcutTile(
                    spec = item,
                    icon = primaryIconFor(item.action),
                    badgeColor = when (item.action) {
                        HomePrimaryShortcutAction.LIVE_SPORTS -> palette.roseError
                        HomePrimaryShortcutAction.UPDATES_24H -> palette.accentBright
                        else -> palette.accentBright
                    },
                    onClick = { HomeTopShortcutsLogic.dispatchPrimary(item.action, callbacks) },
                    modifier = tileModifier,
                )
            }
        }

        // Second row: compact secondary chips with stable height & horizontal scroll when narrow
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("home_secondary_shortcuts_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (safetyBadge != null) {
                item(key = "sec_safety_pill") {
                    Box(
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StatusPill(
                            label = safetyBadge.label,
                            color = when (safetyBadge.kind) {
                                HomeSafetyBadgeKind.KIDS_PROFILE -> palette.emerald
                                HomeSafetyBadgeKind.ADULT_RESTRICTED -> palette.amber
                            },
                            modifier = Modifier.testTag(safetyBadge.testTag),
                        )
                    }
                }
            }
            items(secondaryItems, key = { it.action.name }) { chip ->
                HomeSecondaryCompactChip(
                    label = chip.label,
                    icon = secondaryIconFor(chip.action),
                    onClick = { HomeTopShortcutsLogic.dispatchSecondary(chip.action, callbacks) },
                    testTag = chip.testTag,
                )
            }
        }
    }
}

@Composable
private fun HomePrimaryShortcutTile(
    spec: HomePrimaryShortcutSpec,
    icon: ImageVector,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(14.dp)
    val tileBrush = Brush.verticalGradient(
        colors = if (palette.isDark) {
            listOf(
                Color.White.copy(alpha = 0.09f),
                palette.glassSurface.copy(alpha = 0.72f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.92f),
                Color.White.copy(alpha = 0.74f),
            )
        }
    )

    Column(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(tileBrush)
            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.42f), shape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = spec.contentDescription }
            .testTag(spec.testTag)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            if (!spec.badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = if (palette.isDark) 0.18f else 0.14f),
                    border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (spec.hasLiveDot) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                            )
                        }
                        Text(
                            text = spec.badgeText,
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = spec.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                lineHeight = 13.5.sp,
            ),
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeSecondaryCompactChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = CinetraTheme.palette
    val shape = RoundedCornerShape(999.dp)
    val bgBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.85f),
            Color.White.copy(alpha = if (palette.isDark) 0.03f else 0.70f),
        )
    )

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(bgBrush)
                .border(1.dp, palette.glassBorder, shape)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun primaryIconFor(action: HomePrimaryShortcutAction): ImageVector = when (action) {
    HomePrimaryShortcutAction.LIVE_SPORTS -> Icons.Default.LiveTv
    HomePrimaryShortcutAction.MATCH_CENTRE -> Icons.Default.SportsSoccer
    HomePrimaryShortcutAction.CINETRA_AI -> Icons.Outlined.AutoAwesome
    HomePrimaryShortcutAction.UPDATES_24H -> Icons.Default.Schedule
}

private fun secondaryIconFor(action: HomeSecondaryShortcutAction): ImageVector = when (action) {
    HomeSecondaryShortcutAction.CUSTOMIZE_HOME -> Icons.Default.Tune
    HomeSecondaryShortcutAction.WEBSITE -> Icons.Default.Public
    HomeSecondaryShortcutAction.PRIVATE_ZONE -> Icons.Default.Lock
}
