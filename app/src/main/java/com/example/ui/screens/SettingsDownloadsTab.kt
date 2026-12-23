package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.GlassChip
import com.example.data.AppUiPreferencesState
import com.example.data.ConnectionsPerFileOption
import com.example.data.DownloadLocationMode
import com.example.data.downloads.CinetraDownloadManager
import com.example.data.downloads.DownloadStorageStats
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDownloadsTabContent(
    wifiOnlyDownloads: Boolean,
    appUiPrefs: AppUiPreferencesState,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleDownloadWithScreenOff: (Boolean) -> Unit,
    onSelectConnectionsPerFile: (ConnectionsPerFileOption) -> Unit,
    onSelectDownloadLocation: (DownloadLocationMode) -> Unit,
    onOpenMyDownloads: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    var stats by remember {
        mutableStateOf(DownloadStorageStats(usedBytes = 0L, availableBytes = 0L, locationLabel = appUiPrefs.downloadLocationMode.label))
    }
    var refreshNonce by remember { mutableStateOf(0) }

    LaunchedEffect(appUiPrefs.downloadLocationMode, refreshNonce) {
        stats = withContext(Dispatchers.IO) {
            CinetraDownloadManager.getInstance(context).computeStorageStats()
        }
    }

    val totalPool = (stats.usedBytes + stats.availableBytes).coerceAtLeast(1L)
    val usedFraction = (stats.usedBytes.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth().testTag("settings_downloads_tab"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Real Storage Bar
        GlassCard(modifier = Modifier.fillMaxWidth().testTag("downloads_storage_card"), accentBorder = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Storage, contentDescription = null, tint = palette.accentBright)
                    Column {
                        Text("Downloads Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text(stats.locationLabel, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                IconButton(
                    onClick = { refreshNonce++ },
                    modifier = Modifier.size(48.dp).testTag("downloads_storage_refresh"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh storage stats", tint = palette.accentBright)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { usedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = palette.accentBright,
                trackColor = palette.trackBackground,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Used: ${formatStorageBytes(stats.usedBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentBright,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Free: ${formatStorageBytes(stats.availableBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary,
                )
            }
        }

        // Network & Screen Off Options
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = palette.accentBright)
                    Column {
                        Text("Download on Wi-Fi only", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text("Pause queued transfers on mobile cellular data", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Switch(
                    checked = wifiOnlyDownloads,
                    onCheckedChange = onToggleWifiOnly,
                    modifier = Modifier.testTag("downloads_wifi_only_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = palette.accentBright)
                    Column {
                        Text("Download with screen off", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text("Keep foreground service active reliably while display sleeps", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Switch(
                    checked = appUiPrefs.downloadWithScreenOff,
                    onCheckedChange = onToggleDownloadWithScreenOff,
                    modifier = Modifier.testTag("downloads_screen_off_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onAccent,
                        checkedTrackColor = palette.accent,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val launched = runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }.isSuccess
                    if (!launched) {
                        val fallback = runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }.isSuccess
                        if (!fallback) onMessage("Open System Settings -> Battery to allow unrestricted background downloads.")
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("downloads_battery_opt_button"),
            ) {
                Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Battery Optimization Settings", color = palette.textPrimary)
            }
        }

        // Connections Per File & Download Location
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Speed, contentDescription = null, tint = palette.accentBright)
                Text("Connections per file", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("Controls concurrent HTTP connections per host in the download engine", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConnectionsPerFileOption.entries.forEach { opt ->
                    GlassChip(
                        selected = appUiPrefs.connectionsPerFile == opt,
                        onClick = { onSelectConnectionsPerFile(opt) },
                        label = opt.label,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = palette.accentBright)
                Text("Download location", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadLocationMode.entries.forEach { loc ->
                    GlassChip(
                        selected = appUiPrefs.downloadLocationMode == loc,
                        onClick = { onSelectDownloadLocation(loc) },
                        label = loc.label,
                    )
                }
            }
        }

        // My Downloads Shortcut
        GlassCard(
            onClick = onOpenMyDownloads,
            modifier = Modifier.fillMaxWidth().testTag("downloads_my_downloads_shortcut"),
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
                ) {
                    Icon(Icons.Default.DownloadForOffline, contentDescription = null, tint = palette.accentBright)
                    Column {
                        Text("My Downloads", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        Text("Manage queued, paused & completed offline videos", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Text("Open", color = palette.accentBright, fontWeight = FontWeight.Bold)
            }
        }
    }
}

internal fun formatStorageBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0L)
    if (b < 1024L) return "$b B"
    val kb = b / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
