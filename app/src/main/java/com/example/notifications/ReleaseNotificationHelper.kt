package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessaging
import java.net.HttpURLConnection
import java.net.URL

data class NotificationDeepLinkTarget(
    val tmdbId: Long,
    val mediaType: String,
    val title: String = "",
    val posterUrl: String = "",
)

object NotificationDeepLinkParser {
    const val EXTRA_TMDB_ID = "tmdbId"
    const val EXTRA_MEDIA_TYPE = "mediaType"
    const val EXTRA_TITLE = "title"
    const val EXTRA_POSTER_URL = "posterUrl"

    fun parse(intent: Intent?): NotificationDeepLinkTarget? {
        val extras = intent?.extras ?: return null
        val rawTmdbId = extras.getString(EXTRA_TMDB_ID)?.trim()
            ?: extras.getLong(EXTRA_TMDB_ID, 0L).takeIf { it > 0L }?.toString()
            ?: extras.getInt(EXTRA_TMDB_ID, 0).takeIf { it > 0 }?.toString()
        return parseRaw(
            rawTmdbId = rawTmdbId,
            rawMediaType = extras.getString(EXTRA_MEDIA_TYPE),
            title = extras.getString(EXTRA_TITLE),
            posterUrl = extras.getString(EXTRA_POSTER_URL),
        )
    }

    fun parseRaw(
        rawTmdbId: String?,
        rawMediaType: String?,
        title: String? = null,
        posterUrl: String? = null,
    ): NotificationDeepLinkTarget? {
        val tmdbId = rawTmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0L } ?: return null
        val mediaType = when (rawMediaType?.trim()?.lowercase().orEmpty()) {
            "movie" -> "movie"
            "tv", "series", "tv_series" -> "tv"
            else -> return null
        }

        return NotificationDeepLinkTarget(
            tmdbId = tmdbId,
            mediaType = mediaType,
            title = title.orEmpty(),
            posterUrl = posterUrl.orEmpty(),
        )
    }

    fun clearFromIntent(intent: Intent?) {
        intent?.removeExtra(EXTRA_TMDB_ID)
        intent?.removeExtra(EXTRA_MEDIA_TYPE)
        intent?.removeExtra(EXTRA_TITLE)
        intent?.removeExtra(EXTRA_POSTER_URL)
    }
}

object ReleaseNotificationHelper {
    private const val TAG = "CinetraReleaseNotif"
    const val CHANNEL_ID = "cinetra_new_releases"
    const val CHANNEL_NAME = "New Releases"
    const val TOPIC_LATEST_RELEASES = "latest_releases"
    private const val NOTIF_ID_BASE = 6100

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Automatic alerts when newly released movies and TV series appear on Cinetra."
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun syncTopicSubscription(enabled: Boolean) {
        runCatching {
            val messaging = FirebaseMessaging.getInstance()
            val task = if (enabled) {
                messaging.subscribeToTopic(TOPIC_LATEST_RELEASES)
            } else {
                messaging.unsubscribeFromTopic(TOPIC_LATEST_RELEASES)
            }
            task.addOnFailureListener { err ->
                Log.w(TAG, "FCM topic sync failed (enabled=$enabled): ${err.message}")
            }
        }.onFailure { err ->
            Log.w(TAG, "FCM unavailable during topic sync: ${err.message}")
        }
    }

    fun showNewReleaseNotification(
        context: Context,
        title: String,
        body: String,
        posterUrl: String?,
        tmdbId: Long?,
        mediaType: String?,
        itemTitle: String? = null,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val safeTitle = title.ifBlank { "🎬 New on Cinetra" }
        val safeBody = body.ifBlank { "Tap to watch the latest release on Cinetra." }
        val posterBitmap = posterUrl?.takeIf { it.startsWith("https://") }?.let(::fetchPosterBitmap)

        val contentIntent = createDeepLinkPendingIntent(
            context = context,
            tmdbId = tmdbId,
            mediaType = mediaType,
            itemTitle = itemTitle,
            posterUrl = posterUrl,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setColor(ContextCompat.getColor(context, R.color.cinetra_crimson))
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)

        if (posterBitmap != null) {
            builder
                .setLargeIcon(posterBitmap)
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(posterBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setBigContentTitle(safeTitle)
                        .setSummaryText(safeBody)
                )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
        }

        val notifId = if (tmdbId != null && tmdbId > 0L) {
            NOTIF_ID_BASE + ((tmdbId xor (mediaType?.hashCode()?.toLong() ?: 0L)).toInt() and 0x0FFF_FFFF) % 50_000
        } else {
            (System.currentTimeMillis() and 0x0FFF_FFFF).toInt()
        }

        try {
            manager.notify(notifId, builder.build())
        } catch (se: SecurityException) {
            Log.w(TAG, "Unable to post new release notification", se)
        }
    }

    internal fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun showSummaryNotification(
        context: Context,
        extraCount: Int,
        sampleTitle: String? = null,
    ) {
        if (extraCount <= 0 || !hasNotificationPermission(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val body = LatestReleasesCheckerLogic.formatSummaryNotificationBody(extraCount, sampleTitle)
        val contentIntent = createDeepLinkPendingIntent(
            context = context,
            tmdbId = null,
            mediaType = null,
            itemTitle = null,
            posterUrl = null,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setColor(ContextCompat.getColor(context, R.color.cinetra_crimson))
            .setContentTitle("🎬 More New Releases on Cinetra")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .build()

        try {
            manager.notify(NOTIF_ID_BASE + 59_999, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Unable to post summary release notification", se)
        }
    }

    private fun createDeepLinkPendingIntent(
        context: Context,
        tmdbId: Long?,
        mediaType: String?,
        itemTitle: String?,
        posterUrl: String?,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (tmdbId != null && tmdbId > 0L && !mediaType.isNullOrBlank()) {
                putExtra(NotificationDeepLinkParser.EXTRA_TMDB_ID, tmdbId.toString())
                putExtra(NotificationDeepLinkParser.EXTRA_MEDIA_TYPE, mediaType)
            }
            if (!itemTitle.isNullOrBlank()) {
                putExtra(NotificationDeepLinkParser.EXTRA_TITLE, itemTitle)
            }
            if (!posterUrl.isNullOrBlank()) {
                putExtra(NotificationDeepLinkParser.EXTRA_POSTER_URL, posterUrl)
            }
        }
        val requestCode = (((tmdbId ?: 0L).toInt() * 31) + (mediaType?.hashCode() ?: 0)) and 0x0FFF_FFFF
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun fetchPosterBitmap(urlString: String): Bitmap? {
        return runCatching {
            val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                doInput = true
            }
            try {
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } finally {
                connection.disconnect()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load notification poster image: ${err.message}")
        }.getOrNull()
    }
}
