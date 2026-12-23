package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.data.downloads.DownloadStatus
import com.example.data.downloads.DownloadedMediaEntity
import com.example.player.PlaybackProgressPolicy
import com.example.player.UniversalPlaybackItem
import com.example.ui.player.formatDurationMs
import com.example.viewmodel.MainViewModel
import java.io.File
import java.util.Locale

@Composable
fun MyDownloadsScreen(
    viewModel: MainViewModel,
    onPlayOffline: (DownloadedMediaEntity, List<DownloadedMediaEntity>) -> Unit,
    onBack: () -> Unit,
    onRequireAdGate: (() -> Unit) -> Unit = { it() },
    onOpenZipPlayback: (UniversalPlaybackItem) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val palette = CinetraTheme.palette
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val seriesHistory by viewModel.seriesWatchHistory.collectAsStateWithLifecycle()
    var showZipBrowser by remember { mutableStateOf(false) }

    val activeQueue = remember(allDownloads) {
        allDownloads.filter { it.status != DownloadStatus.COMPLETED }
    }
    val completedMovies = remember(allDownloads) {
        allDownloads.filter { it.isCompletedPlayable && it.mediaType == "movie" && File(it.localFilePath).exists() }
    }
    val completedEpisodesBySeries = remember(allDownloads) {
        allDownloads
            .filter { it.isCompletedPlayable && it.mediaType == "episode" && File(it.localFilePath).exists() }
            .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
            .groupBy { it.seriesId.orEmpty().ifBlank { it.seriesTitle ?: "Series" } }
    }

    val totalSavedBytes = remember(completedMovies, completedEpisodesBySeries) {
        completedMovies.sumOf { it.totalBytes.coerceAtLeast(0L) } +
            completedEpisodesBySeries.values.flatten().sumOf { it.totalBytes.coerceAtLeast(0L) }
    }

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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, CircleShape)
                            .testTag("downloads_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("My Downloads", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                        Text(
                            text = "${completedMovies.size + completedEpisodesBySeries.values.sumOf { it.size }} offline videos • ${formatBytes(totalSavedBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassButton(
                        onClick = { showZipBrowser = true },
                        accentGlow = false,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("downloads_browse_zip_button"),
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ZIP", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    StatusPill(label = "EXO + VLC", color = palette.accent)
                }
            }
        }

        if (activeQueue.isNotEmpty()) {
            item {
                Text("Active & Queued (${activeQueue.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            }
            items(activeQueue, key = { it.id }) { item ->
                ActiveDownloadRow(
                    item = item,
                    onPause = { viewModel.pauseDownload(item.id) },
                    onResume = { onRequireAdGate { viewModel.resumeDownload(item.id) } },
                    onRetry = { onRequireAdGate { viewModel.retryDownload(item.id) } },
                    onCancel = { viewModel.cancelDownload(item.id) },
                )
            }
        }

        if (completedMovies.isEmpty() && completedEpisodesBySeries.isEmpty() && activeQueue.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No Offline Downloads Yet",
                    subtitle = "Tap Download on any movie or episode. Verified video files saved here play offline in Cinetra Player.",
                    icon = Icons.Default.Download,
                )
            }
        }

        if (completedMovies.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = palette.accentBright)
                    Text("Offline Movies (${completedMovies.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
            }
            items(completedMovies, key = { it.id }) { movie ->
                val progressInfo = remember(movie.lastPositionMs, movie.durationMs) {
                    PlaybackProgressPolicy.computeDisplayProgress(movie.lastPositionMs, movie.durationMs)
                }
                val progressSummary = remember(movie.lastPositionMs, movie.durationMs) {
                    PlaybackProgressPolicy.formatCardProgressSummary(movie.lastPositionMs, movie.durationMs)
                }
                OfflineMediaCard(
                    title = movie.title,
                    subtitle = buildString {
                        append(formatBytes(movie.totalBytes))
                        if (movie.durationMs > 0L && !progressInfo.hasMeaningfulProgress) {
                            append(" • ${formatDurationMs(movie.durationMs)}")
                        }
                        if (progressInfo.isCompleted) {
                            append(" • Watched")
                        }
                    },
                    progressSummary = progressSummary,
                    posterUrl = movie.posterUrl,
                    progress = if (progressInfo.hasMeaningfulProgress) progressInfo.progressFraction else 0f,
                    canResume = progressInfo.hasMeaningfulProgress,
                    onPlay = { onPlayOffline(movie, listOf(movie)) },
                    onDelete = { viewModel.deleteDownload(movie.id) },
                )
            }
        }

        if (completedEpisodesBySeries.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = palette.accentBright)
                    Text("Offline TV Series", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                }
            }
            completedEpisodesBySeries.forEach { (seriesKey, epList) ->
                val seriesTitle = epList.firstOrNull()?.seriesTitle?.takeIf { it.isNotBlank() } ?: seriesKey
                val history = seriesHistory.find { it.seriesId == seriesKey }
                val resumeEpisode = history?.let { h ->
                    epList.find { it.contentId == h.lastEpisodeId || it.id == h.lastEpisodeId }
                        ?: epList.find { it.seasonNumber == h.lastSeasonNumber && it.episodeNumber == h.lastEpisodeNumber }
                }

                item(key = "series_$seriesKey") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(seriesTitle, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                                Text(
                                    text = "${epList.size} episodes saved • ${formatBytes(epList.sumOf { it.totalBytes.coerceAtLeast(0L) })}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                            if (resumeEpisode != null) {
                                val epProgress = PlaybackProgressPolicy.computeDisplayProgress(
                                    resumeEpisode.lastPositionMs,
                                    resumeEpisode.durationMs,
                                )
                                val btnPrefix = if (epProgress.hasMeaningfulProgress) "Resume" else "Play"
                                Button(
                                    onClick = { onPlayOffline(resumeEpisode, epList) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                                        contentColor = CinetraColorMath.solidAccentContent(palette),
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("$btnPrefix S${resumeEpisode.seasonNumber}E${resumeEpisode.episodeNumber}")
                                }
                            }
                        }
                    }
                }

                items(epList, key = { it.id }) { ep ->
                    val epProgressInfo = remember(ep.lastPositionMs, ep.durationMs) {
                        PlaybackProgressPolicy.computeDisplayProgress(ep.lastPositionMs, ep.durationMs)
                    }
                    val epProgressSummary = remember(ep.lastPositionMs, ep.durationMs) {
                        PlaybackProgressPolicy.formatCardProgressSummary(ep.lastPositionMs, ep.durationMs)
                    }
                    OfflineMediaCard(
                        title = "S${ep.seasonNumber ?: 1} • E${ep.episodeNumber ?: 1}: ${ep.title}",
                        subtitle = buildString {
                            append(formatBytes(ep.totalBytes))
                            if (ep.durationMs > 0L && !epProgressInfo.hasMeaningfulProgress) {
                                append(" • ${formatDurationMs(ep.durationMs)}")
                            }
                            if (epProgressInfo.isCompleted) {
                                append(" • Watched")
                            }
                        },
                        progressSummary = epProgressSummary,
                        posterUrl = ep.posterUrl,
                        progress = if (epProgressInfo.hasMeaningfulProgress) epProgressInfo.progressFraction else 0f,
                        canResume = epProgressInfo.hasMeaningfulProgress,
                        onPlay = { onPlayOffline(ep, epList) },
                        onDelete = { viewModel.deleteDownload(ep.id) },
                    )
                }
            }
        }
    }

    if (showZipBrowser) {
        ZipBrowserSheet(
            viewModel = viewModel,
            onLaunchPlayback = { item ->
                showZipBrowser = false
                onOpenZipPlayback(item)
            },
            onDismiss = { showZipBrowser = false },
        )
    }
}

