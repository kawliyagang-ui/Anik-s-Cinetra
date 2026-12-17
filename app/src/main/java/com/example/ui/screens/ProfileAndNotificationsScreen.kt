package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.example.ui.security.PinDialogMode
import com.example.ui.security.PinSetupVerifyDialog
import com.example.ui.security.canUseDeviceBiometric
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PinActionResult
import java.util.Locale
import kotlinx.coroutines.launch

private enum class SettingsPinDialogKind {
    NONE,
    KIDS_CREATE_AND_ENABLE,
    KIDS_VERIFY_EXIT,
    KIDS_CHANGE_PIN,
    KIDS_REMOVE_PIN,
    ADULT_CREATE_PIN,
    ADULT_VERIFY_TOGGLE_OFF,
    ADULT_VERIFY_TOGGLE_ON,
    APP_LOCK_CREATE,
    APP_LOCK_VERIFY_DISABLE,
}

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    isCheckingForUpdates: Boolean = false,
    onOpenHomeLayoutCustomize: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val palette = CinetraTheme.palette

    val themeState by viewModel.themeState.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by viewModel.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()
    val followedSeries by viewModel.followedSeries.collectAsStateWithLifecycle()

    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    var showClearSearchHistoryConfirm by remember { mutableStateOf(false) }
    var activePinDialog by remember { mutableStateOf(SettingsPinDialogKind.NONE) }
    var appLockRecoveryCodeReveal by remember { mutableStateOf<String?>(null) }
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val localVideos by viewModel.localVideos.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()

    val movies = (moviesState as? UiState.Success)?.data.orEmpty()
    val tvList = (tvState as? UiState.Success)?.data.orEmpty()
    val safeMovieMap = remember(movies, securityState) {
        viewModel.filterMoviesForSafety(movies).associateBy { it.id }
    }
    val allMovieMap = remember(movies) { movies.associateBy { it.id } }
    val safeTvMap = remember(tvList, securityState) {
        viewModel.filterTvForSafety(tvList).associateBy { it.id }
    }
    val allTvMap = remember(tvList) { tvList.associateBy { it.id } }
    val safeFavorites = remember(favorites, safeMovieMap, allMovieMap, safeTvMap, allTvMap, securityState) {
        favorites.filter { entry ->
            if (entry.mediaType == "tv") {
                allTvMap[entry.targetId] == null || safeTvMap[entry.targetId] != null
            } else {
                allMovieMap[entry.targetId] == null || safeMovieMap[entry.targetId] != null
            }
        }
    }
    val safeWatchlist = remember(watchlist, safeMovieMap, allMovieMap, safeTvMap, allTvMap, securityState) {
        watchlist.filter { entry ->
            if (entry.mediaType == "tv") {
                allTvMap[entry.targetId] == null || safeTvMap[entry.targetId] != null
            } else {
                allMovieMap[entry.targetId] == null || safeMovieMap[entry.targetId] != null
            }
        }
    }
    val safeHistory = remember(recentlyViewed, safeMovieMap, allMovieMap, safeTvMap, allTvMap, securityState) {
        recentlyViewed.filter { entry ->
            if (entry.mediaType == "tv") {
                allTvMap[entry.targetId] == null || safeTvMap[entry.targetId] != null
            } else {
                allMovieMap[entry.targetId] == null || safeMovieMap[entry.targetId] != null
            }
        }
    }

    var notificationPermissionGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermissionGranted = granted
    }

    // App Version Info
    val (versionName, buildNumber) = remember(context) {
        runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "1.0.0"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            vName to vCode
        }.getOrDefault("1.0.0" to 1L)
    }
    val versionString = "v$versionName (Build $buildNumber)"

    // Format downloads summary
    val completedDownloads = allDownloads.filter { it.isCompletedPlayable }
    val totalDownloadedBytes = completedDownloads.sumOf { it.downloadedBytes }
    val storageSummary = remember(totalDownloadedBytes, completedDownloads.size) {
        val mb = totalDownloadedBytes.toDouble() / (1024 * 1024)
        val sizeStr = if (mb < 1024) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        }
        if (completedDownloads.isEmpty()) {
            "0 downloads • 0 MB used"
        } else {
            "${completedDownloads.size} ready offline • $sizeStr used"
        }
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

    fun launchExternalUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            val safeUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
            context.startActivity(intent)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Page Title
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.testTag("settings_screen_title"),
            )
        }

        // Group 1: Top Brand Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_brand_card"),
                accentBorder = true,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(id = SharedR.drawable.img_cinetra_logo),
                        contentDescription = "Cinetra 3D C Logo",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Cinetra",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            StatusPill(label = "HD", color = palette.accent)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Watch movies & series in HD",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = versionString,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accentBright,
                        )
                    }
                }
            }
        }

        // Fan Card Profile + Cinetra Google Cloud Sync
        item {
            SettingsSectionHeader(title = "Fan Card & Cloud Sync")
            SettingsFanAndSyncSection(
                viewModel = viewModel,
                watchlistCount = watchlist.size,
                historyCount = recentlyViewed.size,
                followedCount = followedSeries.size,
            )
        }

        // Parental Controls, Kids Profile, 18+ Restriction & App Lock
        item {
            SettingsSectionHeader(title = "Parental & Security")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Kids Profile
                GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = securityState.kidsProfileEnabled) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.ChildCare, contentDescription = null, tint = palette.accentBright)
                            }
                            Column {
                                Text("Kids Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                Text(
                                    text = if (securityState.kidsProfileEnabled) "Active — Family, Animation & Kids titles only (PIN locked)" else "Show only family, animation & kids titles",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = securityState.kidsProfileEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (securityState.hasKidsPin) {
                                        scope.launch { viewModel.enableKidsProfile(null) }
                                    } else {
                                        activePinDialog = SettingsPinDialogKind.KIDS_CREATE_AND_ENABLE
                                    }
                                } else {
                                    if (securityState.hasKidsPin) {
                                        activePinDialog = SettingsPinDialogKind.KIDS_VERIFY_EXIT
                                    } else {
                                        scope.launch { viewModel.exitKidsProfileWithPin("") }
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                            modifier = Modifier.testTag("settings_kids_profile_toggle"),
                        )
                    }
                    if (securityState.hasKidsPin) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activePinDialog = SettingsPinDialogKind.KIDS_CHANGE_PIN },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("Change PIN", color = palette.textPrimary)
                            }
                            if (!securityState.kidsProfileEnabled) {
                                OutlinedButton(
                                    onClick = { activePinDialog = SettingsPinDialogKind.KIDS_REMOVE_PIN },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text("Remove PIN", color = palette.roseError)
                                }
                            }
                        }
                    }
                }

                // 18+ Restriction Mode
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.NoAdultContent, contentDescription = null, tint = palette.accentBright)
                            }
                            Column {
                                Text("18+ Restriction Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                Text(
                                    text = if (securityState.restrictAdultEnabled) "Adult titles hidden across Home, Search & Similar" else "Adult titles visible & badged 18+",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = securityState.restrictAdultEnabled,
                            onCheckedChange = { wantRestricted ->
                                if (securityState.hasAdultRestrictionPin) {
                                    activePinDialog = if (wantRestricted) {
                                        SettingsPinDialogKind.ADULT_VERIFY_TOGGLE_ON
                                    } else {
                                        SettingsPinDialogKind.ADULT_VERIFY_TOGGLE_OFF
                                    }
                                } else {
                                    scope.launch { viewModel.setAdultRestrictionWithPin(null, wantRestricted) }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                            modifier = Modifier.testTag("settings_adult_restrict_toggle"),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { activePinDialog = SettingsPinDialogKind.ADULT_CREATE_PIN },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_adult_pin_button"),
                    ) {
                        Text(
                            text = if (securityState.hasAdultRestrictionPin) "Update 18+ PIN" else "Set 4-Digit 18+ PIN Lock",
                            color = palette.accentBright,
                        )
                    }
                }

                // App Lock (PIN + Biometric)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = palette.accentBright)
                            }
                            Column {
                                Text("App Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                Text(
                                    text = if (securityState.appLockEnabled) "Enabled — locks on open & after 1 min away" else "Protect Cinetra with a 4-digit PIN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = securityState.appLockEnabled,
                            onCheckedChange = { wantLock ->
                                activePinDialog = if (wantLock) {
                                    SettingsPinDialogKind.APP_LOCK_CREATE
                                } else {
                                    SettingsPinDialogKind.APP_LOCK_VERIFY_DISABLE
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                            modifier = Modifier.testTag("settings_app_lock_toggle"),
                        )
                    }
                    if (securityState.appLockEnabled && canUseDeviceBiometric(context)) {
                        Spacer(modifier = Modifier.height(6.dp))
                        SettingsInlineToggle(
                            label = "Biometric Unlock",
                            description = "Use fingerprint or face unlock on lock screen",
                            checked = securityState.appLockBiometricEnabled,
                            onCheckedChange = { viewModel.setBiometricUnlockEnabled(it) },
                            testTag = "settings_app_lock_biometric_toggle",
                        )
                    }
                }
            }
        }

        // Section 2: APPEARANCE
        item {
            SettingsSectionHeader(title = "Appearance")
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_appearance_theme_card"),
                onClick = onOpenAppearanceSettings,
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Appearance & Theme",
                                tint = palette.accentBright,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Appearance & Theme",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${themeState.themeMode.label} • ${themeState.activePresetName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .border(1.5.dp, palette.textPrimary.copy(alpha = 0.3f), CircleShape),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_layout_card"),
                onClick = onOpenHomeLayoutCustomize,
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewCarousel,
                                contentDescription = "Customize Home Layout",
                                tint = palette.accentBright,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Customize Home Layout",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            val visibleCount = (homeLayout.sectionOrder.size - homeLayout.hiddenSections.size).coerceAtLeast(0)
                            Text(
                                text = "Poster size ${homeLayout.posterSize.label} • $visibleCount visible sections",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Section 3: PLAYBACK
        item {
            SettingsSectionHeader(title = "Playback")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Universal Player Settings
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_universal_player_card"),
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Universal Player Settings",
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Universal Player Settings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "Engine, HW/SW decoder, subtitles & audio",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Local Video Player
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_local_player_card"),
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = "Local Video Player",
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Local Video Player",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "${localVideos.size} device videos • MKV, MP4, AVI, WebM",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        StatusPill(label = "EXO", color = palette.amber)
                    }
                }

                // Autoplay Next Episode Toggle
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Autoplay Next Episode",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "Seamlessly play next episode when current ends",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = playerSettings.autoplayNext,
                            onCheckedChange = { viewModel.updateAutoplayNext(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onAccent,
                                checkedTrackColor = palette.accent,
                            ),
                            modifier = Modifier.testTag("settings_autoplay_toggle"),
                        )
                    }
                }
            }
        }

        // Section 4: DOWNLOADS
        item {
            SettingsSectionHeader(title = "Downloads")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // My Downloads
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_my_downloads_card"),
                    onClick = onOpenDownloads,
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "My Downloads",
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "My Downloads",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = storageSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        StatusPill(label = "OPEN", color = palette.emerald)
                    }
                }

                // Wi-Fi Only Downloads Toggle
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Wifi,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Wi-Fi Only Downloads",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "Save cellular data by downloading only on Wi-Fi",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        Switch(
                            checked = wifiOnlyDownloads,
                            onCheckedChange = { viewModel.setWifiOnlyDownloads(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onAccent,
                                checkedTrackColor = palette.accent,
                            ),
                            modifier = Modifier.testTag("settings_wifi_only_toggle"),
                        )
                    }
                }
            }
        }

        // Section 5: SAVED LIBRARY & HISTORY (Preserves all favorites, watchlist, and history)
        item {
            SettingsSectionHeader(title = "Saved Library & History")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Followed TV Series
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = palette.accentBright)
                        Text(
                            text = "Followed Series (${followedSeries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }
                    if (followedSeries.isEmpty()) {
                        EmptyStateView("Not Following Any Series", "Tap Follow on a TV series page for new episode alerts.", Icons.Default.NotificationsActive)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(followedSeries, key = { it.seriesKey }) { rec ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    PosterCard(
                                        title = rec.title,
                                        posterUrl = rec.posterUrl,
                                        rating = 0.0,
                                        badgeLabel = if (rec.lastKnownEpisode > 0) "S${rec.lastKnownSeason}E${rec.lastKnownEpisode}" else "FOLLOW",
                                        onClick = { openEntry("tv", rec.firestoreId.ifBlank { "tmdb_tv_${rec.tmdbId}" }, rec.title, rec.posterUrl, 0.0) },
                                    )
                                    TextButton(
                                        onClick = { viewModel.unfollowSeries(rec) },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Text("Unfollow", color = palette.roseError)
                                    }
                                }
                            }
                        }
                    }
                }

                // Favorites
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = palette.accentBright)
                        Text(
                            text = "Favorites (${safeFavorites.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }
                    if (safeFavorites.isEmpty()) {
                        EmptyStateView("No Favorites Yet", "Tap Favorite on any movie or TV series.", Icons.Default.Favorite)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(safeFavorites, key = { it.id }) { fav ->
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

                // Watchlist
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = palette.goldStar)
                        Text(
                            text = "Watchlist (${safeWatchlist.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }
                    if (safeWatchlist.isEmpty()) {
                        EmptyStateView("Watchlist Empty", "Save movies and shows to watch later.", Icons.Default.Bookmark)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(safeWatchlist, key = { it.id }) { item ->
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

                // Recently Viewed
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = palette.textSecondary)
                        Text(
                            text = "Recently Viewed (${safeHistory.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }
                    if (safeHistory.isEmpty()) {
                        EmptyStateView("No History Yet", "Titles you inspect will appear here.", Icons.Default.History)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(safeHistory, key = { it.id }) { entry ->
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

                // Clear Search History (On-device only)
                if (showClearSearchHistoryConfirm) {
                    AlertDialog(
                        onDismissRequest = { showClearSearchHistoryConfirm = false },
                        containerColor = Color(0xFF1A0D12),
                        title = { Text("Clear search history?", color = palette.textPrimary) },
                        text = {
                            Text(
                                "Remove all ${searchHistory.size} saved searches from this device. Search history is stored locally and never uploaded.",
                                color = palette.textSecondary,
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showClearSearchHistoryConfirm = false
                                    viewModel.clearSearchHistory()
                                },
                                modifier = Modifier.testTag("settings_confirm_clear_search_history_btn"),
                            ) {
                                Text("Clear All", color = palette.accentBright, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearSearchHistoryConfirm = false }) {
                                Text("Cancel", color = palette.textSecondary)
                            }
                        },
                    )
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Clear search history",
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Search History",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = if (searchHistory.isEmpty()) {
                                        "No saved searches • on-device only"
                                    } else {
                                        "${searchHistory.size} saved locally • never uploaded"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        if (searchHistory.isNotEmpty()) {
                            GlassButton(
                                onClick = { showClearSearchHistoryConfirm = true },
                                accentGlow = false,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_clear_search_history_btn"),
                            ) {
                                Text("Clear", fontWeight = FontWeight.SemiBold, color = palette.accentBright)
                            }
                        }
                    }
                }
            }
        }

        // Section 6: NOTIFICATIONS
        item {
            SettingsSectionHeader(title = "Notifications")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = palette.accentBright)
                        Text(
                            text = "Alerts & Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // New Release Alerts Toggle (periodic on-device check + FCM push topic when available)
                    SettingsInlineToggle(
                        label = "New Release Alerts",
                        description = "Checks Latest Releases every ~6 hours in the background & supports push alerts",
                        checked = notificationPrefs.notifyNewReleaseAlerts,
                        onCheckedChange = { viewModel.updateNewReleaseAlerts(it) },
                        testTag = "toggle_new_release_alerts",
                    )

                    // New Releases Toggle
                    SettingsInlineToggle(
                        label = "New Releases",
                        description = "Get notified about latest movie releases and series",
                        checked = notificationPrefs.notifyMovies || notificationPrefs.notifySeries,
                        onCheckedChange = { viewModel.updateNewReleasesNotification(it) },
                        testTag = "toggle_new_releases_notification",
                    )

                    // Download Complete Toggle
                    SettingsInlineToggle(
                        label = "Download Complete",
                        description = "Alert when background file downloads finish",
                        checked = notificationPrefs.notifyDownloadComplete,
                        onCheckedChange = { viewModel.updateDownloadCompleteNotification(it) },
                        testTag = "toggle_download_complete_notification",
                    )

                    if (!notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                        Spacer(modifier = Modifier.height(8.dp))
                        GlassButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            accentGlow = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_grant_notification_permission_btn"),
                        ) {
                            Text("Enable Device Push Alerts", fontWeight = FontWeight.SemiBold, color = ctaColor)
                        }
                    }
                }
            }
        }

        // Section 7: ABOUT & COMMUNITY
        item {
            SettingsSectionHeader(title = "About & Community")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Visit Website (Prominent top row)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Visit Website",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "cinetra.site — new movies & series every day",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                        GlassButton(
                            onClick = { launchExternalUrl("https://www.cinetra.site/") },
                            accentGlow = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("settings_visit_website_btn"),
                        ) {
                            Text("Visit", fontWeight = FontWeight.SemiBold, color = ctaColor)
                        }
                    }
                }

                // Facebook Page (Shown only if configured in AppSettings)
                if (appSettings.facebookPageUrl.isNotBlank()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = null,
                                        tint = palette.accentBright,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Facebook Page",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                    )
                                    Text(
                                        text = "Follow our official page for updates",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                            val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                            GlassButton(
                                onClick = { launchExternalUrl(appSettings.facebookPageUrl) },
                                accentGlow = true,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.testTag("settings_facebook_page_btn"),
                            ) {
                                Text("Follow", fontWeight = FontWeight.SemiBold, color = ctaColor)
                            }
                        }
                    }
                }

                // Facebook Group (Shown only if configured in AppSettings)
                if (appSettings.facebookGroupUrl.isNotBlank()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = null,
                                        tint = palette.accentBright,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Facebook Group",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                    )
                                    Text(
                                        text = "Join fellow movie & series fans",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                            val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                            GlassButton(
                                onClick = { launchExternalUrl(appSettings.facebookGroupUrl) },
                                accentGlow = true,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.testTag("settings_facebook_group_btn"),
                            ) {
                                Text("Join Now", fontWeight = FontWeight.SemiBold, color = ctaColor)
                            }
                        }
                    }
                }

                // Telegram Channel (Always present, defaults to https://t.me/cinetraup)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Telegram Channel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "@cinetraup",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                        GlassButton(
                            onClick = {
                                val url = appSettings.telegramUrl.ifBlank { "https://t.me/cinetraup" }
                                launchExternalUrl(url)
                            },
                            accentGlow = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("settings_telegram_channel_btn"),
                        ) {
                            Text("Join", fontWeight = FontWeight.SemiBold, color = ctaColor)
                        }
                    }
                }

                // Legal Documents
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Privacy Policy
                        SettingsLegalLinkRow(
                            title = "Privacy Policy",
                            icon = Icons.Default.Lock,
                            onClick = onOpenPrivacyPolicy,
                            testTag = "settings_privacy_policy_btn",
                        )

                        // Terms & Conditions
                        SettingsLegalLinkRow(
                            title = "Terms & Conditions",
                            icon = Icons.Default.Gavel,
                            onClick = onOpenTerms,
                            testTag = "settings_terms_btn",
                        )

                        // Security
                        SettingsLegalLinkRow(
                            title = "Security",
                            icon = Icons.Default.Shield,
                            onClick = onOpenSecurity,
                            testTag = "settings_security_btn",
                        )
                    }
                }

                // Check for Updates Row
                GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdate,
                                    contentDescription = "Check for updates",
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "App Updates",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = if (isCheckingForUpdates) "Checking GitHub Releases..." else "Current: $versionString",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                        GlassButton(
                            onClick = { if (!isCheckingForUpdates) onCheckForUpdates() },
                            accentGlow = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_check_updates_btn"),
                        ) {
                            if (isCheckingForUpdates) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ctaColor,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Checking", fontWeight = FontWeight.SemiBold, color = ctaColor)
                            } else {
                                Text("Check", fontWeight = FontWeight.SemiBold, color = ctaColor)
                            }
                        }
                    }
                }

                // About Cinetra Row
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = palette.accentBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "About Cinetra",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = versionString,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        StatusPill(label = "OFFICIAL", color = palette.accent)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    when (activePinDialog) {
        SettingsPinDialogKind.KIDS_CREATE_AND_ENABLE -> {
            PinSetupVerifyDialog(
                title = "Create Kids Profile PIN",
                subtitle = "Set a 4-digit PIN required to exit Kids Profile",
                mode = PinDialogMode.CREATE,
                onConfirmCreate = { pin -> viewModel.enableKidsProfile(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.KIDS_VERIFY_EXIT -> {
            PinSetupVerifyDialog(
                title = "Exit Kids Profile",
                subtitle = "Enter your 4-digit Kids Profile PIN",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.kidsPinAttempts,
                showRecoveryResetHint = true,
                onEmergencyReset = { viewModel.emergencyResetLocksSafely() },
                onConfirmVerify = { pin -> viewModel.exitKidsProfileWithPin(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.KIDS_CHANGE_PIN -> {
            PinSetupVerifyDialog(
                title = "Change Kids PIN",
                subtitle = "Enter current 4-digit Kids PIN",
                mode = PinDialogMode.CHANGE,
                attemptState = securityState.kidsPinAttempts,
                onConfirmChange = { oldPin, newPin -> viewModel.changeKidsPin(oldPin, newPin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.KIDS_REMOVE_PIN -> {
            PinSetupVerifyDialog(
                title = "Remove Kids PIN",
                subtitle = "Verify current 4-digit Kids PIN to remove",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.kidsPinAttempts,
                onConfirmVerify = { pin -> viewModel.removeKidsPin(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.ADULT_CREATE_PIN -> {
            PinSetupVerifyDialog(
                title = "Set 18+ Restriction PIN",
                subtitle = "Enter a 4-digit PIN to protect 18+ content mode",
                mode = PinDialogMode.CREATE,
                onConfirmCreate = { pin -> viewModel.setupAdultRestrictionPin(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.ADULT_VERIFY_TOGGLE_OFF -> {
            PinSetupVerifyDialog(
                title = "Show 18+ Titles",
                subtitle = "Enter 4-digit 18+ restriction PIN",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.adultPinAttempts,
                showRecoveryResetHint = true,
                onEmergencyReset = { viewModel.emergencyResetLocksSafely() },
                onConfirmVerify = { pin -> viewModel.setAdultRestrictionWithPin(pin, false) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.ADULT_VERIFY_TOGGLE_ON -> {
            PinSetupVerifyDialog(
                title = "Enable 18+ Restriction",
                subtitle = "Enter 4-digit 18+ restriction PIN",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.adultPinAttempts,
                onConfirmVerify = { pin -> viewModel.setAdultRestrictionWithPin(pin, true) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.APP_LOCK_CREATE -> {
            PinSetupVerifyDialog(
                title = "Enable App Lock",
                subtitle = "Choose a 4-digit App Lock PIN",
                mode = PinDialogMode.CREATE,
                onConfirmCreate = { pin ->
                    val res = viewModel.setupAppLock(pin)
                    res.fold(
                        onSuccess = { recoveryCode ->
                            appLockRecoveryCodeReveal = recoveryCode
                            PinActionResult.Success
                        },
                        onFailure = { err ->
                            PinActionResult.Failed(err.message ?: "Unable to set App Lock PIN.")
                        },
                    )
                },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.APP_LOCK_VERIFY_DISABLE -> {
            PinSetupVerifyDialog(
                title = "Disable App Lock",
                subtitle = "Enter your 4-digit App Lock PIN",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.appLockAttempts,
                showRecoveryResetHint = true,
                onEmergencyReset = { viewModel.emergencyResetLocksSafely() },
                onConfirmVerify = { pin -> viewModel.disableAppLockWithPin(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.NONE -> Unit
    }

    appLockRecoveryCodeReveal?.let { recoveryCode ->
        AlertDialog(
            onDismissRequest = { appLockRecoveryCodeReveal = null },
            containerColor = Color(0xFF171216),
            title = { Text("Save Recovery Code", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Keep this 8-character recovery code safe in case you forget your App Lock PIN:",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = recoveryCode,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = palette.accentBright,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(recoveryCode))
                        viewModel.showMessage("Recovery code copied")
                        appLockRecoveryCodeReveal = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                ) {
                    Text("Copy & Done")
                }
            },
        )
    }
}

/**
 * Backward-compatible alias for existing code calling ProfileScreen.
 */
@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
) {
    SettingsScreen(
        viewModel = viewModel,
        onOpenMovie = onOpenMovie,
        onOpenTv = onOpenTv,
        onOpenDownloads = onOpenDownloads,
        onOpenLocalLibrary = onOpenLocalLibrary,
        onOpenPlayerSettings = onOpenPlayerSettings,
        onOpenAppearanceSettings = onOpenAppearanceSettings,
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    val palette = CinetraTheme.palette
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = palette.accentBright,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsInlineToggle(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun SettingsLegalLinkRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accentBright,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(16.dp),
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
    val palette = CinetraTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xF2140A10) else palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Cinetra Updates", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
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
                        StatusPill(label = item.category.replace("_", " ").uppercase(), color = palette.accent)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(item.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(item.message, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
