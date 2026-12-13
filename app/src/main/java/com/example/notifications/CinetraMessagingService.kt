package com.example.notifications

import android.util.Log
import com.example.data.LocalLibraryStore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class CinetraMessagingService : FirebaseMessagingService() {

    @Suppress("DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM registration token refreshed")
        val enabled = runCatching {
            runBlocking {
                LocalLibraryStore(applicationContext).notificationPreferences.first().notifyNewReleaseAlerts
            }
        }.getOrDefault(true)
        ReleaseNotificationHelper.syncTopicSubscription(enabled)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val prefs = runCatching {
            runBlocking {
                LocalLibraryStore(applicationContext).notificationPreferences.first()
            }
        }.getOrNull()

        if (prefs != null && !prefs.notifyNewReleaseAlerts) {
            return
        }

        val data = message.data
        val notif = message.notification
        val title = notif?.title ?: data["title"] ?: "🎬 New on Cinetra"
        val body = notif?.body ?: data["body"] ?: "Tap to watch the latest release on Cinetra."
        val posterUrl = notif?.imageUrl?.toString()
            ?: data[NotificationDeepLinkParser.EXTRA_POSTER_URL]
            ?: data["image"]
        val tmdbId = data[NotificationDeepLinkParser.EXTRA_TMDB_ID]?.trim()?.toLongOrNull()
        val mediaType = data[NotificationDeepLinkParser.EXTRA_MEDIA_TYPE]?.trim()?.lowercase()
        val itemTitle = data["mediaTitle"] ?: data[NotificationDeepLinkParser.EXTRA_TITLE]

        val dedupeKey = if (tmdbId != null && tmdbId > 0L && !mediaType.isNullOrBlank()) {
            LatestReleasesCheckerLogic.buildDedupeKey(mediaType, tmdbId)
        } else {
            null
        }
        if (dedupeKey != null && SeenReleasesStore.contains(applicationContext, dedupeKey)) {
            return
        }
        if (dedupeKey != null) {
            SeenReleasesStore.markSeen(applicationContext, setOf(dedupeKey))
        }

        ReleaseNotificationHelper.showNewReleaseNotification(
            context = applicationContext,
            title = title,
            body = body,
            posterUrl = posterUrl,
            tmdbId = tmdbId,
            mediaType = mediaType,
            itemTitle = itemTitle,
        )
    }

    private companion object {
        const val TAG = "CinetraMessagingSvc"
    }
}
