package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.SportsMatchFixture
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.example.R
import com.example.data.LiveSportsRepository
import com.example.data.LiveSportsUiState
import com.example.player.UniversalPlaybackItem
import com.example.sports.MatchPhase
import com.example.sports.MatchReminderManager
import com.example.sports.MatchTab
import com.example.sports.ResolvedMatchItem
import com.example.sports.SportsMatchCentreLogic
import com.example.sports.SportsMatchesRepository
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Live Sports Match Centre — all labels in English, all times in Asia/Dhaka.
 * Reads ONLY Admin-published `live_sports_matches` and published `live_sports` channels.
 * Honest empty state ("No matches scheduled") — never invents fixtures, scores, or channels.
 */
@Composable
fun MatchCentreScreen(
    onPlayChannel: (UniversalPlaybackItem) -> Unit,
    onOpenChannelFinder: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val palette = CinetraTheme.palette
    val databaseId = remember {
        runCatching { context.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    }
    val db = remember(databaseId) {
        runCatching {
            if (databaseId.isNotEmpty()) FirebaseFirestore.getInstance(databaseId) else null
        }.getOrNull()
    }
    val matchesRepo = remember(db) { SportsMatchesRepository(db) }
    val sportsRepo = remember(db, databaseId) { LiveSportsRepository(db, context, databaseId) }
    val reminderManager = remember(context) { MatchReminderManager(context) }

    var selectedTab by remember { mutableStateOf(MatchTab.LIVE_NOW) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var fixtures by remember { mutableStateOf<List<SportsMatchFixture>>(emptyList()) }
    var publishedChannels by remember { mutableStateOf<List<LiveSportsChannel>>(sportsRepo.loadCachedChannels()) }
    var reminderIds by remember { mutableStateOf(reminderManager.savedIds()) }
    var pendingReminderItem by remember { mutableStateOf<ResolvedMatchItem?>(null) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingReminderItem
        pendingReminderItem = null
        if (granted && pending != null) {
            if (reminderManager.scheduleReminder(pending)) {
                reminderIds = reminderManager.savedIds()
                feedbackBanner = "Reminder set for ${pending.displayTitle} (${pending.dhakaStartLabel})."
            }
        } else if (!granted) {
            feedbackBanner = "Notification permission denied. Reminders are unavailable."
        }
    }

    LaunchedEffect(refreshTrigger) {
        isLoading = true
        loadError = null
        try {
            val chState = sportsRepo.loadLiveSports()
            if (chState is LiveSportsUiState.Success) {
                publishedChannels = chState.channels
            }
            fixtures = matchesRepo.fetchPublishedMatches()
        } catch (_: Exception) {
            loadError = "Unable to load matches right now. Please try again."
        } finally {
            isLoading = false
        }
    }

    val resolvedItems = remember(fixtures, publishedChannels, refreshTrigger) {
        SportsMatchCentreLogic.resolveFixtures(
            fixtures = fixtures,
            publishedChannels = publishedChannels,
            nowMs = System.currentTimeMillis(),
        )
    }

    val tabItems = remember(resolvedItems, selectedTab) {
        SportsMatchCentreLogic.filterForTab(resolvedItems, selectedTab)
    }

    fun toggleReminder(item: ResolvedMatchItem) {
        val matchId = item.fixture.id.ifBlank { item.displayTitle }
        if (matchId in reminderIds) {
            reminderManager.cancelReminder(matchId)
            reminderIds = reminderManager.savedIds()
            feedbackBanner = "Reminder cancelled for ${item.displayTitle}."
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingReminderItem = item
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        val scheduled = reminderManager.scheduleReminder(item)
        if (scheduled) {
            reminderIds = reminderManager.savedIds()
            feedbackBanner = "Reminder set 15 min before ${item.displayTitle} (${item.dhakaStartLabel})."
        } else {
            feedbackBanner = "Match has already started or time is TBA."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("match_centre_screen"),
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
                        .testTag("match_centre_back_button"),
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
                        text = "Match Centre",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "All times in Asia/Dhaka",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenChannelFinder,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("match_centre_ask_ai_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = "Find channel with AI",
                        tint = palette.accentBright,
                    )
                }
                IconButton(
                    onClick = { refreshTrigger++ },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("match_centre_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh matches",
                        tint = palette.accentBright,
                    )
                }
            }
        }

        // Tabs: Live Now / Today / Upcoming / Channel
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(MatchTab.entries) { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = {
                        Text(
                            text = tab.label,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.glassSurface,
                        labelColor = palette.textPrimary,
                        selectedContainerColor = palette.accent,
                        selectedLabelColor = palette.onAccent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedTab == tab,
                        borderColor = palette.glassBorder,
                        selectedBorderColor = palette.accentBright,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("match_tab_${tab.name.lowercase()}"),
                )
            }
        }

        if (!feedbackBanner.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.glassSurface,
                border = BorderStroke(1.dp, palette.glassBorderAccent),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = feedbackBanner.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentBright,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = palette.accentBright)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Loading matches...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            !loadError.isNullOrBlank() && tabItems.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { refreshTrigger++ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("match_centre_retry_button"),
                    ) {
                        Text(
                            text = "Retry",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            tabItems.isEmpty() -> {
                EmptyStateView(
                    title = "No matches scheduled",
                    subtitle = "Published fixtures for ${selectedTab.label} will appear here once added. All times are shown in Asia/Dhaka.",
                    icon = Icons.Default.SportsSoccer,
                )
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = tabItems,
                        key = { it.fixture.id.ifBlank { it.displayTitle + it.fixture.startTimeEpochMs } },
                    ) { item ->
                        val isReminded = item.fixture.id.ifBlank { item.displayTitle } in reminderIds
                        MatchFixtureCard(
                            item = item,
                            isReminded = isReminded,
                            onWatchChannel = { ch ->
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
                            onToggleReminder = { toggleReminder(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchFixtureCard(
    item: ResolvedMatchItem,
    isReminded: Boolean,
    onWatchChannel: (LiveSportsChannel) -> Unit,
    onToggleReminder: () -> Unit,
) {
    val palette = CinetraTheme.palette
    val metaLabel = listOf(
        item.fixture.competition.trim(),
        item.fixture.sport.trim(),
    ).filter { it.isNotBlank() }.distinct().joinToString(" • ").ifBlank { "Live Sports" }

    val statusText = when {
        item.phase == MatchPhase.LIVE -> "LIVE"
        item.phase == MatchPhase.UPCOMING && item.isTodayInDhaka -> "Today"
        else -> item.statusLabel
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = item.phase == MatchPhase.LIVE,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Top metadata row: competition + sport and tidy gold status chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = metaLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when (item.phase) {
                        MatchPhase.LIVE -> palette.accent
                        MatchPhase.UPCOMING -> palette.accent.copy(alpha = 0.18f)
                        MatchPhase.FINISHED -> palette.glassSurface
                    },
                    border = if (item.phase == MatchPhase.UPCOMING) {
                        BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
                    } else null,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (item.phase == MatchPhase.LIVE) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.onAccent)
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when (item.phase) {
                                MatchPhase.LIVE -> palette.onAccent
                                MatchPhase.UPCOMING -> palette.accentBright
                                MatchPhase.FINISHED -> palette.textSecondary
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Match title / teams
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Asia/Dhaka date & start time
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Match start time",
                    tint = palette.accentBright,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = listOf(item.dhakaDateLabel, item.dhakaStartLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.accentBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Channel row (never invents channel or shows stream URL)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.LiveTv,
                    contentDescription = "Broadcast channel",
                    tint = if (item.matchedChannel != null) palette.textPrimary else palette.textMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = item.matchedChannel?.name ?: "Channel not confirmed",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.matchedChannel != null) palette.textPrimary else palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val hasWatch = item.matchedChannel != null
            val hasReminder = item.canSetReminder
            if (hasWatch || hasReminder) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasWatch) {
                        val ch = item.matchedChannel!!
                        Button(
                            onClick = { onWatchChannel(ch) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("match_watch_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Watch on ${ch.name}",
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Watch",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (hasReminder) {
                        OutlinedButton(
                            onClick = onToggleReminder,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isReminded) {
                                    palette.accent.copy(alpha = 0.16f)
                                } else {
                                    palette.glassSurface
                                },
                                contentColor = palette.accentBright,
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isReminded) palette.accentBright else palette.glassBorderAccent,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("match_reminder_button"),
                        ) {
                            Icon(
                                imageVector = if (isReminded) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Default.NotificationsNone
                                },
                                contentDescription = if (isReminded) "Cancel reminder" else "Remind me",
                                tint = palette.accentBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isReminded) "Reminder set" else "Remind me",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentBright,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
