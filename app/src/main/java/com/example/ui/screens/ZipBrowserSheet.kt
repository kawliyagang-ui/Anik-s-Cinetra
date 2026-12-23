package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.example.data.LocalZipFileSummary
import com.example.data.ZipArchiveBrowser
import com.example.data.ZipVideoEntry
import com.example.player.UniversalPlaybackItem
import com.example.viewmodel.MainViewModel
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipBrowserSheet(
    viewModel: MainViewModel,
    onLaunchPlayback: (UniversalPlaybackItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var scannedZips by remember { mutableStateOf<List<LocalZipFileSummary>>(emptyList()) }
    var selectedZipUri by remember { mutableStateOf<Uri?>(null) }
    var selectedZipName by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<ZipVideoEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var extractingEntry by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        scannedZips = ZipArchiveBrowser.scanDeviceDownloadZips()
    }

    fun openZipForInspection(uri: Uri) {
        isLoading = true
        errorMessage = null
        scope.launch {
            ZipArchiveBrowser.inspectZipUri(context, uri).onSuccess { (name, list) ->
                selectedZipUri = uri
                selectedZipName = name
                entries = list
                if (list.isEmpty()) {
                    errorMessage = "No playable video files found inside $name."
                }
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to read ZIP archive."
            }
            isLoading = false
        }
    }

    val pickZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            openZipForInspection(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xFF141418) else Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("zip_browser_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedZipUri == null) "Local ZIP Browser" else selectedZipName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Local archives only — inspect and extract video into Cinetra Player",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                if (selectedZipUri != null) {
                    TextButton(
                        onClick = {
                            selectedZipUri = null
                            entries = emptyList()
                            errorMessage = null
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("All ZIPs", color = palette.accentBright)
                    }
                }
            }

            Button(
                onClick = {
                    pickZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinetraColorMath.solidAccentContainer(palette),
                    contentColor = CinetraColorMath.solidAccentContent(palette),
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("zip_pick_saf_button"),
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Choose Local .zip File", fontWeight = FontWeight.Bold)
            }

            if (isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                    Text("Inspecting local archive...", color = palette.textSecondary)
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(errorMessage!!, style = MaterialTheme.typography.bodySmall, color = palette.roseError)
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectedZipUri == null) {
                    if (scannedZips.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No .zip Found in Downloads",
                                subtitle = "Tap \"Choose Local .zip File\" above to browse any ZIP archive stored on your device.",
                                icon = Icons.Default.FolderZip,
                            )
                        }
                    } else {
                        items(scannedZips, key = { it.uriString }) { zip ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { openZipForInspection(Uri.parse(zip.uriString)) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = palette.accentBright)
                                        Column {
                                            Text(zip.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(formatZipBytes(zip.sizeBytes), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                    }
                                    StatusPill(label = "OPEN", color = palette.accent)
                                }
                            }
                        }
                    }
                } else {
                    items(entries, key = { it.entryName }) { entry ->
                        val isExtracting = extractingEntry == entry.entryName
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val targetUri = selectedZipUri ?: return@GlassCard
                                if (extractingEntry == null) {
                                    extractingEntry = entry.entryName
                                    errorMessage = null
                                    scope.launch {
                                        viewModel.extractZipEntryForPlayback(context, targetUri, entry)
                                            .onSuccess { playbackItem ->
                                                extractingEntry = null
                                                onDismiss()
                                                onLaunchPlayback(playbackItem)
                                            }
                                            .onFailure { err ->
                                                extractingEntry = null
                                                errorMessage = err.message ?: "Extraction failed."
                                            }
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.displayName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val sizeLabel = if (entry.uncompressedBytes > 0L) formatZipBytes(entry.uncompressedBytes) else "Unknown size"
                                    Text("${entry.extension.uppercase(Locale.US)} • $sizeLabel", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                                if (isExtracting) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Extract & Play", tint = palette.accentBright)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatZipBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
