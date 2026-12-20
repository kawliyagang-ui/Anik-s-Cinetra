package com.cinetra.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.admin.viewmodel.AdminFanCardUserItem
import com.cinetra.admin.viewmodel.AdminVerificationState
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.admin.viewmodel.FanCardUserSortOrder
import com.cinetra.admin.viewmodel.FanCardUsersLogic
import com.cinetra.admin.viewmodel.FanUsersUiState
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FanCardUsersPane(viewModel: AdminViewModel) {
    val verification by viewModel.verificationState.collectAsStateWithLifecycle()
    val currentUser = Firebase.auth.currentUser
    val isSignedInAdmin = verification is AdminVerificationState.Authorized && currentUser != null

    if (!isSignedInAdmin) {
        val statusMessage = when {
            currentUser == null -> "Not signed in. Sign in with your verified administrator account (admincinetra@gmail.com) to inspect Fan Card user profiles."
            verification is AdminVerificationState.Checking -> "Verifying administrator privileges for ${currentUser.email.orEmpty()}..."
            verification is AdminVerificationState.Unauthorized -> (verification as AdminVerificationState.Unauthorized).reason
            else -> "Only verified administrators (admincinetra@gmail.com) can inspect Fan Card user profiles."
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinetraColors.Obsidian)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier.widthIn(max = 460.dp).testTag("fan_users_access_denied"),
                accentBorder = true,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.GppBad,
                        contentDescription = "Access Denied",
                        tint = CinetraColors.RoseError,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = if (currentUser == null) "Admin Sign-In Required" else "Access Denied",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = CinetraColors.Chalk,
                    )
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CinetraColors.Ash,
                        textAlign = TextAlign.Center,
                    )
                    if (verification is AdminVerificationState.Unauthorized) {
                        Button(
                            onClick = { viewModel.verifyAccess(forceTokenRefresh = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                            modifier = Modifier.testTag("admin_reverify_button"),
                        ) {
                            Text("Re-Verify Admin Privileges", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    LaunchedEffect(currentUser.uid, verification) {
        viewModel.loadFanCardUsers(forceTokenRefresh = false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.loadFanCardUsers(forceTokenRefresh = false)
    }

    val fanUsersState by viewModel.fanUsersState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingFanCardUsers.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(FanCardUserSortOrder.NEWEST_FIRST) }
    var selectedUser by remember { mutableStateOf<AdminFanCardUserItem?>(null) }
    val focusManager = LocalFocusManager.current

    val allUsers = (fanUsersState as? FanUsersUiState.Success)?.users.orEmpty()
    val filteredUsers = remember(allUsers, searchQuery, sortOrder) {
        FanCardUsersLogic.filterAndSort(
            users = allUsers,
            query = searchQuery,
            sortOrder = sortOrder,
        )
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refreshFanCardUsers,
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fan Card Users",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = CinetraColors.Chalk,
                        )
                        Text(
                            text = when (val st = fanUsersState) {
                                FanUsersUiState.Loading -> "Loading profiles from server..."
                                is FanUsersUiState.Error -> "Error loading profiles"
                                is FanUsersUiState.Success -> FanCardUsersLogic.formatCountSummary(
                                    totalCount = st.users.size,
                                    filteredCount = filteredUsers.size,
                                    query = searchQuery,
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = CinetraColors.Ash,
                            modifier = Modifier.testTag("fan_users_total_count"),
                        )
                        currentUser.email?.takeIf { it.isNotBlank() }?.let { adminEmail ->
                            Text(
                                text = "Admin: $adminEmail",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinetraColors.Slate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill(
                            label = when (fanUsersState) {
                                is FanUsersUiState.Success -> "${allUsers.size} PROFILES"
                                is FanUsersUiState.Error -> "ERROR"
                                FanUsersUiState.Loading -> "LOADING"
                            },
                            color = when (fanUsersState) {
                                is FanUsersUiState.Error -> CinetraColors.RoseError
                                is FanUsersUiState.Success -> CinetraColors.GoldStar
                                FanUsersUiState.Loading -> CinetraColors.Amber
                            },
                        )
                        IconButton(
                            onClick = viewModel::refreshFanCardUsers,
                            modifier = Modifier.testTag("fan_users_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Fan Card users",
                                tint = CinetraColors.GoldStar,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name, CT-XXXXXX, or document ID") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = CinetraColors.GoldStar,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("fan_users_clear_search"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = CinetraColors.Ash,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fan_users_search_input"),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FanCardUserSortOrder.entries.forEach { order ->
                        FilterChip(
                            selected = sortOrder == order,
                            onClick = { sortOrder = order },
                            label = { Text(order.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinetraColors.GoldStar,
                                selectedLabelColor = CinetraColors.Obsidian,
                                containerColor = CinetraColors.Charcoal,
                                labelColor = CinetraColors.Ash,
                            ),
                            modifier = Modifier.testTag("fan_users_sort_${order.name.lowercase()}"),
                        )
                    }
                }
            }

            when (val state = fanUsersState) {
                FanUsersUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                color = CinetraColors.GoldStar,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Loading Fan Card user profiles...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = CinetraColors.Chalk,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Querying named database (max 15s timeout)",
                                style = MaterialTheme.typography.bodySmall,
                                color = CinetraColors.Ash,
                            )
                        }
                    }
                }

                is FanUsersUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassCard(
                            modifier = Modifier.widthIn(max = 500.dp),
                            accentBorder = true,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Load error",
                                    tint = CinetraColors.RoseError,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(
                                    text = "Could Not Load Fan Card Users",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = CinetraColors.Chalk,
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CinetraColors.Ash,
                                    textAlign = TextAlign.Center,
                                )
                                if (state.canRetry) {
                                    Button(
                                        onClick = viewModel::refreshFanCardUsers,
                                        colors = ButtonDefaults.buttonColors(containerColor = CinetraColors.GoldStar),
                                        modifier = Modifier.testTag("fan_users_retry_button"),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = CinetraColors.Obsidian)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry Loading", color = CinetraColors.Obsidian, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                is FanUsersUiState.Success -> {
                    if (filteredUsers.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            EmptyStateView(
                                title = if (searchQuery.isBlank()) "No Fan Card Profiles Yet" else "No Matching Users",
                                subtitle = if (searchQuery.isBlank()) {
                                    "Profiles auto-created in the Cinetra app will appear here."
                                } else {
                                    "Try another display name or CT-XXXXXX ID."
                                },
                                icon = Icons.Default.People,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize().testTag("fan_users_list"),
                        ) {
                            items(filteredUsers, key = { it.docId }) { user ->
                                FanCardUserRowCard(
                                    user = user,
                                    onClick = { selectedUser = user },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedUser?.let { user ->
        FanCardUserReadOnlyDetailDialog(
            user = user,
            onDismiss = { selectedUser = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FanCardUserRowCard(
    user: AdminFanCardUserItem,
    onClick: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fan_user_row_${user.docId}"),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CinetraColors.Chalk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "ID: ${user.ctId}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CinetraColors.GoldStar,
                    fontWeight = FontWeight.Medium,
                )
            }
            StatusPill(
                label = if (user.googleLinked) "GOOGLE LINKED" else "FAN CARD",
                color = if (user.googleLinked) CinetraColors.Emerald else CinetraColors.Ash,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MetricInlineLabel("Devices", FanCardUsersLogic.formatCountOrDash(user.deviceCount))
            MetricInlineLabel("Watchlist", FanCardUsersLogic.formatCountOrDash(user.watchlistCount))
            MetricInlineLabel("History", FanCardUsersLogic.formatCountOrDash(user.historyCount))
            MetricInlineLabel("Following", FanCardUsersLogic.formatCountOrDash(user.followedCount))
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Created: ${FanCardUsersLogic.formatTimestampOrDash(user.createdAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = CinetraColors.Ash,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Active: ${FanCardUsersLogic.formatTimestampOrDash(user.lastActiveAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = CinetraColors.Ash,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MetricInlineLabel(label: String, value: String) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.bodyMedium,
        color = CinetraColors.Ash,
    )
}

@Composable
private fun FanCardUserReadOnlyDetailDialog(
    user: AdminFanCardUserItem,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CinetraColors.Charcoal,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Badge, contentDescription = "Fan Card Profile", tint = CinetraColors.GoldStar)
                Column {
                    Text(
                        text = user.displayName,
                        color = CinetraColors.Chalk,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = user.ctId,
                        color = CinetraColors.GoldStar,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DetailLine("Google Linked", if (user.googleLinked) "Yes" else "No")
                DetailLine("Created Date", FanCardUsersLogic.formatTimestampOrDash(user.createdAtMs))
                DetailLine("Last Active / Sync", FanCardUsersLogic.formatTimestampOrDash(user.lastActiveAtMs))
                DetailLine("Device Count", FanCardUsersLogic.formatCountOrDash(user.deviceCount))
                DetailLine("Watchlist Count", FanCardUsersLogic.formatCountOrDash(user.watchlistCount))
                DetailLine("History Count", FanCardUsersLogic.formatCountOrDash(user.historyCount))
                DetailLine("Following Count", FanCardUsersLogic.formatCountOrDash(user.followedCount))

                HorizontalDivider(color = CinetraColors.GlassBorder)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = "Devices list",
                        tint = CinetraColors.GoldStar,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Devices (${user.devices.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CinetraColors.Chalk,
                    )
                }

                if (user.devices.isEmpty()) {
                    Text("No devices recorded", style = MaterialTheme.typography.bodyMedium, color = CinetraColors.Ash)
                } else {
                    user.devices.forEach { device ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(10.dp),
                        ) {
                            Text(
                                text = device.deviceName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CinetraColors.Chalk,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Device ID: ${device.deviceId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinetraColors.Ash,
                            )
                            Text(
                                text = "Last Active: ${FanCardUsersLogic.formatTimestampOrDash(device.lastActiveMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinetraColors.Ash,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("fan_user_detail_close"),
            ) {
                Text("Close", color = CinetraColors.GoldStar, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = CinetraColors.Ash,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = CinetraColors.Chalk,
        )
    }
}
