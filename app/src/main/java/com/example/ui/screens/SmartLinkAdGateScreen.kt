package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.CinetraGlassBackground
import com.cinetra.shared.ui.GlassCard
import com.example.adgate.AdGateStage
import com.example.adgate.ExternalAdGateLogic
import com.example.adgate.PendingAdGateState
import kotlinx.coroutines.delay

/**
 * Gold-on-dark external Chrome Smart Link gate screen (Bengali + English).
 * Replaces the old in-app WebView ad gate: never embeds WebView or Custom Tabs.
 */
@Composable
fun SmartLinkAdGateScreen(
    pendingState: PendingAdGateState,
    launchError: String?,
    onOpenAdInChrome: () -> Unit,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val palette = CinetraTheme.palette
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        nowMs = System.currentTimeMillis()
    }

    LaunchedEffect(pendingState.stage, pendingState.launchedAtMs) {
        nowMs = System.currentTimeMillis()
        while (
            pendingState.stage == AdGateStage.WAITING &&
            ExternalAdGateLogic.remainingWaitMs(pendingState.launchedAtMs, nowMs) > 0L
        ) {
            delay(250L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isWaiting = pendingState.stage == AdGateStage.WAITING
    val remainingSeconds = if (isWaiting) {
        ExternalAdGateLogic.remainingWaitSeconds(pendingState.launchedAtMs, nowMs)
    } else {
        ExternalAdGateLogic.REQUIRED_WAIT_SECONDS
    }
    val canContinue = ExternalAdGateLogic.canContinue(pendingState, nowMs)
    val rawProgress = if (isWaiting) {
        ExternalAdGateLogic.progressFraction(pendingState.launchedAtMs, nowMs)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(targetValue = rawProgress, label = "external_ad_progress")

    CinetraGlassBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("external_ad_gate_screen"),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.accent.copy(alpha = if (palette.isDark) 0.2f else 0.16f),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = "AD • SPONSORED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentBright,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = canContinue || !isWaiting,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.16f))
                                .border(1.dp, palette.accent.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = when {
                                    canContinue -> Icons.Default.CheckCircle
                                    isWaiting -> Icons.Default.Timer
                                    else -> Icons.Default.OpenInBrowser
                                },
                                contentDescription = null,
                                tint = palette.accentBright,
                                modifier = Modifier.size(32.dp),
                            )
                        }

                        if (!isWaiting) {
                            Text(
                                text = "বিজ্ঞাপনটি Chrome-এ খোলা হবে",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBright,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Ad will open in Chrome",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "বিজ্ঞাপনটি দেখতে Chrome খুলবে। দেখার পর Cinetra-তে ফিরে আসুন — ৬ ঘণ্টার জন্য বিজ্ঞাপনমুক্ত প্লেব্যাক ও ডাউনলোড আনলক হবে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Tap below to open the sponsored link in Chrome. After viewing for at least 10 seconds, come back to Cinetra to unlock 6 hours ad-free.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            Text(
                                text = if (canContinue) {
                                    "ধন্যবাদ! এখন চালু করতে পারেন"
                                } else {
                                    "আরও ${remainingSeconds} সেকেন্ড অপেক্ষা করুন"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentBright,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = if (canContinue) {
                                    "Ready! Tap Continue to resume"
                                } else {
                                    "Please wait ${remainingSeconds}s before continuing"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = if (canContinue) {
                                    "6-hour ad-free access is ready. Tap Continue to resume your Play or Download action."
                                } else {
                                    "Return to Cinetra after viewing the ad in Chrome. Reopening the ad resets the 10-second timer."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                            )

                            Spacer(modifier = Modifier.height(2.dp))
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = palette.accent,
                                trackColor = palette.trackBackground,
                            )
                        }

                        if (!launchError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.roseError.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.roseError.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ad_gate_error_banner"),
                            ) {
                                Text(
                                    text = launchError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }

                        if (pendingState.actionLabel.isNotBlank()) {
                            Text(
                                text = pendingState.actionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!isWaiting) {
                        Button(
                            onClick = onOpenAdInChrome,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("ad_gate_open_chrome_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Open Ad in Chrome",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ad_gate_cancel_button"),
                        ) {
                            Text(
                                text = "Cancel",
                                color = palette.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Button(
                            onClick = { if (canContinue) onContinue() },
                            enabled = canContinue,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                                disabledContainerColor = palette.glassSurface,
                                disabledContentColor = palette.textSecondary.copy(alpha = 0.55f),
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("ad_gate_continue_button"),
                        ) {
                            Text(
                                text = if (canContinue) "Continue" else "Please wait (${remainingSeconds}s)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onOpenAdInChrome,
                                border = BorderStroke(1.dp, palette.glassBorderAccent.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ad_gate_reopen_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Reopen Ad",
                                    color = palette.accentBright,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = onCancel,
                                border = BorderStroke(1.dp, palette.glassBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ad_gate_cancel_button"),
                            ) {
                                Text(
                                    text = "Cancel",
                                    color = palette.textSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
