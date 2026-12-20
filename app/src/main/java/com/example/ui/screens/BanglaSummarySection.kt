package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.model.ProviderSettings
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.example.ai.AiLocalStore
import com.example.ai.AiProxyClient
import com.example.ai.AiResult
import kotlinx.coroutines.launch

/**
 * Compact Bangla Summary ("বাংলায় সারসংক্ষেপ") section rendered under Synopsis on details pages.
 * Keeps top player, embed UI, and server chips completely untouched.
 */
@Composable
fun BanglaSummarySection(
    mediaType: String,
    tmdbId: Int,
    title: String,
    year: String,
    genres: String,
    overview: String,
    providerSettings: ProviderSettings,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()
    val aiClient = remember(context) { AiProxyClient(AiLocalStore(context)) }
    val proxyConfigured = aiClient.isConfigured(providerSettings)
    val hasOverview = overview.isNotBlank()

    var summaryText by remember(mediaType, tmdbId, title) { mutableStateOf<String?>(null) }
    var errorMessage by remember(mediaType, tmdbId, title) { mutableStateOf<String?>(null) }
    var isLoading by remember(mediaType, tmdbId, title) { mutableStateOf(false) }

    fun loadSummary() {
        if (!hasOverview) {
            errorMessage = "No overview available to summarize."
            return
        }
        if (!proxyConfigured) {
            errorMessage = "AI unavailable (proxy not configured yet)."
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            when (val res = aiClient.generateBanglaSummary(
                mediaType = mediaType,
                tmdbId = tmdbId,
                title = title,
                year = year,
                genres = genres,
                overview = overview,
                settings = providerSettings,
            )) {
                is AiResult.Success -> summaryText = res.data
                is AiResult.Unavailable -> errorMessage = res.reason
                is AiResult.LimitReached -> errorMessage = res.message
                is AiResult.Error -> errorMessage = res.message
            }
            isLoading = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("bangla_summary_section"),
    ) {
        if (summaryText == null && !isLoading) {
            OutlinedButton(
                onClick = { loadSummary() },
                enabled = hasOverview && proxyConfigured,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("bangla_summary_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Generate Bangla summary",
                    tint = if (hasOverview && proxyConfigured) palette.accentBright else palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "বাংলায় সারসংক্ষেপ",
                    color = if (hasOverview && proxyConfigured) palette.accentBright else palette.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (!hasOverview) {
                Text(
                    text = "Bangla summary unavailable: synopsis is empty.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else if (!proxyConfigured) {
                Text(
                    text = "AI summary unavailable until proxy is configured.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (isLoading) {
            GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentBright,
                    )
                    Text(
                        text = "বাংলায় সারসংক্ষেপ তৈরি হচ্ছে...",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                    )
                }
            }
        }

        if (!errorMessage.isNullOrBlank() && !isLoading) {
            GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasOverview && proxyConfigured) {
                        TextButton(
                            onClick = { loadSummary() },
                            modifier = Modifier.height(48.dp).testTag("bangla_summary_retry"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry Bangla summary",
                                tint = palette.accentBright,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", color = palette.accentBright)
                        }
                    }
                }
            }
        }

        if (!summaryText.isNullOrBlank()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                accentBorder = true,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = palette.accentBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "বাংলায় সারসংক্ষেপ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.accentBright,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = summaryText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}
