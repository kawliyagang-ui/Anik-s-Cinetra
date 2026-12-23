package com.example.ui.screens

import android.Manifest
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.R as SharedR
import com.cinetra.shared.model.AppNotification
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.example.profile.WatchedCategoryBreakdown
import com.example.settings.SettingsMainTab
import com.example.ui.security.PinDialogMode
import com.example.ui.security.PinSetupVerifyDialog
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PinActionResult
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
    PRIVATE_ZONE_CREATE_OR_CHANGE,
    PRIVATE_ZONE_VERIFY_DISABLE_LOCK,
    PRIVATE_ZONE_REMOVE_PIN,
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
    onOpenDetailsLayoutCustomize: () -> Unit = {},
    onOpenAppTour: () -> Unit = {},
    onReplayPlayerTour: () -> Unit = {},
    onOpenPrivateZone: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val palette = CinetraTheme.palette

    var selectedTab by rememberSaveable { mutableStateOf(SettingsMainTab.PROFILE) }

    val themeState by viewModel.themeState.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefs.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by viewModel.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val homeLayout by viewModel.homeLayout.collectAsStateWithLifecycle()
    val appUiPrefs by viewModel.appUiPrefs.collectAsStateWithLifecycle()
    val fanProfile by viewModel.fanProfileState.collectAsStateWithLifecycle()
    val isSyncingCloud by viewModel.isSyncingCloud.collectAsStateWithLifecycle()
    val followedSeries by viewModel.followedSeries.collectAsStateWithLifecycle()
    val seriesWatchHistory by viewModel.seriesWatchHistory.collectAsStateWithLifecycle()

    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    var activePinDialog by remember { mutableStateOf(SettingsPinDialogKind.NONE) }
    var appLockRecoveryCodeReveal by remember { mutableStateOf<String?>(null) }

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

    val watchedBreakdown = remember(recentlyViewed, seriesWatchHistory, allMovieMap, allTvMap) {
        WatchedCategoryBreakdown.compute(
            recentlyViewed = recentlyViewed,
            seriesHistory = seriesWatchHistory,
            knownMovies = allMovieMap,
            knownTv = allTvMap,
        )
    }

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
        item(key = "settings_header_title") {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                modifier = Modifier.testTag("settings_screen_title"),
            )
        }

        // Top Cinetra Brand Card
        item(key = "settings_brand_header") {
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
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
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
                        Text(
                            text = "Watch movies & series in HD • $versionString",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // 4-Tab Bar: Profile | Player | Downloads | App
        item(key = "settings_four_tab_bar") {
            SettingsMainTabBar(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
            )
        }

        // Active Tab Content
        item(key = "settings_active_tab_${selectedTab.name}") {
            when (selectedTab) {
                SettingsMainTab.PROFILE -> {
                    SettingsProfileTabContent(
                        profile = fanProfile,
                        breakdown = watchedBreakdown,
                        recentlyViewed = recentlyViewed,
                        watchlistCount = watchlist.size,
                        historyCount = recentlyViewed.size,
                        followedCount = followedSeries.size,
                        isSyncing = isSyncingCloud,
                        onSelectCardColor = viewModel::updateCardColor,
                        onSelectBuiltInAvatar = viewModel::updateAvatarId,
                        onPhotoPicked = viewModel::saveCustomAvatarPhoto,
                        onClearLocalPhoto = viewModel::clearCustomAvatarPhoto,
                        onUpdateDisplayName = viewModel::updateFanDisplayName,
                        onChangePin = viewModel::changeFanPin,
                        onRegeneratePin = viewModel::regenerateFanPin,
                        onRestoreProfile = viewModel::restoreFanProfile,
                        onRefreshDevices = viewModel::refreshFanDevices,
                        onRemoveDevice = viewModel::removeFanDevice,
                        onSignInGoogle = { webClientId -> viewModel.signInWithGoogle(context, webClientId) },
                        onSyncCloudNow = viewModel::syncCloudNow,
                        onSignOutGoogle = { viewModel.signOutGoogle(context) },
                        onMessage = viewModel::showMessage,
                    )
                }

                SettingsMainTab.PLAYER -> {
                    SettingsPlayerTabContent(
                        settings = playerSettings,
                        onOpenLocalPlayer = onOpenLocalLibrary,
                        onUpdateAutoplayNext = viewModel::updateAutoplayNext,
                        onUpdateAutoplayOnOpen = viewModel::updateAutoplayOnOpen,
                        onUpdatePipEnabled = viewModel::updatePipEnabled,
                        onUpdateBackgroundPlay = viewModel::updateBackgroundPlayEnabled,
                        onUpdateMiniPlayer = viewModel::updateMiniPlayerEnabled,
                        onUpdateDataSaver = viewModel::updateDataSaverEnabled,
                        onUpdateShowTimeLeft = viewModel::updateShowTimeLeft,
                        onUpdateRotationLock = viewModel::updateRotationLockEnabled,
                        onUpdateResumePlayback = viewModel::updateResumePlayback,
                        onUpdateAutoFullscreen = viewModel::updateAutoFullscreen,
                        onUpdateAutoDetectSubtitles = viewModel::updateAutoDetectSubtitles,
                        onUpdateSubtitlesDefaultOn = viewModel::updateSubtitlesDefaultEnabled,
                        onUpdateDefaultQuality = viewModel::updateDefaultQuality,
                        onUpdateDefaultScaleMode = viewModel::updateDefaultScaleMode,
                        onUpdateOrientation = viewModel::updatePlayerOrientation,
                        onUpdateDefaultSpeed = viewModel::updateDefaultPlaybackSpeed,
                        onUpdateLongPressSpeed = viewModel::updateLongPressSpeed,
                        onUpdateSkipStepSeconds = viewModel::updateSkipStepSeconds,
                        onUpdatePreferredAudio = viewModel::updatePreferredAudioLanguage,
                        onUpdateSafeAudioBoost = viewModel::updateSafeAudioBoost,
                        onUpdateDefaultAudioSyncMs = viewModel::updateDefaultAudioSyncMs,
                        onUpdateDecoder = viewModel::updatePlayerDecoder,
                        onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
                        onResetSubtitleStyle = viewModel::resetSubtitleStyle,
                        onUpdateGestureBrightness = viewModel::updateGestureBrightness,
                        onUpdateGestureVolume = viewModel::updateGestureVolume,
                        onUpdateGestureSwipeSeek = viewModel::updateGestureSwipeSeek,
                        onUpdateGestureDoubleTapSkip = viewModel::updateGestureDoubleTapSkip,
                        onUpdateGestureHoldSpeed = viewModel::updateGestureHoldSpeed,
                        onUpdateGesturePinchZoom = viewModel::updateGesturePinchZoom,
                        onResetAllPlayerSettings = viewModel::resetAllPlayerSettings,
                    )
                }

                SettingsMainTab.DOWNLOADS -> {
                    SettingsDownloadsTabContent(
                        wifiOnlyDownloads = wifiOnlyDownloads,
                        appUiPrefs = appUiPrefs,
                        onToggleWifiOnly = viewModel::setWifiOnlyDownloads,
                        onToggleDownloadWithScreenOff = viewModel::updateDownloadWithScreenOff,
                        onSelectConnectionsPerFile = viewModel::selectConnectionsPerFile,
                        onSelectDownloadLocation = viewModel::selectDownloadLocation,
                        onOpenMyDownloads = onOpenDownloads,
                        onMessage = viewModel::showMessage,
                    )
                }

                SettingsMainTab.APP -> {
                    SettingsAppTabContent(
                        versionString = versionString,
                        themeState = themeState,
                        homeLayout = homeLayout,
                        appUiPrefs = appUiPrefs,
                        appSettings = appSettings,
                        securityState = securityState,
                        notificationPrefs = notificationPrefs,
                        notificationPermissionGranted = notificationPermissionGranted,
                        followedSeries = followedSeries,
                        safeFavorites = safeFavorites,
                        safeWatchlist = safeWatchlist,
                        safeHistory = safeHistory,
                        searchHistoryCount = searchHistory.size,
                        isCheckingForUpdates = isCheckingForUpdates,
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenAppearanceSettings = onOpenAppearanceSettings,
                        onOpenHomeLayoutCustomize = onOpenHomeLayoutCustomize,
                        onOpenDetailsLayoutCustomize = onOpenDetailsLayoutCustomize,
                        onToggleCompactChips = viewModel::updateCompactChips,
                        onToggleTapSound = viewModel::updateTapSoundEnabled,
                        onToggleAppLock = { wantLock ->
                            activePinDialog = if (wantLock) {
                                SettingsPinDialogKind.APP_LOCK_CREATE
                            } else {
                                SettingsPinDialogKind.APP_LOCK_VERIFY_DISABLE
                            }
                        },
                        onToggleBiometricUnlock = viewModel::setBiometricUnlockEnabled,
                        onToggleKidsProfile = { wantEnabled ->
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
                        onKidsChangePin = { activePinDialog = SettingsPinDialogKind.KIDS_CHANGE_PIN },
                        onKidsRemovePin = { activePinDialog = SettingsPinDialogKind.KIDS_REMOVE_PIN },
                        onToggleAdultRestriction = { wantRestricted ->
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
                        onAdultSetupPin = { activePinDialog = SettingsPinDialogKind.ADULT_CREATE_PIN },
                        onToggleShowPrivateZone = viewModel::setShowPrivateZone,
                        onToggleLockPrivateZoneWithPin = { wantLock ->
                            if (wantLock) {
                                if (securityState.hasPrivateZonePin) {
                                    scope.launch { viewModel.setLockPrivateZoneWithPin(null, true) }
                                } else {
                                    activePinDialog = SettingsPinDialogKind.PRIVATE_ZONE_CREATE_OR_CHANGE
                                }
                            } else {
                                if (securityState.hasPrivateZonePin) {
                                    activePinDialog = SettingsPinDialogKind.PRIVATE_ZONE_VERIFY_DISABLE_LOCK
                                } else {
                                    scope.launch { viewModel.setLockPrivateZoneWithPin(null, false) }
                                }
                            }
                        },
                        onPrivateZoneSetupOrChangePin = {
                            activePinDialog = SettingsPinDialogKind.PRIVATE_ZONE_CREATE_OR_CHANGE
                        },
                        onPrivateZoneRemovePin = {
                            activePinDialog = SettingsPinDialogKind.PRIVATE_ZONE_REMOVE_PIN
                        },
                        onOpenPrivateZone = onOpenPrivateZone,
                        onToggleNewReleaseAlerts = viewModel::updateNewReleaseAlerts,
                        onToggleNewReleasesNotif = viewModel::updateNewReleasesNotification,
                        onToggleDownloadCompleteNotif = viewModel::updateDownloadCompleteNotification,
                        onUnfollowSeries = viewModel::unfollowSeries,
                        onOpenEntry = ::openEntry,
                        onClearWatchHistory = viewModel::clearWatchHistory,
                        onClearSearchHistory = viewModel::clearSearchHistory,
                        onOpenAppTour = onOpenAppTour,
                        onReplayPlayerTour = onReplayPlayerTour,
                        onCheckForUpdates = onCheckForUpdates,
                        onOpenWebsite = ::launchExternalUrl,
                        onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                        onOpenTerms = onOpenTerms,
                        onOpenSecurity = onOpenSecurity,
                        onMessage = viewModel::showMessage,
                    )
                }
            }
        }

        item(key = "settings_bottom_spacer") {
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
        SettingsPinDialogKind.PRIVATE_ZONE_CREATE_OR_CHANGE -> {
            if (securityState.hasPrivateZonePin) {
                PinSetupVerifyDialog(
                    title = "Change Private Zone PIN",
                    subtitle = "Verify current Private Zone PIN to set a new one",
                    mode = PinDialogMode.CHANGE,
                    attemptState = securityState.privateZonePinAttempts,
                    onConfirmChange = { oldPin, newPin -> viewModel.changePrivateZonePin(oldPin, newPin) },
                    onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
                )
            } else {
                PinSetupVerifyDialog(
                    title = "Set Private Zone PIN",
                    subtitle = "Create a 4-digit PIN required before entering Private Zone",
                    mode = PinDialogMode.CREATE,
                    onConfirmCreate = { pin -> viewModel.setupPrivateZonePin(pin) },
                    onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
                )
            }
        }
        SettingsPinDialogKind.PRIVATE_ZONE_VERIFY_DISABLE_LOCK -> {
            PinSetupVerifyDialog(
                title = "Disable Private Zone PIN Lock",
                subtitle = "Enter your 4-digit Private Zone PIN",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.privateZonePinAttempts,
                showRecoveryResetHint = true,
                onEmergencyReset = { viewModel.emergencyResetLocksSafely() },
                onConfirmVerify = { pin -> viewModel.setLockPrivateZoneWithPin(pin, false) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.PRIVATE_ZONE_REMOVE_PIN -> {
            PinSetupVerifyDialog(
                title = "Remove Private Zone PIN",
                subtitle = "Verify current 4-digit Private Zone PIN to remove",
                mode = PinDialogMode.VERIFY,
                attemptState = securityState.privateZonePinAttempts,
                showRecoveryResetHint = true,
                onEmergencyReset = { viewModel.emergencyResetLocksSafely() },
                onConfirmVerify = { pin -> viewModel.removePrivateZonePin(pin) },
                onDismiss = { activePinDialog = SettingsPinDialogKind.NONE },
            )
        }
        SettingsPinDialogKind.NONE -> Unit
    }

    appLockRecoveryCodeReveal?.let { recoveryCode ->
        AlertDialog(
            onDismissRequest = { appLockRecoveryCodeReveal = null },
            containerColor = if (palette.isDark) Color(0xFF17171B) else palette.surface,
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                ) {
                    Text("Copy & Done")
                }
            },
        )
    }
}

@Composable
private fun SettingsMainTabBar(
    selectedTab: SettingsMainTab,
    onSelectTab: (SettingsMainTab) -> Unit,
) {
    val palette = CinetraTheme.palette
    val containerShape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(if (palette.isDark) Color(0x9916161B) else palette.surfaceVariant.copy(alpha = 0.72f))
            .border(1.dp, palette.glassBorderAccent.copy(alpha = 0.45f), containerShape)
            .padding(4.dp)
            .testTag("settings_main_tab_bar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val selectedContainer = CinetraColorMath.solidAccentContainer(palette)
        val selectedContent = CinetraColorMath.solidAccentContent(palette)
        SettingsMainTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val itemShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(itemShape)
                    .background(
                        if (selected) selectedContainer else Color.Transparent,
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) palette.accentBright else Color.Transparent,
                        shape = itemShape,
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 4.dp, vertical = 10.dp)
                    .testTag(tab.testTag),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) selectedContent else palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    updates: List<com.example.data.UnifiedUpdateItem>,
    seenKeys: Set<String> = emptySet(),
    new24hCount: Int = 0,
    onOpenNew24Hours: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onMarkAllSeen: () -> Unit = {},
    onSelectUpdate: (com.example.data.UnifiedUpdateItem) -> Unit,
) {
    val palette = CinetraTheme.palette
    val unseenCount = remember(updates, seenKeys) {
        com.example.data.UpdatesFeedUnifier.computeUnseenCount(updates, seenKeys)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (palette.isDark) Color(0xF2121216) else palette.surface,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cinetra Updates",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (unseenCount > 0) {
                    androidx.compose.material3.TextButton(
                        onClick = onMarkAllSeen,
                        modifier = Modifier.testTag("updates_sheet_mark_seen_button"),
                    ) {
                        Text("Mark seen", color = palette.accentBright)
                    }
                }
            }
            if (onOpenNew24Hours != null) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("updates_sheet_24h_button"),
                    onClick = onOpenNew24Hours,
                    accentBorder = new24hCount > 0,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = palette.accentBright,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "24H Updates",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Browse titles added or released in the last 24 hours",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (new24hCount > 0) {
                            StatusPill(
                                label = "${new24hCount.coerceAtMost(99)} NEW",
                                color = palette.accent,
                            )
                        }
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open 24H Updates",
                            tint = palette.textSecondary,
                        )
                    }
                }
            }
            if (updates.isEmpty()) {
                EmptyStateView(
                    title = "You're All Caught Up",
                    subtitle = "New movie releases, series updates, and announcements will appear here.",
                    icon = Icons.Default.NotificationsActive,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .testTag("updates_sheet_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(updates.size, key = { updates[it].uniqueKey }) { idx ->
                        val item = updates[idx]
                        val isUnseen = item.uniqueKey !in seenKeys
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_item_${item.uniqueKey}"),
                            onClick = { onSelectUpdate(item) },
                            accentBorder = isUnseen,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    coil.compose.AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 52.dp, height = 74.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.surfaceVariant),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 52.dp, height = 52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        androidx.compose.material3.Icon(
                                            imageVector = Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = palette.accentBright,
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatusPill(label = item.badgeLabel, color = palette.accent)
                                        Text(
                                            text = com.example.data.UpdatesFeedUnifier.formatRelativeTime(item.addedAtMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isUnseen) FontWeight.Bold else FontWeight.Medium,
                                        color = palette.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
