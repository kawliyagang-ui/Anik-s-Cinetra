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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
 * Live Sports Match Centre — all times formatted in Asia/Dhaka.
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
            feedbackBanner = "Notification permission denied — reminders unavailable."
        }
    }

    LaunchedEffect(refreshTrigger) {
        isLoading = true
        val chState = sportsRepo.loadLiveSports()
        if (chState is LiveSportsUiState.Success) {
            publishedChannels = chState.channels
        }
        fixtures = matchesRepo.fetchPublishedMatches()
        isLoading = false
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
                    )
                    Text(
                        text = "All times in Asia/Dhaka",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenChannelFinder,
                    modifier = Modifier.size(48.dp).testTag("match_centre_ask_ai_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = "Find channel with AI",
                        tint = palette.accentBright,
                    )
                }
                IconButton(
                    onClick = { refreshTrigger++ },
                    modifier = Modifier.size(48.dp).testTag("match_centre_refresh_button"),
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
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accent,
                        selectedLabelColor = Color.Black,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("match_tab_${tab.name.lowercase()}"),
                )
            }
        }

        if (!feedbackBanner.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.glassSurface,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = feedbackBanner.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentBright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = palette.accentBright)
                Spacer(modifier = Modifier.height(10.dp))
                Text("Loading published fixtures...", color = palette.textSecondary)
            }
        } else if (tabItems.isEmpty()) {
            EmptyStateView(
                title = "No matches scheduled",
                subtitle = "Published fixtures for ${selectedTab.label} will appear here once added by Admin. Times are always shown in Asia/Dhaka.",
                icon = Icons.Default.SportsSoccer,
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(tabItems, key = { it.fixture.id.ifBlank { it.displayTitle + it.fixture.startTimeEpochMs } }) { item ->
                    val isReminded = item.fixture.id.ifBlank { item.displayTitle } in reminderIds
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = item.phase == MatchPhase.LIVE,
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.fixture.competition.ifBlank { item.fixture.sport.ifBlank { "Live Sports" } },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when (item.phase) {
                                        MatchPhase.LIVE -> Color(0xFFB71C1C)
                                        MatchPhase.UPCOMING -> palette.accent.copy(alpha = 0.22f)
                                        MatchPhase.FINISHED -> palette.glassSurface
                                    },
                                ) {
                                    Text(
                                        text = item.statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.phase == MatchPhase.LIVE) Color.White else palette.accentBright,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = listOf(item.dhakaDateLabel, item.dhakaStartLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accentBright,
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (item.matchedChannel != null) {
                                    val ch = item.matchedChannel
                                    Button(
                                        onClick = {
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
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = Color.Black,
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp).testTag("match_watch_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Watch on ${ch.name}",
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Watch • ${ch.name}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Channel not confirmed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                    )
                                }

                                if (item.canSetReminder) {
                                    OutlinedButton(
                                        onClick = { toggleReminder(item) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp).testTag("match_reminder_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (isReminded) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                            contentDescription = if (isReminded) "Cancel reminder" else "Remind me",
                                            tint = palette.accentBright,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isReminded) "Reminded" else "Remind me",
                                            color = palette.accentBright,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
