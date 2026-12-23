package com.example.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import java.util.Locale

/**
 * In-app update dialog for Cinetra main app releases from GitHub Releases.
 * Never exposes or downloads the Admin APK.
 */
@Composable
fun AppUpdateDialog(
    release: GithubReleaseInfo,
    installedVersion: String,
    downloadState: UpdateDownloadState,
    needsInstallPermission: Boolean,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onLater: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val isDownloading = downloadState is UpdateDownloadState.Downloading ||
        downloadState is UpdateDownloadState.Verifying

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onLater()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        colors = if (palette.isDark) {
                            listOf(Color(0xF516161B), Color(0xF80D0D10))
                        } else {
                            listOf(Color.White.copy(alpha = 0.97f), Color.White.copy(alpha = 0.92f))
                        }
                    )
                )
                .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(24.dp))
                .padding(22.dp)
                .testTag("app_update_dialog"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(1.5.dp, palette.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = "App update available",
                        tint = palette.accentBright,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = "New Update Available",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )

                val sizeText = if (release.apkSize > 0L) " • ${formatApkSize(release.apkSize)}" else ""
                Text(
                    text = "v$installedVersion → v${release.versionName}$sizeText",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accentBright,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("app_update_version_label"),
                )

                if (release.releaseNotes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp, max = 180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.glassSurface)
                            .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                when (downloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = onStartDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinetraColorMath.solidAccentContainer(palette),
                                contentColor = CinetraColorMath.solidAccentContent(palette),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_update_download_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update Now", fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onLater,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_update_later_button"),
                        ) {
                            Text("Later", color = palette.textSecondary)
                        }
                    }

                    is UpdateDownloadState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (downloadState.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = palette.accent,
                                    trackColor = palette.trackBackground,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = palette.accent,
                                    trackColor = palette.trackBackground,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (downloadState.totalBytes > 0L) {
                                        "Downloading ${downloadState.progressPercent}%"
                                    } else {
                                        "Downloading..."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = if (downloadState.totalBytes > 0L) {
                                        "${formatApkSize(downloadState.downloadedBytes)} / ${formatApkSize(downloadState.totalBytes)}"
                                    } else {
                                        formatApkSize(downloadState.downloadedBytes)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                        TextButton(
                            onClick = onCancelDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_update_cancel_button"),
                        ) {
                            Text("Cancel Download", color = palette.roseError)
                        }
                    }

                    is UpdateDownloadState.Verifying -> {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = palette.accent,
                            trackColor = palette.trackBackground,
                        )
                        Text(
                            text = "Verifying update package...",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        if (needsInstallPermission) {
                            Text(
                                text = "Allow \"Install unknown apps\" for Cinetra in Android Settings, then tap Install.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.amber,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = onOpenUnknownSourcesSettings,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.amber,
                                    contentColor = Color.Black,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("app_update_allow_unknown_sources_button"),
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Allow Install Permission", fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = onInstallReadyApk,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinetraColorMath.solidAccentContainer(palette),
                                contentColor = CinetraColorMath.solidAccentContent(palette),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_update_install_button"),
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Update", fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onLater,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_update_later_button"),
                        ) {
                            Text("Later", color = palette.textSecondary)
                        }
                    }

                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.roseError,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onStartDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinetraColorMath.solidAccentContainer(palette),
                                contentColor = CinetraColorMath.solidAccentContent(palette),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_update_retry_button"),
                        ) {
                            Text("Retry Download", fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onLater,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_update_later_button"),
                        ) {
                            Text("Later", color = palette.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppUpdateCheckErrorDialog(
    message: String,
    onRetry: () -> Unit,
    onOpenDownloadPage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        colors = if (palette.isDark) {
                            listOf(Color(0xF516161B), Color(0xF80D0D10))
                        } else {
                            listOf(Color.White.copy(alpha = 0.97f), Color.White.copy(alpha = 0.92f))
                        }
                    )
                )
                .border(1.dp, palette.glassBorderAccent, RoundedCornerShape(24.dp))
                .padding(22.dp)
                .testTag("app_update_error_dialog"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.roseError.copy(alpha = 0.14f))
                        .border(1.5.dp, palette.roseError.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = "Update check unavailable",
                        tint = palette.roseError,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = "Update Check Unavailable",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("app_update_error_message"),
                )

                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CinetraColorMath.solidAccentContainer(palette),
                        contentColor = CinetraColorMath.solidAccentContent(palette),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_check_retry_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Retry", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onOpenDownloadPage,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_open_download_page_button"),
                ) {
                    Icon(
                        Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        tint = palette.accentBright,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Open Download Page",
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentBright,
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("app_update_error_close_button"),
                ) {
                    Text("Close", color = palette.textSecondary)
                }
            }
        }
    }
}

internal fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}
