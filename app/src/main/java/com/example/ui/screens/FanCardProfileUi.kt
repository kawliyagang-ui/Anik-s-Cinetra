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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassButton
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.R
import com.example.data.LocalFanProfileState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun FirstOpenFanCardDialog(
    profileId: String,
    oneTimePin: String,
    onDismissSaved: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { /* Require saving confirmation */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth().testTag("first_fan_card_dialog"), accentBorder = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(1.5.dp, palette.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Badge, contentDescription = "Cinetra Fan Card", tint = palette.accentBright, modifier = Modifier.size(28.dp))
                }

                Text(
                    text = "Welcome to Your Cinetra Fan Card",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "আপনার সিনেট্রা ফ্যান কার্ড তৈরি হয়েছে!",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accentBright,
                    textAlign = TextAlign.Center,
                )

                GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Fan Card ID / আইডি", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            Text(profileId, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.accentBright)
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(profileId))
                                copiedNotice = true
                            },
                            modifier = Modifier.size(48.dp).testTag("fan_card_copy_id_button"),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Fan ID", tint = palette.textPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("One-Time 6-Digit PIN / আপনার ৬-সংখ্যার পিন", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Text(oneTimePin, fontSize = 24.sp, fontWeight = FontWeight.Black, color = palette.textPrimary)
                    if (copiedNotice) {
                        Text("Copied Fan ID to clipboard / আইডি কপি করা হয়েছে", style = MaterialTheme.typography.labelSmall, color = palette.emerald)
                    }
                }

                Text(
                    text = "Save this ID & 6-digit PIN safely — the PIN is shown only once and is required if you switch devices.\nআপনার ফ্যান কার্ড আইডি ও ৬-সংখ্যার পিন নিরাপদে লিখে রাখুন। পিনটি শুধুমাত্র একবারই দেখানো হয়।",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )

                Button(
                    onClick = onDismissSaved,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fan_card_saved_confirm_button"),
                ) {
                    Text("I Saved My ID & PIN / সংরক্ষণ করেছি", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SettingsFanAndSyncSection(
    viewModel: MainViewModel,
    watchlistCount: Int,
    historyCount: Int,
    followedCount: Int,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val profile by viewModel.fanProfileState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingCloud.collectAsStateWithLifecycle()

    val webClientId = remember(context) {
        runCatching { context.getString(R.string.default_web_client_id) }.getOrDefault("")
    }

    var showRestoreDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showDevicesSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var regeneratedPinReveal by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Auto Fan Card
        GlassCard(modifier = Modifier.fillMaxWidth().testTag("settings_fan_card"), accentBorder = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Badge, contentDescription = null, tint = palette.accentBright)
                        Text(
                            text = profile.displayName.ifBlank { "Cinetra Fan" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                    Text(
                        text = if (profile.profileId.isNotBlank()) "ID: ${profile.profileId}" else "Generating Fan Card...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.accentBright,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Watchlist: $watchlistCount • History: $historyCount • Following: $followedCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                if (profile.profileId.isNotBlank()) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(profile.profileId))
                            viewModel.showMessage("Copied ${profile.profileId}")
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Fan Card ID", tint = palette.textPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showRenameDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Edit Name", color = palette.textPrimary)
                }
                OutlinedButton(
                    onClick = { showRestoreDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("fan_restore_button"),
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentBright)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restore Profile", color = palette.accentBright)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showChangePinDialog = true },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Manage PIN", color = palette.textPrimary)
                }
                OutlinedButton(
                    onClick = {
                        viewModel.refreshFanDevices()
                        showDevicesSheet = true
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("fan_devices_button"),
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Devices (${profile.devices.size})", color = palette.textPrimary)
                }
            }
        }

        // Google Sign-In Cinetra Cloud Sync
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
                            text = "Cinetra Sync (Cloud Library)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                    Text(
                        text = if (signedIn) {
                            profile.googleEmail ?: profile.googleDisplayName ?: "Connected Google Account"
                        } else {
                            "Sign in with Google to sync Watchlist, History, Followed Shows & Layout across devices"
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
                        onClick = { viewModel.syncCloudNow() },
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
                        onClick = { viewModel.signOutGoogle(context) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("google_sign_out_button"),
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.roseError)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sign Out", color = palette.roseError)
                    }
                }
            } else {
                Button(
                    onClick = { viewModel.signInWithGoogle(context, webClientId) },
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

    if (showRestoreDialog) {
        RestoreFanProfileDialog(
            onRestore = { id, pin -> viewModel.restoreFanProfile(id, pin) },
            onDismiss = { showRestoreDialog = false },
        )
    }

    if (showRenameDialog) {
        var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
        var renameErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Update Fan Card Name", color = palette.textPrimary) },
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
                            viewModel.updateFanDisplayName(nameInput).onSuccess {
                                showRenameDialog = false
                                viewModel.showMessage("Fan Card name updated")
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

    if (showChangePinDialog) {
        var currentPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            containerColor = Color(0xFF17171B),
            title = { Text("Fan Card 6-Digit PIN", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                viewModel.regenerateFanPin().onSuccess { generated ->
                                    showChangePinDialog = false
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
                            viewModel.changeFanPin(currentPin, newPin).onSuccess {
                                showChangePinDialog = false
                                viewModel.showMessage("Fan Card PIN changed")
                            }.onFailure { err = it.message }
                        }
                    },
                ) {
                    Text("Change PIN", color = palette.accentBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("Cancel", color = palette.textSecondary) }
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

    if (showDevicesSheet) {
        FanDevicesSheet(
            profile = profile,
            onRemoveDevice = { viewModel.removeFanDevice(it) },
            onDismiss = { showDevicesSheet = false },
        )
    }
}

@Composable
fun RestoreFanProfileDialog(
    onRestore: suspend (String, String) -> Result<LocalFanProfileState>,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()
    var idInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF17171B),
        title = { Text("Restore Fan Card Profile", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter your CT-XXXXXX ID and 6-digit PIN from another device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                OutlinedTextField(
                    value = idInput,
                    onValueChange = { idInput = it.uppercase().take(9); err = null },
                    label = { Text("Fan Card ID (e.g. CT-AB12CD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("restore_fan_id_input"),
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter(Char::isDigit).take(6); err = null },
                    label = { Text("6-Digit PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("restore_fan_pin_input"),
                )
                if (err != null) Text(err!!, color = palette.roseError, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val res = onRestore(idInput, pinInput)
                        busy = false
                        res.onSuccess { onDismiss() }
                            .onFailure { err = it.message ?: "Restore failed." }
                    }
                },
            ) {
                Text("Restore", color = palette.accentBright, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FanDevicesSheet(
    profile: LocalFanProfileState,
    onRemoveDevice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF141418) else Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Active Devices (${profile.devices.size} / 4 Max)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            if (profile.devices.isEmpty()) {
                Text("Only this device is currently linked.", color = palette.textSecondary)
            } else {
                profile.devices.forEach { dev ->
                    val isCurrent = dev.deviceId == profile.deviceId
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(dev.deviceName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    if (isCurrent) StatusPill(label = "THIS DEVICE", color = palette.emerald)
                                }
                                Text("ID: ${dev.deviceId}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            if (!isCurrent) {
                                IconButton(
                                    onClick = { onRemoveDevice(dev.deviceId) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Sign out device", tint = palette.roseError)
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
