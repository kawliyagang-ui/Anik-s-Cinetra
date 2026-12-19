package com.cinetra.admin.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.LoadingView
import com.cinetra.shared.util.M3uParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminLiveSportsScreen(viewModel: AdminViewModel) {
    val context = LocalContext.current
    val liveSportsConfig by viewModel.liveSportsConfig.collectAsStateWithLifecycle()
    val parsedChannels by viewModel.parsedLiveSportsChannels.collectAsStateWithLifecycle()
    val skippedCount by viewModel.liveSportsSkippedCount.collectAsStateWithLifecycle()
    val sourceType by viewModel.liveSportsSourceType.collectAsStateWithLifecycle()
    val isParsing by viewModel.isParsingLiveSports.collectAsStateWithLifecycle()
    val parseError by viewModel.liveSportsParseError.collectAsStateWithLifecycle()

    var urlInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var isPublishing by remember { mutableStateOf(false) }
    var isRemoving by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var fileReadError by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            fileReadError = null
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Could not open selected file.")
                stream.bufferedReader().use { it.readText() }
            }.onSuccess { content ->
                viewModel.parseM3uContent(content, "file")
            }.onFailure { err ->
                fileReadError = "Failed to read file: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    val filteredChannels = remember(parsedChannels, searchQuery) {
        M3uParser.filterChannels(
            channels = parsedChannels,
            query = searchQuery,
        )
    }

    val chunkCountPreview = remember(parsedChannels) {
        if (parsedChannels.isEmpty()) 0 else M3uParser.chunkChannels(parsedChannels).size
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian)
            .statusBarsPadding()
            .testTag("admin_live_sports_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Live Sports Manager",
                color = CinetraColors.GoldStar,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Import an .m3u playlist by file or URL, preview, and publish to Cinetra users.",
                color = CinetraColors.Ash,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Published Status Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Firestore Published Status",
                        color = CinetraColors.Chalk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    val config = liveSportsConfig
                    if (config != null && config.channelCount > 0) {
                        val updatedText = config.updatedAt?.toDate()?.let { date ->
                            SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(date.time))
                        } ?: "Just now"
                        Text(
                            text = "Published: ${config.channelCount} channels (${config.chunksCount} chunk doc(s), source: ${config.sourceType})",
                            color = CinetraColors.Emerald,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = "Updated: $updatedText",
                            color = CinetraColors.Ash,
                            fontSize = 12.sp,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { showRemoveConfirm = true },
                            enabled = !isRemoving && !isPublishing,
                            colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.RoseError),
                            modifier = Modifier.testTag("remove_playlist_button"),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Unpublish playlist", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRemoving) "Removing..." else "Unpublish / Remove Playlist", color = Color.White)
                        }
                    } else {
                        Text(
                            text = "Not published — main app displays empty state.",
                            color = CinetraColors.Amber,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }

        // Import Options Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Import M3U Playlist",
                        color = CinetraColors.Chalk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )

                    Button(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !isParsing && !isPublishing,
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_file_button"),
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = "Pick M3U file", tint = CinetraColors.Obsidian)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select .m3u File from Device", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                    }

                    fileReadError?.let { err ->
                        Text(text = err, color = CinetraColors.RoseError, fontSize = 12.sp)
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Playlist URL (.m3u / .m3u8)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("playlist_url_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CinetraColors.GoldStar,
                            unfocusedBorderColor = CinetraColors.Slate,
                            focusedLabelColor = CinetraColors.GoldStar,
                            cursorColor = CinetraColors.GoldStar,
                            focusedTextColor = CinetraColors.Chalk,
                            unfocusedTextColor = CinetraColors.Chalk,
                        ),
                    )
                    Text(
                        text = "Source URLs are never saved to Firestore (only source type 'url' or 'file').",
                        color = CinetraColors.Slate,
                        fontSize = 11.sp,
                    )
                    OutlinedButton(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                fileReadError = null
                                viewModel.fetchM3uFromUrl(urlInput.trim())
                            }
                        },
                        enabled = !isParsing && !isPublishing && urlInput.isNotBlank(),
                        border = BorderStroke(1.dp, CinetraColors.GoldStar),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fetch_url_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Fetch URL", tint = CinetraColors.GoldStar)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetch Playlist from URL", color = CinetraColors.GoldStar)
                    }
                }
            }
        }

        // Preview & Publish Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Preview Channels (${parsedChannels.size})",
                        color = CinetraColors.GoldStar,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (parsedChannels.isNotEmpty()) {
                        Text(
                            text = "$chunkCountPreview Firestore chunk(s) • Skipped malformed: $skippedCount",
                            color = CinetraColors.Ash,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (parsedChannels.isNotEmpty()) {
                    Button(
                        onClick = {
                            isPublishing = true
                            viewModel.publishLiveSports(parsedChannels, sourceType) { _, _ ->
                                isPublishing = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Emerald),
                        enabled = !isPublishing && !isRemoving,
                        modifier = Modifier.testTag("publish_playlist_button"),
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = "Publish", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPublishing) "Publishing..." else "Publish", color = Color.White)
                    }
                }
            }
        }

        if (parsedChannels.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search parsed channels or groups...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = CinetraColors.GoldStar) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_channels_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinetraColors.GoldStar,
                        unfocusedBorderColor = CinetraColors.Slate,
                        focusedTextColor = CinetraColors.Chalk,
                        unfocusedTextColor = CinetraColors.Chalk,
                    ),
                )
            }
        }

        if (isParsing) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    LoadingView("Parsing M3U playlist...")
                }
            }
        } else if (!parseError.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = parseError.orEmpty(),
                        color = CinetraColors.RoseError,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else if (parsedChannels.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No channels loaded yet. Pick an .m3u file or fetch a URL above.",
                        color = CinetraColors.Ash,
                    )
                }
            }
        } else if (filteredChannels.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    Text("No channels match \"$searchQuery\".", color = CinetraColors.Ash)
                }
            }
        } else {
            items(filteredChannels, key = { it.id }) { channel ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (channel.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(CinetraColors.Obsidian),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(CinetraColors.Obsidian),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.LiveTv, contentDescription = null, tint = CinetraColors.GoldStar)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = channel.name,
                                    color = CinetraColors.Chalk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = CinetraColors.GoldStar.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(4.dp),
                                ) {
                                    Text(
                                        text = channel.groupTitle,
                                        color = CinetraColors.GoldStar,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = channel.streamUrl,
                                color = CinetraColors.Slate,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = CinetraColors.Charcoal,
            title = { Text("Unpublish Live Sports?", color = CinetraColors.Chalk) },
            text = {
                Text(
                    "This deletes live_sports/config and all chunk documents from Firestore so users see the empty state.",
                    color = CinetraColors.Ash,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveConfirm = false
                        isRemoving = true
                        viewModel.removeLiveSports {
                            isRemoving = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.RoseError),
                ) {
                    Text("Unpublish", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) {
                    Text("Cancel", color = CinetraColors.Chalk)
                }
            },
        )
    }
}
