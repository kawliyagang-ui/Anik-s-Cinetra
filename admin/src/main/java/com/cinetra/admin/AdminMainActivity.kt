package com.cinetra.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cinetra.admin.auth.AdminAuthScreen
import com.cinetra.admin.auth.UnauthorizedAdminScreen
import com.cinetra.admin.auth.authStateFlow
import com.cinetra.admin.data.CinetraAdminRepository
import com.cinetra.admin.ui.AdminConsoleHubScreen
import com.cinetra.admin.ui.AdminDashboardScreen
import com.cinetra.admin.ui.AdminLinksScreen
import com.cinetra.admin.ui.AdminLiveSportsScreen
import com.cinetra.admin.ui.AdminMoviesScreen
import com.cinetra.admin.ui.AdminTvSeriesScreen
import com.cinetra.admin.viewmodel.AdminVerificationState
import com.cinetra.admin.viewmodel.AdminViewModel
import com.cinetra.shared.theme.CinetraColors
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.tmdb.TmdbRepository
import com.cinetra.shared.ui.LoadingView
import com.cinetra.shared.ui.OfflineBanner
import com.cinetra.shared.util.observeNetworkConnected
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AdminTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "admin_nav_dashboard"),
    MOVIES("Movies", Icons.Filled.Movie, Icons.Outlined.Movie, "admin_nav_movies"),
    TV("TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "admin_nav_tv"),
    SPORTS("Sports", Icons.Filled.PlayArrow, Icons.Outlined.PlayArrow, "admin_nav_sports"),
    LINKS("Links", Icons.Filled.Link, Icons.Outlined.Link, "admin_nav_links"),
    CONSOLE("Console", Icons.Filled.Tune, Icons.Outlined.Tune, "admin_nav_console"),
}

class AdminMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CinetraTheme {
                CinetraAdminRoot()
            }
        }
    }
}

@Composable
fun CinetraAdminRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val isConnected by context.observeNetworkConnected().collectAsStateWithLifecycle(initialValue = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinetraColors.Obsidian),
    ) {
        OfflineBanner(isConnected = isConnected)
        val user = currentUser
        if (user == null) {
            AdminAuthScreen(onAuthSuccess = {})
        } else {
            key(user.uid) {
                AdminVerifiedShell(currentUserId = user.uid, email = user.email.orEmpty())
            }
        }
    }
}

@Composable
private fun AdminVerifiedShell(currentUserId: String, email: String) {
    val viewModel: AdminViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id).trim()
                require(databaseId.isNotEmpty()) { "Missing firestore_database_id configuration." }
                val db = FirebaseFirestore.getInstance(databaseId)
                AdminViewModel(
                    repository = CinetraAdminRepository(db, databaseId = databaseId),
                    tmdbRepository = TmdbRepository(BuildConfig.TMDB_API_KEY),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val verification by viewModel.verificationState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    when (val state = verification) {
        AdminVerificationState.Checking -> LoadingView("Verifying administrator privileges...")
        is AdminVerificationState.Unauthorized -> UnauthorizedAdminScreen(
            email = email,
            reason = state.reason,
            onRetryVerify = { viewModel.verifyAccess(forceTokenRefresh = true) },
        )
        is AdminVerificationState.Authorized -> {
            var currentTab by remember { mutableStateOf(AdminTab.DASHBOARD) }
            var consoleSubTab by remember { mutableStateOf("Homepage") }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(toastMessage) {
                toastMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    viewModel.clearToast()
                }
            }

            Scaffold(
                containerColor = CinetraColors.Obsidian,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = CinetraColors.Charcoal.copy(alpha = 0.96f),
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        AdminTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CinetraColors.GoldStar,
                                    selectedTextColor = CinetraColors.GoldStar,
                                    indicatorColor = CinetraColors.GoldStar.copy(alpha = 0.18f),
                                    unselectedIconColor = CinetraColors.Ash,
                                    unselectedTextColor = CinetraColors.Ash,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (currentTab) {
                        AdminTab.DASHBOARD -> AdminDashboardScreen(
                            viewModel = viewModel,
                            onOpenFanCardUsers = {
                                consoleSubTab = "Fan Users"
                                currentTab = AdminTab.CONSOLE
                            },
                        )
                        AdminTab.MOVIES -> AdminMoviesScreen(viewModel)
                        AdminTab.TV -> AdminTvSeriesScreen(viewModel)
                        AdminTab.SPORTS -> AdminLiveSportsScreen(viewModel)
                        AdminTab.LINKS -> AdminLinksScreen(viewModel)
                        AdminTab.CONSOLE -> AdminConsoleHubScreen(
                            viewModel = viewModel,
                            selectedSubTab = consoleSubTab,
                            onSelectSubTab = { consoleSubTab = it },
                        )
                    }
                }
            }
        }
    }
}
