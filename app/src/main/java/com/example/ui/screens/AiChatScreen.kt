package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.example.R
import com.example.ai.AiChannelMatcher
import com.example.ai.AiChatTurn
import com.example.ai.AiLocalStore
import com.example.ai.AiMatchedChannelRef
import com.example.ai.AiProxyClient
import com.example.ai.AiResult
import com.example.ai.AiSuggestedTitleRef
import com.example.ai.SafeCatalogSummary
import com.example.data.LiveSportsRepository
import com.example.player.UniversalPlaybackItem
import com.cinetra.shared.util.UiState
import com.example.viewmodel.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AiChatMode(val label: String) {
    ASSISTANT("AI Chat"),
    CHANNEL_FINDER("Channel Finder"),
}

private data class DisplayChatMessage(
    val isUser: Boolean,
    val text: String,
    val titles: List<AiSuggestedTitleRef> = emptyList(),
    val channels: List<LiveSportsChannel> = emptyList(),
    val isWarning: Boolean = false,
)

/**
 * Gold-on-dark AI Chat Assistant + AI Channel Finder.
 * Grounded strictly in existing catalogue & published Live Sports channel names/groups (never streamUrl).
 */
@Composable
fun AiChatScreen(
    viewModel: MainViewModel,
    initialMode: AiChatMode = AiChatMode.ASSISTANT,
    onOpenMovie: (Movie) -> Unit,
    onOpenTv: (TvSeries) -> Unit,
    onPlayChannel: (UniversalPlaybackItem) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val providerSettings by viewModel.providerSettings.collectAsStateWithLifecycle()
    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val tvState by viewModel.tvSeriesState.collectAsStateWithLifecycle()
    val tmdb by viewModel.tmdbState.collectAsStateWithLifecycle()

    val aiClient = remember(context) { AiProxyClient(AiLocalStore(context)) }
    val databaseId = remember {
        runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    }
    val sportsRepo = remember(databaseId) {
        val db = runCatching {
            if (databaseId.isNotEmpty()) FirebaseFirestore.getInstance(databaseId) else null
        }.getOrNull()
        LiveSportsRepository(db, context, databaseId)
    }

    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var quotaState by remember(providerSettings.ai_daily_limit) {
        mutableStateOf(aiClient.currentQuota(providerSettings))
    }
    var publishedChannels by remember { mutableStateOf<List<LiveSportsChannel>>(sportsRepo.loadCachedChannels()) }

    LaunchedEffect(sportsRepo) {
        val latest = sportsRepo.loadLiveSports()
        if (latest is com.example.data.LiveSportsUiState.Success) {
            publishedChannels = latest.channels
        }
    }

    val firestoreMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val firestoreTv = (tvState as? UiState.Success)?.data.orEmpty()
    val genreMap = remember(tmdb.genres) { tmdb.genres.associate { it.id to it.name } }

    val catalogMovies = remember(firestoreMovies, tmdb.trendingMovies, tmdb.popularMovies, genreMap) {
        (firestoreMovies +
            tmdb.trendingMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) } +
            tmdb.popularMovies.map { viewModel.tmdbDtoToMovie(it, genreMap) })
            .distinctBy { it.tmdbId?.takeIf { id -> id > 0L } ?: it.title.hashCode().toLong() }
    }
    val catalogTv = remember(firestoreTv, tmdb.trendingTv, genreMap) {
        (firestoreTv + tmdb.trendingTv.map { viewModel.tmdbDtoToTv(it, genreMap) })
            .distinctBy { it.tmdbId?.takeIf { id -> id > 0L } ?: it.title.hashCode().toLong() }
    }

    val safeCatalogSummaries = remember(catalogMovies, catalogTv) {
        val m = catalogMovies.take(25).map {
            SafeCatalogSummary(
                id = (it.tmdbId ?: 0L).toInt(),
                mediaType = "movie",
                title = it.title,
                genres = it.genres.joinToString(", "),
                year = it.releaseDate.take(4),
            )
        }
        val t = catalogTv.take(15).map {
            SafeCatalogSummary(
                id = (it.tmdbId ?: 0L).toInt(),
                mediaType = "tv",
                title = it.title,
                genres = it.genres.joinToString(", "),
                year = it.firstAirDate.take(4),
            )
        }
        m + t
    }

    val messages = remember { mutableStateListOf<DisplayChatMessage>() }
    val historyTurns = remember { mutableStateListOf<AiChatTurn>() }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasImeVisible by remember { mutableStateOf(isImeVisible) }

    suspend fun scrollToLatestMessage() {
        if (messages.isEmpty()) return
        val targetIndex = (messages.size + (if (isSending) 1 else 0) - 1).coerceAtLeast(0)
        listState.animateScrollToItem(targetIndex)
        val layoutInfo = listState.layoutInfo
        val targetInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        if (targetInfo != null) {
            val overflow = (targetInfo.offset + targetInfo.size + layoutInfo.afterContentPadding) - layoutInfo.viewportEndOffset
            if (overflow > 0) {
                listState.scrollBy(overflow.toFloat())
            }
        }
    }

    LaunchedEffect(messages.size, isSending) {
        if (messages.isNotEmpty()) {
            scrollToLatestMessage()
        }
    }

    LaunchedEffect(isImeVisible) {
        val justOpened = isImeVisible && !wasImeVisible
        wasImeVisible = isImeVisible
        if (justOpened && messages.isNotEmpty()) {
            scrollToLatestMessage()
            delay(250L)
            if (!listState.isScrollInProgress && messages.isNotEmpty()) {
                scrollToLatestMessage()
            }
        }
    }

    val proxyConfigured = aiClient.isConfigured(providerSettings)

    val suggestions = remember(mode) {
        if (mode == AiChatMode.CHANNEL_FINDER) {
            listOf("cricket kon channel e?", "football live channel", "T Sports", "Star Sports")
        } else {
            listOf(
                "ekta bhalo action movie dao",
                "সেরা থ্রিলার সিরিজ সাজেস্ট করো",
                "cricket kon channel e?",
                "short sci-fi movie recommendations",
            )
        }
    }

    fun resolveChannelRefs(refs: List<AiMatchedChannelRef>): List<LiveSportsChannel> =
        refs.mapNotNull { ref ->
            AiChannelMatcher.matchConfident(ref.name, publishedChannels)
        }.distinctBy { it.id.ifBlank { it.name } }

    fun openSuggestedTitle(ref: AiSuggestedTitleRef) {
        if (ref.mediaType == "tv") {
            val found = catalogTv.firstOrNull { (ref.id > 0 && it.tmdbId == ref.id.toLong()) || it.title.equals(ref.title, ignoreCase = true) }
            if (found != null) onOpenTv(found)
        } else {
            val found = catalogMovies.firstOrNull { (ref.id > 0 && it.tmdbId == ref.id.toLong()) || it.title.equals(ref.title, ignoreCase = true) }
            if (found != null) onOpenMovie(found)
        }
    }

    fun submitQuery(rawQuery: String) {
        val text = rawQuery.trim()
        if (text.isBlank() || isSending) return
        inputText = ""
        messages.add(DisplayChatMessage(isUser = true, text = text))
        isSending = true

        scope.launch {
            if (mode == AiChatMode.CHANNEL_FINDER) {
                if (!proxyConfigured) {
                    val localMatches = AiChannelMatcher.findSimilarLocal(text, publishedChannels)
                    messages.add(
                        DisplayChatMessage(
                            isUser = false,
                            text = if (localMatches.isNotEmpty()) {
                                "AI unavailable — showing matching published channels by name/group:"
                            } else {
                                "AI unavailable and no confident published channel matched \"$text\"."
                            },
                            channels = localMatches,
                            isWarning = true,
                        )
                    )
                } else {
                    when (val res = aiClient.findChannels(text, publishedChannels, providerSettings)) {
                        is AiResult.Success -> {
                            res.quota?.let { quotaState = it }
                            val matched = resolveChannelRefs(res.data.matchedChannels)
                            val fallbackNote = if (matched.isEmpty()) {
                                res.data.note.ifBlank { "No confident published channel matched \"$text\"." }
                            } else ""
                            messages.add(
                                DisplayChatMessage(
                                    isUser = false,
                                    text = listOf(res.data.reply, fallbackNote).filter { it.isNotBlank() }.joinToString("\n"),
                                    channels = matched,
                                )
                            )
                        }
                        is AiResult.LimitReached -> {
                            quotaState = res.quota
                            val local = AiChannelMatcher.findSimilarLocal(text, publishedChannels)
                            messages.add(
                                DisplayChatMessage(
                                    isUser = false,
                                    text = res.message,
                                    channels = local,
                                    isWarning = true,
                                )
                            )
                        }
                        is AiResult.Unavailable -> {
                            val local = AiChannelMatcher.findSimilarLocal(text, publishedChannels)
                            messages.add(
                                DisplayChatMessage(
                                    isUser = false,
                                    text = "${res.reason}\n${if (local.isNotEmpty()) "Closest published channels:" else "No similar published channels found."}",
                                    channels = local,
                                    isWarning = true,
                                )
                            )
                        }
                        is AiResult.Error -> {
                            res.quota?.let { quotaState = it }
                            messages.add(DisplayChatMessage(isUser = false, text = res.message, isWarning = true))
                        }
                    }
                }
            } else {
                historyTurns.add(AiChatTurn(role = "user", text = text))
                when (val res = aiClient.sendChat(
                    message = text,
                    history = historyTurns.dropLast(1),
                    catalog = safeCatalogSummaries,
                    publishedChannels = publishedChannels,
                    settings = providerSettings,
                )) {
                    is AiResult.Success -> {
                        res.quota?.let { quotaState = it }
                        val resolvedChannels = resolveChannelRefs(res.data.suggestedChannels)
                        val replyText = res.data.reply.ifBlank { "Here are suggestions from Cinetra." }
                        historyTurns.add(AiChatTurn(role = "assistant", text = replyText))
                        messages.add(
                            DisplayChatMessage(
                                isUser = false,
                                text = replyText,
                                titles = res.data.suggestedTitles,
                                channels = resolvedChannels,
                            )
                        )
                    }
                    is AiResult.LimitReached -> {
                        quotaState = res.quota
                        messages.add(DisplayChatMessage(isUser = false, text = res.message, isWarning = true))
                    }
                    is AiResult.Unavailable -> {
                        val localCh = AiChannelMatcher.findSimilarLocal(text, publishedChannels, maxResults = 4)
                        messages.add(
                            DisplayChatMessage(
                                isUser = false,
                                text = res.reason,
                                channels = localCh,
                                isWarning = true,
                            )
                        )
                    }
                    is AiResult.Error -> {
                        res.quota?.let { quotaState = it }
                        messages.add(DisplayChatMessage(isUser = false, text = res.message, isWarning = true))
                    }
                }
            }
            isSending = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("ai_chat_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .border(1.dp, palette.glassBorder, CircleShape)
                        .testTag("ai_chat_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Cinetra AI",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentBright,
                    )
                    Text(
                        text = if (proxyConfigured) "Bangla • Banglish • English" else "AI unavailable — local mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.glassSurface,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("ai_quota_badge"),
            ) {
                Text(
                    text = "${quotaState.used}/${quotaState.limit}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (quotaState.isReached) MaterialTheme.colorScheme.error else palette.accentBright,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Mode Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AiChatMode.entries.forEach { m ->
                val selected = mode == m
                FilterChip(
                    selected = selected,
                    onClick = { mode = m },
                    label = { Text(m.label) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (m == AiChatMode.ASSISTANT) Icons.Default.AutoAwesome else Icons.Default.LiveTv,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accent,
                        selectedLabelColor = Color.Black,
                        selectedLeadingIconColor = Color.Black,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("ai_mode_${m.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Suggested prompts (collapse while keyboard is open so messages & input stay clear)
        AnimatedVisibility(visible = !isImeVisible) {
            Column {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(suggestions) { chip ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = palette.glassSurface,
                            border = BorderStroke(1.dp, palette.glassBorderAccent),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { submitQuery(chip) },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = chip,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentBright,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Messages + pinned bottom input bar (single non-doubled bottom inset)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .consumeWindowInsets(WindowInsets.navigationBars)
                .imePadding(),
        ) {
            // Conversation list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
            ) {
            if (messages.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (mode == AiChatMode.CHANNEL_FINDER) {
                                    "Ask which published Live Sports channel matches a sport or channel name."
                                } else {
                                    "Ask for movie/TV picks or Live Sports channels in Bangla, Banglish, or English."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Daily limit: ${quotaState.limit} requests (resets at midnight Asia/Dhaka). Stream URLs are never sent or displayed here.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }

            items(messages) { msg ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (msg.isUser) palette.accent.copy(alpha = 0.2f) else palette.glassSurface,
                        border = BorderStroke(
                            1.dp,
                            if (msg.isWarning) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            else if (msg.isUser) palette.accent.copy(alpha = 0.6f)
                            else palette.glassBorder,
                        ),
                        modifier = Modifier.fillMaxWidth(0.92f),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )

                            if (msg.titles.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                msg.titles.forEach { ref ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .height(48.dp)
                                            .clickable { openSuggestedTitle(ref) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Movie,
                                                contentDescription = null,
                                                tint = palette.accentBright,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = ref.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = if (ref.mediaType == "tv") "TV" else "MOVIE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.accentBright,
                                            )
                                        }
                                    }
                                }
                            }

                            if (msg.channels.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                msg.channels.forEach { ch ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .height(48.dp)
                                            .clickable {
                                                onPlayChannel(
                                                    UniversalPlaybackItem(
                                                        playbackId = ch.id,
                                                        uri = Uri.parse(ch.streamUrl),
                                                        title = ch.name,
                                                        subtitle = ch.groupTitle,
                                                        posterUrl = ch.logoUrl,
                                                        isLocalOffline = false,
                                                        mediaType = "live_sports",
                                                    )
                                                )
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LiveTv,
                                                contentDescription = null,
                                                tint = palette.accentBright,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ch.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = ch.groupTitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.textSecondary,
                                                    maxLines = 1,
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Watch ${ch.name}",
                                                tint = palette.accentBright,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isSending) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.accentBright,
                        )
                        Text(
                            text = "Thinking...",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // Input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        if (mode == AiChatMode.CHANNEL_FINDER) "Ask: cricket kon channel e?" else "Ask in Bangla / Banglish / English",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentBright,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_chat_input"),
            )
            IconButton(
                onClick = { submitQuery(inputText) },
                enabled = inputText.isNotBlank() && !isSending,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (inputText.isNotBlank() && !isSending) palette.accent else palette.glassSurface)
                    .testTag("ai_chat_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send AI message",
                    tint = if (inputText.isNotBlank() && !isSending) Color.Black else palette.textSecondary,
                )
            }
        }
        }
    }
}