@Composable
private fun ActiveDownloadRow(
    item: DownloadedMediaEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val statusColor = when (item.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.VERIFYING -> palette.emerald
        DownloadStatus.PAUSED -> palette.amber
        DownloadStatus.FAILED -> palette.roseError
        else -> palette.accentBright
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                val label = if (item.mediaType == "episode" && item.seasonNumber != null && item.episodeNumber != null) {
                    "${item.seriesTitle ?: "Series"} • S${item.seasonNumber}E${item.episodeNumber}: ${item.title}"
                } else {
                    item.title
                }
                Text(label, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${formatBytes(item.downloadedBytes)} / ${if (item.totalBytes > 0) formatBytes(item.totalBytes) else "Unknown"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            StatusPill(label = item.status, color = statusColor)
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (item.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = palette.accent,
                trackColor = palette.trackBackground,
            )
        } else if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.VERIFYING) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = palette.accent,
                trackColor = palette.trackBackground,
            )
        }
        if (!item.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = palette.roseError)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (item.status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.PROBING -> {
                    GlassButton(onClick = onPause, accentGlow = false, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Pause, contentDescription = null, tint = palette.textPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pause", color = palette.textPrimary)
                    }
                }

                DownloadStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinetraColorMath.solidAccentContainer(palette),
                            contentColor = CinetraColorMath.solidAccentContent(palette),
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Resume")
                    }
                }

                DownloadStatus.FAILED -> {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CinetraColorMath.solidAccentContainer(palette),
                            contentColor = CinetraColorMath.solidAccentContent(palette),
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
            }
            GlassButton(onClick = onCancel, accentGlow = false, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Close, contentDescription = null, tint = palette.roseError)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancel", color = palette.roseError)
            }
        }
    }
}

@Composable
private fun OfflineMediaCard(
    title: String,
    subtitle: String,
    progressSummary: String?,
    posterUrl: String,
    progress: Float,
    canResume: Boolean,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = CinetraTheme.palette
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceVariant)
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(10.dp)),
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Image(
                        painter = painterResource(id = SharedR.drawable.img_hero_fallback),
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                StatusPill(label = "READY OFFLINE", color = palette.emerald)
                Spacer(modifier = Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                if (!progressSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = progressSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.accentBright,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canResume && progress > 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = palette.accentBright,
                        trackColor = palette.trackBackground,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val playContentColor = if (palette.isDark) Color.White else palette.onAccent
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                onClick = onPlay,
                accentGlow = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("offline_play_button"),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = playContentColor)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (canResume) "Resume" else "Play", fontWeight = FontWeight.Bold, color = playContentColor)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            if (palette.isDark) listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))
                            else listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.70f))
                        )
                    )
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete download", tint = palette.roseError)
            }
        }
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}
