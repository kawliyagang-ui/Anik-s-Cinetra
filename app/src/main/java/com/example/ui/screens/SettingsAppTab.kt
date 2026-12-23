package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.FollowedSeriesRecord
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.UserMediaEntry
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.example.data.AppUiPreferencesState
import com.example.data.HomeLayoutPreferences
import com.example.data.NotificationPreferences
import com.example.security.ContentSafetyFilter
import com.example.security.SecurityPreferencesState
import com.example.theme.AppThemeState
import com.example.ui.security.canUseDeviceBiometric
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoilApi::class)
@Composable
fun SettingsAppTabContent(
    versionString: String,
    themeState: AppThemeState,
    homeLayout: HomeLayoutPreferences,
    appUiPrefs: AppUiPreferencesState,
    appSettings: AppSettings,
    securityState: SecurityPreferencesState,
    notificationPrefs: NotificationPreferences,
    notificationPermissionGranted: Boolean,
    followedSeries: List<FollowedSeriesRecord>,
    safeFavorites: List<UserMediaEntry>,
    safeWatchlist: List<UserMediaEntry>,
    safeHistory: List<RecentlyViewedEntry>,
    searchHistoryCount: Int,
    isCheckingForUpdates: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenHomeLayoutCustomize: () -> Unit,
    onOpenDetailsLayoutCustomize: () -> Unit,
    onToggleCompactChips: (Boolean) -> Unit,
    onToggleTapSound: (Boolean) -> Unit = {},
    onToggleAppLock: (Boolean) -> Unit,
    onToggleBiometricUnlock: (Boolean) -> Unit,
    onToggleKidsProfile: (Boolean) -> Unit,
    onKidsChangePin: () -> Unit,
    onKidsRemovePin: () -> Unit,
    onToggleAdultRestriction: (Boolean) -> Unit,
    onAdultSetupPin: () -> Unit,
    onToggleShowPrivateZone: (Boolean) -> Unit,
    onToggleLockPrivateZoneWithPin: (Boolean) -> Unit,
    onPrivateZoneSetupOrChangePin: () -> Unit,
    onPrivateZoneRemovePin: () -> Unit,
    onOpenPrivateZone: () -> Unit,
    onToggleNewReleaseAlerts: (Boolean) -> Unit,
    onToggleNewReleasesNotif: (Boolean) -> Unit,
    onToggleDownloadCompleteNotif: (Boolean) -> Unit,
    onUnfollowSeries: (FollowedSeriesRecord) -> Unit,
    onOpenEntry: (mediaType: String, targetId: String, title: String, posterUrl: String, rating: Double) -> Unit,
    onClearWatchHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onOpenAppTour: () -> Unit,
    onReplayPlayerTour: () -> Unit = {},
    onCheckForUpdates: () -> Unit,
    onOpenWebsite: (String) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenSecurity: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showRemoveAdsDialog by remember { mutableStateOf(false) }
    var showRatingsDialog by remember { mutableStateOf(false) }
    var showClearWatchConfirm by remember { mutableStateOf(false) }
    var showClearSearchConfirm by remember { mutableStateOf(false) }
    var isClearingCache by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("settings_app_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Remove Ads / Ad Gate Info
        AppSettingsRowCard(
            title = "Remove Ads",
            subtitle = if (appSettings.adGateEnabled) {
                "Sponsored check unlocks 6h uninterrupted streaming & downloads"
            } else {
                "Ad gate is currently turned off"
            },
            icon = Icons.Default.Block,
            trailing = { StatusPill(label = "INFO", color = palette.accent) },
            onClick = { showRemoveAdsDialog = true },
            testTag = "settings_remove_ads_card",
        )

        // 2. Appearance & Layout
        AppSectionTitle("Appearance & Layout")
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("settings_appearance_theme_card"),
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
                    AppIconCircle(Icons.Default.Palette, "Appearance & Theme")
                    Column {
                        Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text("${themeState.themeMode.label} • ${themeState.activePresetName}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .border(1.5.dp, palette.textPrimary.copy(alpha = 0.3f), CircleShape),
                    )
                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }

        val visibleHomeCount = (homeLayout.sectionOrder.size - homeLayout.hiddenSections.size).coerceAtLeast(0)
        AppSettingsRowCard(
            title = "Customize Home Layout",
            subtitle = "Poster size ${homeLayout.posterSize.label} • $visibleHomeCount visible sections",
            icon = Icons.Default.ViewCarousel,
            onClick = onOpenHomeLayoutCustomize,
            testTag = "settings_home_layout_card",
        )

        val visibleDetailsCount = appUiPrefs.detailsLayout.orderedVisibleKeys().size
        AppSettingsRowCard(
            title = "Details Page Layout",
            subtitle = "Poster ${appUiPrefs.detailsLayout.posterSize.label} • TV default ${appUiPrefs.detailsLayout.defaultTvFirstTab.label} • $visibleDetailsCount blocks",
            icon = Icons.Default.Tune,
            onClick = onOpenDetailsLayoutCustomize,
            testTag = "settings_details_layout_card",
        )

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
                    AppIconCircle(Icons.Default.AutoAwesome, "Compact Chips")
                    Column {
                        Text("Compact Chips", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text("Use tighter pill chips across Home, Search & Settings", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Switch(
                    checked = appUiPrefs.compactChipsEnabled,
                    onCheckedChange = onToggleCompactChips,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_compact_chips_toggle"),
                )
            }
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
                    AppIconCircle(
                        if (appUiPrefs.tapSoundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        "Tap sound",
                    )
                    Column {
                        Text(
                            "Tap sound",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            "Soft chime on taps (respects silent & vibrate mode)",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                Switch(
                    checked = appUiPrefs.tapSoundEnabled,
                    onCheckedChange = onToggleTapSound,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_tap_sound_toggle"),
                )
            }
        }

        // 3. Lock & Kids + Private Zone
        AppSectionTitle("Lock, Kids & Private Zone")
        // App Lock
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    AppIconCircle(Icons.Default.Lock, "App Lock")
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
                    onCheckedChange = onToggleAppLock,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_app_lock_toggle"),
                )
            }
            if (securityState.appLockEnabled && canUseDeviceBiometric(context)) {
                Spacer(modifier = Modifier.height(6.dp))
                AppInlineSwitch(
                    label = "Biometric Unlock",
                    description = "Use fingerprint or face unlock on lock screen",
                    checked = securityState.appLockBiometricEnabled,
                    onCheckedChange = onToggleBiometricUnlock,
                    testTag = "settings_app_lock_biometric_toggle",
                )
            }
        }

        // Kids Profile
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = securityState.kidsProfileEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    AppIconCircle(Icons.Default.ChildCare, "Kids Profile")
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
                    onCheckedChange = onToggleKidsProfile,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_kids_profile_toggle"),
                )
            }
            if (securityState.hasKidsPin) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onKidsChangePin, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Change PIN", color = palette.textPrimary)
                    }
                    if (!securityState.kidsProfileEnabled) {
                        OutlinedButton(onClick = onKidsRemovePin, modifier = Modifier.weight(1f).height(48.dp)) {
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    AppIconCircle(Icons.Default.NoAdultContent, "18+ Restriction Mode")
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
                    onCheckedChange = onToggleAdultRestriction,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_adult_restrict_toggle"),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onAdultSetupPin,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_adult_pin_button"),
            ) {
                Text(
                    text = if (securityState.hasAdultRestrictionPin) "Update 18+ PIN" else "Set 4-Digit 18+ PIN Lock",
                    color = palette.accentBright,
                )
            }
        }

        // Private Zone (PIN-gated dedicated area, hidden when Kids Profile is active)
        val privateZoneOpenable = ContentSafetyFilter.isPrivateZoneAvailable(
            showPrivateZone = securityState.showPrivateZone,
            kidsProfileEnabled = securityState.kidsProfileEnabled,
        )
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = privateZoneOpenable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    AppIconCircle(Icons.Default.VisibilityOff, "Private Zone")
                    Column {
                        Text("Show Private Zone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text(
                            text = if (securityState.kidsProfileEnabled) {
                                "Unavailable while Kids Profile is active"
                            } else if (securityState.showPrivateZone) {
                                "Separate 18+ Private Zone entry shown on Home"
                            } else {
                                "Hidden from Home, Genres & main catalog"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                Switch(
                    checked = securityState.showPrivateZone && !securityState.kidsProfileEnabled,
                    enabled = !securityState.kidsProfileEnabled,
                    onCheckedChange = onToggleShowPrivateZone,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("settings_private_zone_toggle"),
                )
            }
            if (privateZoneOpenable) {
                Spacer(modifier = Modifier.height(8.dp))
                AppInlineSwitch(
                    label = "Lock Private Zone with PIN",
                    description = if (securityState.hasPrivateZonePin) "Require 4-digit PIN before opening Private Zone" else "Set a 4-digit PIN to protect Private Zone",
                    checked = securityState.lockPrivateZoneWithPin && securityState.hasPrivateZonePin,
                    onCheckedChange = onToggleLockPrivateZoneWithPin,
                    testTag = "settings_private_zone_pin_lock_toggle",
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenPrivateZone,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("settings_open_private_zone_btn"),
                    ) {
                        Text("Open Zone", color = palette.accentBright, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onPrivateZoneSetupOrChangePin,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("settings_private_zone_pin_btn"),
                    ) {
                        Text(
                            text = if (securityState.hasPrivateZonePin) "Change PIN" else "Set PIN",
                            color = palette.textPrimary,
                        )
                    }
                }
                if (securityState.hasPrivateZonePin) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onPrivateZoneRemovePin,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Remove Private Zone PIN", color = palette.roseError)
                    }
                }
            }
        }

        // 4. Notifications
        AppSectionTitle("Notifications")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = palette.accentBright)
                    Text("Alerts & Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(4.dp))
                AppInlineSwitch(
                    label = "New Release Alerts",
                    description = "Checks Latest Releases every ~6 hours in the background & supports push alerts",
                    checked = notificationPrefs.notifyNewReleaseAlerts,
                    onCheckedChange = onToggleNewReleaseAlerts,
                    testTag = "toggle_new_release_alerts",
                )
                AppInlineSwitch(
                    label = "New Releases",
                    description = "Get notified about latest movie releases and series",
                    checked = notificationPrefs.notifyMovies || notificationPrefs.notifySeries,
                    onCheckedChange = onToggleNewReleasesNotif,
                    testTag = "toggle_new_releases_notification",
                )
                AppInlineSwitch(
                    label = "Download Complete",
                    description = "Alert when background file downloads finish",
                    checked = notificationPrefs.notifyDownloadComplete,
                    onCheckedChange = onToggleDownloadCompleteNotif,
                    testTag = "toggle_download_complete_notification",
                )
                if (!notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                    Spacer(modifier = Modifier.height(8.dp))
                    GlassButton(
                        onClick = onRequestNotificationPermission,
                        accentGlow = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("settings_grant_notification_permission_btn"),
                    ) {
                        Text("Enable Device Push Alerts", fontWeight = FontWeight.SemiBold, color = ctaColor)
                    }
                }
            }
        }

        // 5. Saved Library
        AppSectionTitle("Saved Library & History")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = palette.accentBright)
                    Text("Followed Series (${followedSeries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                }
                if (followedSeries.isEmpty()) {
                    EmptyStateView("Not Following Any Series", "Tap Follow on a TV series page for new episode alerts.", Icons.Default.NotificationsActive)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(followedSeries, key = { it.seriesKey }) { rec ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PosterCard(
                                    title = rec.title,
                                    posterUrl = rec.posterUrl,
                                    rating = 0.0,
                                    badgeLabel = if (rec.lastKnownEpisode > 0) "S${rec.lastKnownSeason}E${rec.lastKnownEpisode}" else "FOLLOW",
                                    onClick = { onOpenEntry("tv", rec.firestoreId.ifBlank { "tmdb_tv_${rec.tmdbId}" }, rec.title, rec.posterUrl, 0.0) },
                                )
                                TextButton(onClick = { onUnfollowSeries(rec) }, modifier = Modifier.height(48.dp)) {
                                    Text("Unfollow", color = palette.roseError)
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = palette.accentBright)
                    Text("Favorites (${safeFavorites.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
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
                                onClick = { onOpenEntry(fav.mediaType, fav.targetId, fav.title, fav.posterUrl, fav.rating) },
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = palette.accentBright)
                    Text("Watchlist (${safeWatchlist.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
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
                                onClick = { onOpenEntry(item.mediaType, item.targetId, item.title, item.posterUrl, item.rating) },
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = palette.textSecondary)
                    Text("Recently Viewed (${safeHistory.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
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
                                onClick = { onOpenEntry(entry.mediaType, entry.targetId, entry.title, entry.posterUrl, entry.rating) },
                            )
                        }
                    }
                }
            }
        }

        // 6. Data Management
        AppSectionTitle("Data & Cache")
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        AppIconCircle(Icons.Default.History, "Clear watch history")
                        Column {
                            Text("Watch History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Text("${safeHistory.size} recently viewed entries on this device", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                    OutlinedButton(
                        onClick = { showClearWatchConfirm = true },
                        modifier = Modifier.height(48.dp).testTag("settings_clear_watch_history_btn"),
                    ) {
                        Text("Clear", color = palette.accentBright)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        AppIconCircle(Icons.Default.DeleteSweep, "Clear search history")
                        Column {
                            Text("Search History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Text(
                                text = if (searchHistoryCount == 0) "No saved searches • on-device only" else "$searchHistoryCount saved locally • never uploaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    if (searchHistoryCount > 0) {
                        OutlinedButton(
                            onClick = { showClearSearchConfirm = true },
                            modifier = Modifier.height(48.dp).testTag("settings_clear_search_history_btn"),
                        ) {
                            Text("Clear", color = palette.accentBright)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        AppIconCircle(Icons.Default.Cached, "Clear cache")
                        Column {
                            Text("App Cache", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Text("Clears temporary posters & network cache", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }
                    OutlinedButton(
                        enabled = !isClearingCache,
                        onClick = {
                            isClearingCache = true
                            scope.launch {
                                val freedBytes = clearAppCacheSafely(context)
                                isClearingCache = false
                                val mb = freedBytes.toDouble() / (1024.0 * 1024.0)
                                onMessage(String.format(Locale.US, "Cleared %.1f MB cache", mb))
                            }
                        },
                        modifier = Modifier.height(48.dp).testTag("settings_clear_cache_btn"),
                    ) {
                        if (isClearingCache) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                        } else {
                            Text("Clear Cache", color = palette.accentBright)
                        }
                    }
                }
            }
        }

        // 7. Support, Community & About
        AppSectionTitle("Support & About")
        AppSettingsRowCard(
            title = "Ratings & Reviews",
            subtitle = "How Fan Card star ratings & reviews work",
            icon = Icons.Default.Star,
            onClick = { showRatingsDialog = true },
            testTag = "settings_ratings_info_btn",
        )

        AppSettingsRowCard(
            title = "App Tour",
            subtitle = "Interactive Bengali spotlight guide for Home & features",
            icon = Icons.Default.Explore,
            onClick = onOpenAppTour,
            testTag = "settings_app_tour_btn",
        )

        AppSettingsRowCard(
            title = "Player Tour",
            subtitle = "Replay the player controls & gestures guide on next playback",
            icon = Icons.Default.PlayArrow,
            onClick = onReplayPlayerTour,
            testTag = "settings_player_tour_btn",
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    AppIconCircle(Icons.Default.SystemUpdate, "Check for updates")
                    Column {
                        Text("App Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text(
                            text = if (isCheckingForUpdates) "Checking GitHub Releases..." else "Current: $versionString",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                val ctaColor = if (palette.isDark) Color.White else palette.onAccent
                GlassButton(
                    onClick = { if (!isCheckingForUpdates) onCheckForUpdates() },
                    accentGlow = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.height(48.dp).testTag("settings_check_updates_btn"),
                ) {
                    if (isCheckingForUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ctaColor, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Checking", fontWeight = FontWeight.SemiBold, color = ctaColor)
                    } else {
                        Text("Check", fontWeight = FontWeight.SemiBold, color = ctaColor)
                    }
                }
            }
        }

        AppSettingsRowCard(
            title = "Visit Website",
            subtitle = "cinetra.site — new movies & series every day",
            icon = Icons.Default.Public,
            trailing = { StatusPill(label = "VISIT", color = palette.accent) },
            onClick = { onOpenWebsite("https://www.cinetra.site/") },
            testTag = "settings_visit_website_btn",
        )

        AppSettingsRowCard(
            title = "Share the App",
            subtitle = "Invite friends to watch movies & series on Cinetra",
            icon = Icons.Default.Share,
            onClick = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Watch movies & series in HD on Cinetra! Visit https://www.cinetra.site/ to get the latest release.",
                    )
                }
                runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Cinetra")) }
            },
            testTag = "settings_share_app_btn",
        )

        if (appSettings.facebookPageUrl.isNotBlank()) {
            AppSettingsRowCard(
                title = "Facebook Page",
                subtitle = "Follow our official page for updates",
                icon = Icons.Default.Public,
                onClick = { onOpenWebsite(appSettings.facebookPageUrl) },
                testTag = "settings_facebook_page_btn",
            )
        }
        if (appSettings.facebookGroupUrl.isNotBlank()) {
            AppSettingsRowCard(
                title = "Facebook Group",
                subtitle = "Join fellow movie & series fans",
                icon = Icons.Default.Public,
                onClick = { onOpenWebsite(appSettings.facebookGroupUrl) },
                testTag = "settings_facebook_group_btn",
            )
        }
        AppSettingsRowCard(
            title = "Telegram Channel",
            subtitle = "@cinetraup",
            icon = Icons.Default.Send,
            onClick = { onOpenWebsite(appSettings.telegramUrl.ifBlank { "https://t.me/cinetraup" }) },
            testTag = "settings_telegram_channel_btn",
        )

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppLegalLinkRow("Privacy Policy", Icons.Default.Lock, onOpenPrivacyPolicy, "settings_privacy_policy_btn")
                AppLegalLinkRow("Terms & Conditions", Icons.Default.Gavel, onOpenTerms, "settings_terms_btn")
                AppLegalLinkRow("Security", Icons.Default.Shield, onOpenSecurity, "settings_security_btn")
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppIconCircle(Icons.Default.Info, null)
                    Column {
                        Text("About Cinetra", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Text(versionString, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                StatusPill(label = "OFFICIAL", color = palette.accent)
            }
        }
    }

    if (showRemoveAdsDialog) {
        RemoveAdsInfoDialog(
            adGateEnabled = appSettings.adGateEnabled,
            onDismiss = { showRemoveAdsDialog = false },
        )
    }

    if (showRatingsDialog) {
        RatingsReviewsInfoDialog(onDismiss = { showRatingsDialog = false })
    }

    if (showClearWatchConfirm) {
        AlertDialog(
            onDismissRequest = { showClearWatchConfirm = false },
            containerColor = if (palette.isDark) Color(0xFF17171B) else palette.surface,
            title = { Text("Clear watch history?", color = palette.textPrimary) },
            text = {
                Text(
                    "Remove all ${safeHistory.size} recently viewed entries and episode resume pointers from this device?",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearWatchConfirm = false
                        onClearWatchHistory()
                    },
                    modifier = Modifier.testTag("settings_confirm_clear_watch_history_btn"),
                ) {
                    Text("Clear All", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearWatchConfirm = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }

    if (showClearSearchConfirm) {
        AlertDialog(
            onDismissRequest = { showClearSearchConfirm = false },
            containerColor = if (palette.isDark) Color(0xFF17171B) else palette.surface,
            title = { Text("Clear search history?", color = palette.textPrimary) },
            text = {
                Text(
                    "Remove all $searchHistoryCount saved searches from this device. Search history is stored locally and never uploaded.",
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSearchConfirm = false
                        onClearSearchHistory()
                    },
                    modifier = Modifier.testTag("settings_confirm_clear_search_history_btn"),
                ) {
                    Text("Clear All", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSearchConfirm = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalCoilApi::class)
private suspend fun clearAppCacheSafely(context: Context): Long = withContext(Dispatchers.IO) {
    runCatching {
        context.imageLoader.memoryCache?.clear()
        context.imageLoader.diskCache?.clear()
    }
    val before = dirBytes(context.cacheDir)
    context.cacheDir?.listFiles()?.forEach { child ->
        // Preserve in-progress APK updates if any; delete everything else cleanly
        if (!child.name.endsWith(".apk")) {
            child.deleteRecursively()
        }
    }
    val after = dirBytes(context.cacheDir)
    (before - after).coerceAtLeast(0L)
}

private fun dirBytes(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    var sum = 0L
    file.listFiles()?.forEach { sum += dirBytes(it) }
    return sum
}

@Composable
private fun AppSectionTitle(title: String) {
    val palette = CinetraTheme.palette
    Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = palette.accentBright,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun AppIconCircle(icon: ImageVector, contentDescription: String?) {
    val palette = CinetraTheme.palette
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(palette.accent.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = palette.accentBright, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AppSettingsRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = CinetraTheme.palette
    GlassCard(
        modifier = Modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        onClick = onClick,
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
                AppIconCircle(icon, title)
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AppInlineSwitch(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    val palette = CinetraTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = palette.textPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent, checkedTrackColor = palette.accent),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun AppLegalLinkRow(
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
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(imageVector = icon, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = palette.textPrimary)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
    }
}
