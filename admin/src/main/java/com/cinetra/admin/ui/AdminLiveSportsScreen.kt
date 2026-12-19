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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.cinetra.admin.viewmodel.LiveSportsPublishLogic
import com.cinetra.admin.viewmodel.LiveSportsPublishState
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
    val liveSportsConfigError by viewModel.liveSportsConfigError.collectAsStateWithLifecycle()
    val publishState by viewModel.liveSportsPublishState.collectAsStateWithLifecycle()
    val isRemoving by viewModel.isRemovingLiveSports.collectAsStateWithLifecycle()
    val removeError by viewModel.liveSportsRemoveError.collectAsStateWithLifecycle()
    val parsedChannels by viewModel.parsedLiveSportsChannels.collectAsStateWithLifecycle()
    val skippedCount by viewModel.liveSportsSkippedCount.collectAsStateWithLifecycle()
    val sourceType by viewModel.liveSportsSourceType.collectAsStateWithLifecycle()
    val isParsing by viewModel.isParsingLiveSports.collectAsStateWithLifecycle()
    val parseError by viewModel.liveSportsParseError.collectAsStateWithLifecycle()

    val isPublishing = publishState is LiveSportsPublishState.Publishing
    var urlInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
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
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("remove_playlist_button"),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Unpublish playlist", tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRemoving) "Removing..." else "Unpublish / Remove Playlist", color = Color.White)
                        }
                    } else if (!liveSportsConfigError.isNullOrBlank()) {
                        Text(
                            text = "Could not load published status: ${liveSportsConfigError.orEmpty()}",
                            color = CinetraColors.RoseError,
                            fontSize = 13.sp,
                            modifier = Modifier.testTag("live_sports_config_error"),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { viewModel.retryAllSync() },
                            border = BorderStroke(1.dp, CinetraColors.GoldStar),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("live_sports_config_retry_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Retry status load", tint = CinetraColors.GoldStar)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry Status", color = CinetraColors.GoldStar)
                        }
                    } else {
                        Text(
                            text = "Not published — main app displays empty state.",
                            color = CinetraColors.Amber,
                            fontSize = 14.sp,
                        )
                    }
                    if (!removeError.isNullOrBlank()) {
                        Text(
                            text = removeError.orEmpty(),
                            color = CinetraColors.RoseError,
                            fontSize = 12.sp,
                            modifier = Modifier.testTag("live_sports_remove_error"),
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
                            viewModel.publishLiveSports(parsedChannels, sourceType)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.Emerald),
                        enabled = !isPublishing && !isRemoving,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("publish_playlist_button"),
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = "Publish", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        val btnLabel = when (val st = publishState) {
                            is LiveSportsPublishState.Publishing ->
                                if (st.totalChunks > 0 && st.currentChunk > 0) "Chunk ${st.currentChunk}/${st.totalChunks}..."
                                else "Publishing..."
                            else -> "Publish"
                        }
                        Text(btnLabel, color = Color.White)
                    }
                }
            }
        }

        // Live Publish Progress / Result / Error Banner
        when (val st = publishState) {
            is LiveSportsPublishState.Publishing -> {
                item(key = "publish_progress_banner") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_progress_card"),
                        colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                        border = BorderStroke(1.dp, CinetraColors.GoldStar.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = LiveSportsPublishLogic.formatProgressLabel(st),
                                color = CinetraColors.GoldStar,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            LinearProgressIndicator(
                                progress = { st.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = CinetraColors.GoldStar,
                                trackColor = CinetraColors.Obsidian,
                            )
                        }
                    }
                }
            }

            is LiveSportsPublishState.Success -> {
                item(key = "publish_success_banner") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_success_card"),
                        colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                        border = BorderStroke(1.dp, CinetraColors.Emerald.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Published", tint = CinetraColors.Emerald)
                                Text(
                                    text = "Published ${st.channelCount} channels (${st.chunksCount} chunk doc(s))",
                                    color = CinetraColors.Emerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                            if (st.staleDeletedCount > 0) {
                                Text(
                                    text = "Cleaned up ${st.staleDeletedCount} old chunk doc(s).",
                                    color = CinetraColors.Ash,
                                    fontSize = 12.sp,
                                )
                            }
                            st.warning?.let { warn ->
                                Text(text = warn, color = CinetraColors.Amber, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            is LiveSportsPublishState.Error -> {
                item(key = "publish_error_banner") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_error_card"),
                        colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                        border = BorderStroke(1.dp, CinetraColors.RoseError.copy(alpha = 0.8f)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = "Publish failed",
                                    tint = CinetraColors.RoseError,
                                )
                                Text(
                                    text = st.message,
                                    color = CinetraColors.RoseError,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            if (st.canRetry && parsedChannels.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.publishLiveSports(parsedChannels, sourceType) },
                                    border = BorderStroke(1.dp, CinetraColors.GoldStar),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("retry_publish_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retry publish", tint = CinetraColors.GoldStar)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Publish", color = CinetraColors.GoldStar)
                                }
                            }
                        }
                    }
                }
            }

            LiveSportsPublishState.Idle -> Unit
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
                    modifier = Modifier.fillMaxWidth().testTag("live_sports_parse_error_card"),
                    colors = CardDefaults.cardColors(containerColor = CinetraColors.Charcoal),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = parseError.orEmpty(),
                            color = CinetraColors.RoseError,
                            fontWeight = FontWeight.Medium,
                        )
                        if (urlInput.isNotBlank()) {
                            OutlinedButton(
                                onClick = { viewModel.fetchM3uFromUrl(urlInput.trim()) },
                                border = BorderStroke(1.dp, CinetraColors.GoldStar),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("live_sports_parse_retry_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Retry fetch", tint = CinetraColors.GoldStar)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Fetch", color = CinetraColors.GoldStar)
                            }
                        }
                    }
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
                        viewModel.removeLiveSports()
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
