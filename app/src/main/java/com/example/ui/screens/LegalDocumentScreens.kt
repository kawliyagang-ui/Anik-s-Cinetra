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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinetra.shared.theme.CinetraTheme
import com.cinetra.shared.ui.GlassCard
import com.cinetra.shared.ui.StatusPill

enum class LegalDocType(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    PRIVACY_POLICY(
        title = "Privacy Policy",
        subtitle = "Effective Date: 8 December 2026",
        icon = Icons.Default.Lock,
    ),
    TERMS_AND_CONDITIONS(
        title = "Terms & Conditions",
        subtitle = "Effective Date: 8 December 2026",
        icon = Icons.Default.Gavel,
    ),
    SECURITY(
        title = "Security & Safety",
        subtitle = "How Cinetra keeps you safe",
        icon = Icons.Default.Shield,
    ),
}

private data class LegalSection(
    val number: String,
    val title: String,
    val content: String,
)

@Composable
fun LegalDocumentScreen(
    docType: LegalDocType,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val palette = CinetraTheme.palette

    val sections = when (docType) {
        LegalDocType.PRIVACY_POLICY -> privacyPolicySections
        LegalDocType.TERMS_AND_CONDITIONS -> termsAndConditionsSections
        LegalDocType.SECURITY -> securitySections
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding(),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.glassSurface)
                    .border(1.dp, palette.glassBorder, CircleShape)
                    .testTag("legal_back_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.textPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = docType.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = docType.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.15f))
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = docType.icon,
                    contentDescription = null,
                    tint = palette.accentBright,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusPill(label = "OFFICIAL POLICY", color = palette.accent)
                            StatusPill(label = "VERIFIED", color = palette.emerald)
                        }
                        Text(
                            text = when (docType) {
                                LegalDocType.PRIVACY_POLICY ->
                                    "Cinetra is built with privacy by design. We believe great entertainment shouldn't come at the cost of personal surveillance."
                                LegalDocType.TERMS_AND_CONDITIONS ->
                                    "Please read these terms carefully before exploring Cinetra's discovery catalog and universal playback capabilities."
                                LegalDocType.SECURITY ->
                                    "Cinetra employs industry-standard encryption, local sandboxing, and zero intrusive tracking to keep your device secure."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            items(sections) { section ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = section.number,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accentBright,
                                )
                            }
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                        }
                        Text(
                            text = section.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Cinetra Ecosystem • All Rights Reserved",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary.copy(alpha = 0.7f),
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private val privacyPolicySections = listOf(
    LegalSection(
        number = "1",
        title = "Zero Account & Anonymous Use",
        content = "Cinetra is completely free of mandatory sign-ins, accounts, passwords, or personal identity tracking. You can launch and use the application without sharing your name, phone number, email address, or billing details.",
    ),
    LegalSection(
        number = "2",
        title = "Device-Local Data Sovereignty",
        content = "Your favorites, watchlist, recently viewed history, offline download metadata, and playback preferences are stored strictly on your device using encrypted Android Jetpack DataStore and Room databases. This personal curation never leaves your device and is never uploaded to remote servers.",
    ),
    LegalSection(
        number = "3",
        title = "Public Metadata & TMDB",
        content = "Movie and TV series synopses, cast information, posters, backdrops, and release schedules are retrieved from public community databases such as The Movie Database (TMDB). Requests to these APIs contain no user-identifying telemetry.",
    ),
    LegalSection(
        number = "4",
        title = "Cloud Configuration & Notifications",
        content = "App-wide parameters (such as home screen section ordering, social channels, and release migration statuses) are synchronized with Google Firebase Firestore in read-only client mode. If push notifications are enabled, Firebase Cloud Messaging (FCM) is used strictly to notify your device of new titles without personal tracking.",
    ),
    LegalSection(
        number = "5",
        title = "External Links & Third Parties",
        content = "When interacting with external provider links or social groups (Facebook, Telegram), those third-party services operate under their own privacy practices. Cinetra does not sell, broker, or transmit user information to any third-party advertisers.",
    ),
    LegalSection(
        number = "6",
        title = "User Control & Data Erasure",
        content = "You maintain complete control over your data. You may clear your watchlist, history, and offline downloads at any time inside the app or by clearing storage in Android System Settings.",
    ),
)

private val termsAndConditionsSections = listOf(
    LegalSection(
        number = "1",
        title = "Acceptance of Terms",
        content = "By downloading, installing, or accessing Cinetra, you agree to comply with and be bound by these Terms and Conditions. If you do not agree with any part of these terms, please discontinue using the application.",
    ),
    LegalSection(
        number = "2",
        title = "Nature & Purpose of Cinetra",
        content = "Cinetra is an entertainment discovery catalog, library organizer, and universal media playback application. Cinetra does not host, upload, or store unauthorized copyrighted media files on its servers. All catalog metadata, titles, and artwork are curated via public APIs including TMDB.",
    ),
    LegalSection(
        number = "3",
        title = "User Responsibility & Compliance",
        content = "Users are exclusively responsible for verifying that their media consumption, offline downloading, and stream playback comply with all applicable copyright and intellectual property laws in their respective jurisdiction.",
    ),
    LegalSection(
        number = "4",
        title = "Universal Player & Local Media",
        content = "Cinetra Player is engineered to render video files stored locally on your device or streams supplied via authorised direct links. Cinetra does not claim ownership of user-loaded video files.",
    ),
    LegalSection(
        number = "5",
        title = "Third-Party Services Disclaimer",
        content = "Cinetra may link to external provider platforms or social channels. We do not control or endorse external content and cannot guarantee continuous availability or uptime of third-party streaming resources.",
    ),
    LegalSection(
        number = "6",
        title = "Disclaimer of Warranties",
        content = "The application is provided on an 'AS IS' and 'AS AVAILABLE' basis. To the maximum extent permitted by law, Cinetra disclaims all warranties, express or implied, including fitness for a particular purpose and non-infringement.",
    ),
)

private val securitySections = listOf(
    LegalSection(
        number = "1",
        title = "Android Application Sandboxing",
        content = "Cinetra runs within the standard Android application sandbox. It cannot access photos, documents, contacts, or storage outside of files explicitly downloaded by Cinetra or chosen by you in the local video library.",
    ),
    LegalSection(
        number = "2",
        title = "Cinetra Player (libmpv / FFmpeg) Architecture",
        content = "Cinetra Player uses a single maintained FFmpeg-based core (libmpv) with MediaCodec hardware decoding and automatic software fallback. Video playback occurs locally without executing untrusted web scripts or unauthorized browser plugins.",
    ),
    LegalSection(
        number = "3",
        title = "Enforced TLS / HTTPS Encryption",
        content = "All communication with TMDB, Firebase Firestore, and content networks is strictly secured using Transport Layer Security (TLS 1.3/HTTPS). Cleartext HTTP traffic is blocked by default in accordance with Android network security policy.",
    ),
    LegalSection(
        number = "4",
        title = "Zero Permission Overreach",
        content = "Cinetra operates with the principle of least privilege. We only request internet access for catalog metadata and media streams, foreground service permissions for background download reliability, and post-notifications for release updates.",
    ),
    LegalSection(
        number = "5",
        title = "Ad Gate Safety & Frequency Caps",
        content = "Smart Link ad gates are capped at 10 seconds with a 6-hour ad-free unlock window. Ads are delivered through verified standard web intents without injecting background trackers or device malware.",
    ),
)
