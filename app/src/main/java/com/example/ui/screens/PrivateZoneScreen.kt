package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinetra.shared.model.Movie
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.EmptyStateView
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.PosterCard
import com.cinetra.shared.ui.StatusPill
import com.cinetra.shared.util.UiState
import com.example.security.ContentSafetyFilter
import com.example.ui.security.PinDialogMode
import com.example.ui.security.PinSetupVerifyDialog
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PinActionResult
import kotlinx.coroutines.delay

@Composable
fun PrivateZoneScreen(
    viewModel: MainViewModel,
    onOpenMovie: (Movie) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val palette = CinetraTheme.palette
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val moviesUiState by viewModel.privateZoneMovies.collectAsStateWithLifecycle()

    val isAvailable = ContentSafetyFilter.isPrivateZoneAvailable(
        showPrivateZone = securityState.showPrivateZone,
        kidsProfileEnabled = securityState.kidsProfileEnabled,
    )

    val needsPinGate = securityState.lockPrivateZoneWithPin && securityState.hasPrivateZonePin
    var unlocked by remember(needsPinGate) { mutableStateOf(!needsPinGate) }
    var showPinPrompt by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(isAvailable, unlocked) {
        if (!isAvailable) {
            onBack()
            return@LaunchedEffect
        }
        if (unlocked) {
            viewModel.loadPrivateZoneContent(searchQuery)
        }
    }

    LaunchedEffect(searchQuery, unlocked) {
        if (unlocked && isAvailable) {
            delay(320L)
            viewModel.loadPrivateZoneContent(searchQuery)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("private_zone_screen"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("private_zone_back"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Private Zone",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    StatusPill(label = "18+", color = palette.roseError)
                }
                Text(
                    text = "Restricted adult catalog • hidden from main feeds",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }

        if (!unlocked && needsPinGate) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(), accentBorder = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.16f))
                                .border(1.5.dp, palette.accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = palette.accentBright, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            text = "Private Zone Locked",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Enter your 4-digit Private Zone PIN to view 18+ content.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = { showPinPrompt = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinetraColorMath.solidAccentContainer(palette),
                                contentColor = CinetraColorMath.solidAccentContent(palette),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("private_zone_unlock_btn"),
                        ) {
                            Text("Unlock Private Zone", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text("Go Back", color = palette.textPrimary)
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Private Zone titles...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accentBright) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("private_zone_search_input"),
            )

            when (val state = moviesUiState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        EmptyStateView(
                            title = "Could Not Load Private Zone",
                            subtitle = state.message,
                            icon = Icons.Default.NoAdultContent,
                        )
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            EmptyStateView(
                                title = "No Adult Titles Found",
                                subtitle = "No matching 18+ titles were returned for your query.",
                                icon = Icons.Default.NoAdultContent,
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(state.data, key = { it.id }) { movie ->
                                PosterCard(
                                    title = movie.title,
                                    posterUrl = movie.posterUrl,
                                    backdropUrl = movie.backdropUrl,
                                    rating = movie.rating,
                                    badgeLabel = "18+",
                                    showAdultBadge = true,
                                    year = movie.releaseDate.take(4).ifBlank { null },
                                    onClick = { onOpenMovie(movie) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinPrompt) {
        PinSetupVerifyDialog(
            title = "Unlock Private Zone",
            subtitle = "Enter your 4-digit Private Zone PIN",
            mode = PinDialogMode.VERIFY,
            attemptState = securityState.privateZonePinAttempts,
            showRecoveryResetHint = true,
            onEmergencyReset = {
                viewModel.emergencyResetLocksSafely()
                onBack()
            },
            onConfirmVerify = { pin ->
                val res = viewModel.verifyPrivateZonePin(pin)
                if (res is PinActionResult.Success) {
                    unlocked = true
                }
                res
            },
            onDismiss = { showPinPrompt = false },
        )
    }
}
