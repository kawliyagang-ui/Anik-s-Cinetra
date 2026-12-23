package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.example.R
import com.example.data.CinetraProfileCodec
import com.example.data.LocalFanProfileState
import com.example.profile.FanCardColorTheme
import com.example.profile.WatchedCategoryBreakdown
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun SettingsProfileTabContent(
    profile: LocalFanProfileState,
    breakdown: WatchedCategoryBreakdown,
    recentlyViewed: List<RecentlyViewedEntry>,
    watchlistCount: Int,
    historyCount: Int,
    followedCount: Int,
    isSyncing: Boolean,
    onSelectCardColor: (FanCardColorTheme) -> Unit,
    onSelectBuiltInAvatar: (String) -> Unit,
    onPhotoPicked: (Uri) -> Unit,
    onClearLocalPhoto: () -> Unit,
    onUpdateDisplayName: suspend (String) -> Result<Unit>,
    onChangePin: suspend (String, String) -> Result<Unit>,
    onRegeneratePin: suspend () -> Result<String>,
    onRestoreProfile: suspend (String, String) -> Result<LocalFanProfileState>,
    onRefreshDevices: () -> Unit,
    onRemoveDevice: (String) -> Unit,
    onSignInGoogle: (String) -> Unit,
    onSyncCloudNow: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val webClientId = remember(context) {
        runCatching { context.getString(R.string.default_web_client_id) }.getOrDefault("")
    }
    val cardTheme = remember(profile.cardColor) {
        FanCardColorTheme.fromKey(profile.cardColor)
    }

    var isExportingPng by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showDevicesSheet by remember { mutableStateOf(false) }
    var regeneratedPinReveal by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("settings_profile_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Fan Card 3D Widget + Color Picker + PNG Download/Share
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            FanCardFlipWidget(
                profile = profile,
                breakdown = breakdown,
                recentlyViewed = recentlyViewed,
                colorTheme = cardTheme,
                isExportingPng = isExportingPng,
                onSelectColor = onSelectCardColor,
                onDownloadPng = {
                    if (!isExportingPng) {
                        isExportingPng = true
                        scope.launch {
                            val res = FanCardPngExporter.saveToDownloads(context, profile, breakdown, cardTheme)
                            isExportingPng = false
                            res.onSuccess { msg -> onMessage(msg) }
                                .onFailure { err -> onMessage(err.message ?: "Failed to save Fan Card PNG") }
                        }
                    }
                },
                onSharePng = {
                    if (!isExportingPng) {
                        isExportingPng = true
                        scope.launch {
                            val res = FanCardPngExporter.shareCardPng(context, profile, breakdown, cardTheme)
                            isExportingPng = false
                            res.onFailure { err -> onMessage(err.message ?: "Unable to share Fan Card PNG") }
                        }
                    }
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tiers (unique watched): Silver 0 · Gold 25 · Platinum 100 · Black 300+\nটিয়ার (ইউনিক দেখা টাইটেল): সিলভার ০ · গোল্ড ২৫ · প্ল্যাটিনাম ১০০ · ব্ল্যাক ৩০০+",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                modifier = Modifier.fillMaxWidth().testTag("fan_card_tier_help_line"),
            )
        }

        // Avatars Section
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            AvatarPickerStrip(
                selectedAvatarId = profile.avatarId,
                localPhotoPath = profile.localAvatarPhotoPath,
                fallbackInitial = profile.displayName.ifBlank { "C" },
                onSelectBuiltIn = onSelectBuiltInAvatar,
                onPhotoPicked = onPhotoPicked,
                onClearLocalPhoto = onClearLocalPhoto,
            )
        }

        // Account Controls: Login ID & PIN, Edit Name, My Devices (Max 4), Restore / Switch Account
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fan Account Controls",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "ID: ${profile.profileId.ifBlank { "Generating..." }} • Watchlist: $watchlistCount • History: $historyCount • Following: $followedCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                if (profile.profileId.isNotBlank()) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(profile.profileId))
                            onMessage("Copied ${profile.profileId}")
                        },
                        modifier = Modifier.size(48.dp).testTag("profile_copy_id_button"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Fan Card ID", tint = palette.accentBright)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("profile_login_id_pin_button"),
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Login ID & PIN", color = palette.textPrimary)
                }
                OutlinedButton(
                    onClick = { showRenameDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("profile_edit_name_button"),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Name", color = palette.textPrimary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onRefreshDevices()
                        showDevicesSheet = true
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("fan_devices_button"),
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("My Devices (${profile.devices.size}/${CinetraProfileCodec.MAX_DEVICES})", color = palette.textPrimary)
                }
                OutlinedButton(
                    onClick = { showRestoreDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("fan_restore_button"),
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Login / Restore", color = palette.accentBright)
                }
            }
        }

        // Google Cloud Sync Card
        GlassCard(modifier = Modifier.fillMaxWidth().testTag("settings_cinetra_sync_card")) {
            val signedIn = !profile.googleUid.isNullOrBlank()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (signedIn) Icons.Default.CloudDone else Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = if (signedIn) palette.emerald else palette.accentBright,
                        )
                        Text(
                            text = "Cinetra Cloud Sync",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                    Text(
                        text = if (signedIn) {
                            profile.googleEmail ?: profile.googleDisplayName ?: "Connected Google Account"
                        } else {
                            "Sign in with Google to sync Watchlist, History, Followed Shows & Card Customization across devices"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    if (profile.lastSyncedMs > 0L) {
                        val fmt = remember(profile.lastSyncedMs) {
                            SimpleDateFormat("MMM d, hh:mm a", Locale.US).format(Date(profile.lastSyncedMs))
                        }
                        Text(
                            text = "Last synced: $fmt",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accentBright,
                        )
                    }
                }
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = palette.accent, strokeWidth = 2.dp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (signedIn) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        onClick = onSyncCloudNow,
                        accentGlow = true,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("sync_now_button"),
                    ) {
                        Text(
                            "Sync Now",
                            color = if (palette.isDark) Color.White else palette.onAccent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOutGoogle,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("google_sign_out_button"),
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.roseError)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sign Out", color = palette.roseError)
                    }
                }
            } else {
                Button(
                    onClick = { onSignInGoogle(webClientId) },
                    enabled = webClientId.isNotBlank() && !isSyncing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("google_sign_in_button"),
                ) {
                    Text("Sign in with Google", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showRenameDialog) {
        var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
        var renameErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Edit Fan Card Name", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(40); renameErr = null },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (renameErr != null) Text(renameErr!!, color = palette.roseError, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            onUpdateDisplayName(nameInput).onSuccess {
                                showRenameDialog = false
                                onMessage("Fan Card name updated")
                            }.onFailure { renameErr = it.message }
                        }
                    },
                ) {
                    Text("Save", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            },
        )
    }

    if (showPinDialog) {
        var currentPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Login ID & 6-Digit PIN", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cinetra ID: ${profile.profileId}",
                            fontWeight = FontWeight.Bold,
                            color = palette.accentBright,
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(profile.profileId))
                                onMessage("Copied ${profile.profileId}")
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Cinetra ID", tint = palette.textPrimary)
                        }
                    }
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter(Char::isDigit).take(6); err = null },
                        label = { Text("Current 6-Digit PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter(Char::isDigit).take(6); err = null },
                        label = { Text("New 6-Digit PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            scope.launch {
                                onRegeneratePin().onSuccess { generated ->
                                    showPinDialog = false
                                    regeneratedPinReveal = generated
                                }.onFailure { err = it.message }
                            }
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Regenerate Random 6-Digit PIN", color = palette.accentBright)
                    }
                    if (err != null) Text(err!!, color = palette.roseError, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            onChangePin(currentPin, newPin).onSuccess {
                                showPinDialog = false
                                onMessage("Fan Card PIN changed")
                            }.onFailure { err = it.message }
                        }
                    },
                ) {
                    Text("Change PIN", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Close", color = palette.textSecondary) }
            },
        )
    }

    regeneratedPinReveal?.let { newOneTime ->
        AlertDialog(
            onDismissRequest = { regeneratedPinReveal = null },
            containerColor = Color(0xFF17171B),
            title = { Text("New Fan Card PIN", color = palette.textPrimary) },
            text = {
                Text(
                    text = "Save your new 6-digit PIN safely: $newOneTime\nনতুন পিনটি সংরক্ষণ করুন: $newOneTime",
                    color = palette.accentBright,
                    fontWeight = FontWeight.Bold,
                )
            },
            confirmButton = {
                TextButton(onClick = { regeneratedPinReveal = null }) {
                    Text("Saved", color = palette.accentBright)
                }
            },
        )
    }

    if (showRestoreDialog) {
        RestoreFanProfileDialog(
            onRestore = onRestoreProfile,
            onDismiss = { showRestoreDialog = false },
        )
    }

    if (showDevicesSheet) {
        FanDevicesSheet(
            profile = profile,
            onRemoveDevice = onRemoveDevice,
            onDismiss = { showDevicesSheet = false },
        )
    }
}
