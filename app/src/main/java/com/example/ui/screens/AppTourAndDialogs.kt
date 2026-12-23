package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme

private data class TourStep(
    val title: String,
    val description: String,
    val icon: ImageVector,
)

private val TOUR_STEPS = listOf(
    TourStep(
        title = "Home & 24H Fresh Feed",
        description = "Discover daily trending picks, OTT highlights, 24-hour additions, and customize which Home rows appear or their poster size.",
        icon = Icons.Default.Home,
    ),
    TourStep(
        title = "Smart Search & History",
        description = "Type movies, shows, people, years, or Romanized Bangla queries with instant typo-tolerant suggestions and local search history.",
        icon = Icons.Default.Search,
    ),
    TourStep(
        title = "Cinetra Player & Gestures",
        description = "Stream or play local MKV/MP4 files with swipe brightness/volume, double-tap seek, 2x hold speed, pinch zoom, and custom subtitles.",
        icon = Icons.Default.PlayCircle,
    ),
    TourStep(
        title = "Interactive Fan Card & Sync",
        description = "Flip your personal CT-ID Fan Card, track Silver/Gold/Platinum/Black tiers, export as PNG, or link Google to sync your library.",
        icon = Icons.Default.Badge,
    ),
    TourStep(
        title = "Private Zone, Kids & App Lock",
        description = "Protect Cinetra with App Lock PIN & biometrics, enable Kids Profile, or unlock the PIN-gated Private Zone in Settings > App.",
        icon = Icons.Default.Lock,
    ),
)

@Composable
fun AppTourDialog(
    onFinished: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = TOUR_STEPS[stepIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(if (palette.isDark) Color(0xF5151519) else palette.surface)
                .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(24.dp))
                .padding(22.dp)
                .testTag("app_tour_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.5.dp, palette.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = step.icon,
                    contentDescription = step.title,
                    tint = palette.accentBright,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                text = "App Tour (${stepIndex + 1}/${TOUR_STEPS.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.accentBright,
            )
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = step.description,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )

            // Progress dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TOUR_STEPS.indices.forEach { idx ->
                    Box(
                        modifier = Modifier
                            .size(width = if (idx == stepIndex) 18.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx == stepIndex) palette.accent else palette.textMuted.copy(alpha = 0.35f)
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (stepIndex > 0) {
                    OutlinedButton(
                        onClick = { stepIndex-- },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Back", color = palette.textPrimary)
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Skip", color = palette.textSecondary)
                    }
                }
                Button(
                    onClick = {
                        if (stepIndex < TOUR_STEPS.lastIndex) {
                            stepIndex++
                        } else {
                            onFinished()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("app_tour_next_button"),
                ) {
                    Text(
                        text = if (stepIndex < TOUR_STEPS.lastIndex) "Next" else "Done",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun RemoveAdsInfoDialog(
    adGateEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xFF17171B) else palette.surface,
        icon = { Icon(Icons.Default.Block, contentDescription = null, tint = palette.accentBright) },
        title = { Text("Ad Gate & Ad-Free Info", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (adGateEnabled) {
                        "Completing a brief sponsored check unlocks uninterrupted playback & downloads across Cinetra for 6 hours."
                    } else {
                        "Ad gate is currently turned off by Cinetra administrators — enjoy direct playback and downloads."
                    },
                    color = palette.textSecondary,
                )
                Text(
                    text = "Offline videos in My Downloads and Local Library always play without any ad gate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinetraColorMath.solidAccentContainer(palette),
                    contentColor = CinetraColorMath.solidAccentContent(palette),
                ),
            ) {
                Text("Got It")
            }
        },
    )
}

@Composable
fun RatingsReviewsInfoDialog(
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xFF17171B) else palette.surface,
        icon = { Icon(Icons.Default.Star, contentDescription = null, tint = palette.goldStar) },
        title = { Text("Ratings & Reviews", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "Tap any movie or TV series poster to open its details page, rate 1 to 5 stars, and share your review with your Fan Card avatar & display name. Enjoying Cinetra? Recommend us to friends using Share the App.",
                color = palette.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinetraColorMath.solidAccentContainer(palette),
                    contentColor = CinetraColorMath.solidAccentContent(palette),
                ),
            ) {
                Text("Close")
            }
        },
    )
}
