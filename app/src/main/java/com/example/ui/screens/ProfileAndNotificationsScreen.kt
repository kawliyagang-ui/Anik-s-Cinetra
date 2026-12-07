package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.example.viewmodel.MainViewModel

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
) {
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val localVideos by viewModel.localVideos.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()

    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    val tvList = (tvState as? UiState.Success)?.data.orEmpty()

    var notificationPermissionGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionGranted = granted
    }

    fun openEntry(mediaType: String, targetId: String, title: String, posterUrl: String, rating: Double) {
        if (mediaType == "tv") {
            val tv = tvList.find { it.id == targetId } ?: TvSeries(
                id = targetId,
                tmdbId = targetId.removePrefix("tmdb_tv_").toLongOrNull(),
                title = title,
                posterUrl = posterUrl,
                rating = rating,
                published = true,
            )
            onOpenTv(tv)
        } else {
            val movie = movies.find { it.id == targetId } ?: Movie(
                id = targetId,
                tmdbId = targetId.removePrefix("tmdb_").toLongOrNull(),
                title = title,
                posterUrl = posterUrl,
                rating = rating,
                published = true,
            )
            onOpenMovie(movie)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Library & Preferences", style = MaterialTheme.typography.headlineMedium, color = CinetraColors.Chalk)
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(id = SharedR.drawable.img_cinetra_logo),
                        contentDescription = "Cinetra 3D C Logo",
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, CinetraColors.Crimson.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cinetra Cinema Pass",
                            style = MaterialTheme.typography.titleLarge,
                            color = CinetraColors.Chalk,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Favorites, watchlist, and history saved on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CinetraColors.Ash,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        StatusPill(label = "INSTANT ACCESS", color = CinetraColors.CrimsonBright)
                    }
                }
            }
        }

        item {
            val completedCount = allDownloads.count { it.isCompletedPlayable }
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("profile_my_downloads_card"),
                onClick = onOpenDownloads,
                accentBorder = true,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "My Downloads",
                            tint = CinetraColors.CrimsonBright,
                            modifier = Modifier.size(28.dp),
                        )
                        Column {
                            Text("My Downloads", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                            Text(
                                text = if (allDownloads.isEmpty()) "Download movies & episodes for offline playback"
                                else "$completedCount ready offline • ${allDownloads.size} total",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CinetraColors.Ash,
                            )
                        }
                    }
                    StatusPill(label = "OPEN", color = CinetraColors.Emerald)
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("profile_local_library_card"),
                onClick = onOpenLocalLibrary,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = "Local Video Library",
                            tint = CinetraColors.CrimsonBright,
                            modifier = Modifier.size(28.dp),
                        )
                        Column {
                            Text("Local Video Player", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                            Text(
                                text = "${localVideos.size} device videos • MP4, MKV, HEVC, AV1, WebM, AVI",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CinetraColors.Ash,
                            )
                        }
                    }
                    StatusPill(label = "VLC+EXO", color = CinetraColors.Amber)
                }
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("profile_player_settings_card"),
                onClick = onOpenPlayerSettings,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Universal Player Settings",
                            tint = CinetraColors.CrimsonBright,
                            modifier = Modifier.size(28.dp),
                        )
                        Column {
                            Text("Universal Player Settings", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                            Text(
                                text = "Engine, HW/SW decoder, 2x long-press, subtitles & audio",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CinetraColors.Ash,
                            )
                        }
                    }
                    StatusPill(label = "CONFIG", color = CinetraColors.CrimsonBright)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = CinetraColors.CrimsonBright)
                    Text("Favorites (${favorites.size})", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                }
                if (favorites.isEmpty()) {
                    EmptyStateView("No Favorites Yet", "Tap Favorite on any movie or TV series.", Icons.Default.Favorite)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(favorites, key = { it.id }) { fav ->
                            PosterCard(
                                title = fav.title,
                                posterUrl = fav.posterUrl,
                                rating = fav.rating,
                                badgeLabel = if (fav.mediaType == "tv") "TV" else null,
                                onClick = { openEntry(fav.mediaType, fav.targetId, fav.title, fav.posterUrl, fav.rating) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = CinetraColors.GoldStar)
                    Text("Watchlist (${watchlist.size})", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                }
                if (watchlist.isEmpty()) {
                    EmptyStateView("Watchlist Empty", "Save movies and shows to watch later.", Icons.Default.Bookmark)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(watchlist, key = { it.id }) { item ->
                            PosterCard(
                                title = item.title,
                                posterUrl = item.posterUrl,
                                rating = item.rating,
                                badgeLabel = if (item.mediaType == "tv") "TV" else null,
                                onClick = { openEntry(item.mediaType, item.targetId, item.title, item.posterUrl, item.rating) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = CinetraColors.Ash)
                    Text("Recently Viewed (${recentlyViewed.size})", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                }
                if (recentlyViewed.isEmpty()) {
                    EmptyStateView("No History Yet", "Titles you inspect will appear here.", Icons.Default.History)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recentlyViewed, key = { it.id }) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.posterUrl,
                                rating = entry.rating,
                                onClick = { openEntry(entry.mediaType, entry.targetId, entry.title, entry.posterUrl, entry.rating) },
                            )
                        }
                    }
                }
            }
        }

        item {
            val nMovies = notificationPrefs.notifyMovies
            val nSeries = notificationPrefs.notifySeries
            val nEpisodes = notificationPrefs.notifyEpisodes
            val nAnnouncements = notificationPrefs.notifyAnnouncements

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = CinetraColors.CrimsonBright)
                    Text("Notification Preferences", style = MaterialTheme.typography.titleLarge, color = CinetraColors.Chalk)
                }
                Spacer(modifier = Modifier.height(10.dp))
                PreferenceToggleRow("New Movies", nMovies) {
                    viewModel.updateNotificationPrefs(it, nSeries, nEpisodes, nAnnouncements)
                }
                PreferenceToggleRow("New TV Series", nSeries) {
                    viewModel.updateNotificationPrefs(nMovies, it, nEpisodes, nAnnouncements)
                }
                PreferenceToggleRow("New Episodes", nEpisodes) {
                    viewModel.updateNotificationPrefs(nMovies, nSeries, it, nAnnouncements)
                }
                PreferenceToggleRow("Announcements", nAnnouncements) {
                    viewModel.updateNotificationPrefs(nMovies, nSeries, nEpisodes, it)
                }
                if (!notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Crimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enable Device Push Alerts", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = CinetraColors.Chalk)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CinetraColors.Crimson,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    notifications: List<AppNotification>,
    onDismiss: () -> Unit,
    onSelectNotification: (AppNotification) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CinetraColors.Charcoal,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Cinetra Updates", style = MaterialTheme.typography.headlineSmall, color = CinetraColors.Chalk)
            if (notifications.isEmpty()) {
                EmptyStateView(
                    title = "You're All Caught Up",
                    subtitle = "New movie releases, series updates, and announcements will appear here.",
                    icon = Icons.Default.NotificationsActive,
                )
            } else {
                notifications.forEach { item ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectNotification(item) },
                    ) {
                        StatusPill(label = item.category.replace("_", " ").uppercase(), color = CinetraColors.Crimson)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(item.title, style = MaterialTheme.typography.titleMedium, color = CinetraColors.Chalk)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(item.message, style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
