package com.example.data.downloads

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Locale

class DownloadNotificationHelper(private val context: Context) {

    companion object {
        private const val TAG = "CinetraDownloadNotif"
        const val CHANNEL_ID = "cinetra_downloads_v2"
        const val FOREGROUND_NOTIFICATION_ID = 4101
        const val EXTRA_OPEN_DOWNLOADS = "com.example.EXTRA_OPEN_DOWNLOADS"
        private const val ITEM_NOTIF_ID_BASE = 4200
    }

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Downloads",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Shows active progress, completion, and failures for Cinetra video downloads."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildBootstrapNotification(): Notification {
        ensureChannel()
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Cinetra Downloads")
            .setContentText("Preparing download...")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(0, 0, true)
            .setContentIntent(createOpenDownloadsPendingIntent())
            .build()
    }

    fun buildActiveNotification(
        entity: DownloadedMediaEntity,
        queuedCount: Int,
    ): Notification {
        ensureChannel()
        val label = formatMediaLabel(entity)
        val isVerifying = entity.status == DownloadStatus.VERIFYING
        val hasKnownTotal = entity.totalBytes > 0L
        val percent = if (hasKnownTotal) {
            ((entity.downloadedBytes * 100L) / entity.totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val queueSuffix = if (queuedCount > 0) " • +$queuedCount queued" else ""
        val statusText = when {
            isVerifying -> "Verifying video • ${formatSize(entity.downloadedBytes)}$queueSuffix"
            hasKnownTotal -> "$percent% • ${formatSize(entity.downloadedBytes)} / ${formatSize(entity.totalBytes)}$queueSuffix"
            else -> "Downloading • ${formatSize(entity.downloadedBytes)}$queueSuffix"
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(label)
            .setContentText(statusText)
            .setSubText(if (hasKnownTotal && !isVerifying) "$percent%" else null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(
                if (hasKnownTotal && !isVerifying) 100 else 0,
                if (hasKnownTotal && !isVerifying) percent else 0,
                !hasKnownTotal || isVerifying,
            )
            .setContentIntent(createOpenDownloadsPendingIntent())
            .addAction(
                0,
                "Pause",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_PAUSE,
                    downloadId = entity.id,
                    useForegroundService = false,
                ),
            )
            .addAction(
                0,
                "Cancel",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_CANCEL,
                    downloadId = entity.id,
                    useForegroundService = false,
                ),
            )
            .build()
    }

    fun postActiveProgress(entity: DownloadedMediaEntity, queuedCount: Int) {
        if (!hasNotificationPermission()) return
        val notification = buildActiveNotification(entity, queuedCount)
        try {
            notificationManager.notify(FOREGROUND_NOTIFICATION_ID, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Unable to post active download notification", se)
        }
    }

    fun notifyPaused(entity: DownloadedMediaEntity) {
        if (!hasNotificationPermission()) return
        ensureChannel()
        val label = formatMediaLabel(entity)
        val detail = if (entity.totalBytes > 0L) {
            val pct = ((entity.downloadedBytes * 100L) / entity.totalBytes).toInt().coerceIn(0, 100)
            "Paused at $pct% • ${formatSize(entity.downloadedBytes)} / ${formatSize(entity.totalBytes)}"
        } else {
            "Paused • ${formatSize(entity.downloadedBytes)}"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(label)
            .setContentText(detail)
            .setOngoing(false)
            .setAutoCancel(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createOpenDownloadsPendingIntent())
            .addAction(
                0,
                "Resume",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_RESUME,
                    downloadId = entity.id,
                    useForegroundService = true,
                ),
            )
            .addAction(
                0,
                "Cancel",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_CANCEL,
                    downloadId = entity.id,
                    useForegroundService = false,
                ),
            )
            .build()
        postSafe(itemNotificationId(entity.id), notification)
    }

    fun notifyCompleted(entity: DownloadedMediaEntity) {
        if (!hasNotificationPermission()) return
        ensureChannel()
        val label = formatMediaLabel(entity)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Download complete")
            .setContentText("$label • ${formatSize(entity.totalBytes)}")
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createOpenDownloadsPendingIntent())
            .build()
        postSafe(itemNotificationId(entity.id), notification)
    }

    fun notifyFailed(entity: DownloadedMediaEntity, reason: String) {
        if (!hasNotificationPermission()) return
        ensureChannel()
        val label = formatMediaLabel(entity)
        val cleanReason = reason.ifBlank { "Download failed." }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle("Download failed: $label")
            .setContentText(cleanReason)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$label\n$cleanReason"))
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(createOpenDownloadsPendingIntent())
            .addAction(
                0,
                "Retry",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_RETRY,
                    downloadId = entity.id,
                    useForegroundService = true,
                ),
            )
            .addAction(
                0,
                "Cancel",
                createServiceActionPendingIntent(
                    action = CinetraDownloadService.ACTION_CANCEL,
                    downloadId = entity.id,
                    useForegroundService = false,
                ),
            )
            .build()
        postSafe(itemNotificationId(entity.id), notification)
    }

    fun cancelItemNotification(downloadId: String) {
        notificationManager.cancel(itemNotificationId(downloadId))
    }

    fun cancelForegroundNotification() {
        notificationManager.cancel(FOREGROUND_NOTIFICATION_ID)
    }

    private fun postSafe(notificationId: Int, notification: Notification) {
        try {
            notificationManager.notify(notificationId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Unable to post download notification", se)
        }
    }

    private fun itemNotificationId(downloadId: String): Int =
        ITEM_NOTIF_ID_BASE + (downloadId.hashCode() and 0x0FFF_FFFF) % 50_000

    private fun createOpenDownloadsPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            4100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createServiceActionPendingIntent(
        action: String,
        downloadId: String,
        useForegroundService: Boolean,
    ): PendingIntent {
        val intent = Intent(context, CinetraDownloadService::class.java).apply {
            this.action = action
            putExtra(CinetraDownloadService.EXTRA_DOWNLOAD_ID, downloadId)
        }
        val requestCode = ((action.hashCode() * 31) + downloadId.hashCode()) and 0x0FFF_FFFF
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (useForegroundService && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }

    private fun formatMediaLabel(entity: DownloadedMediaEntity): String {
        return if (entity.mediaType == "episode" && entity.seasonNumber != null && entity.episodeNumber != null) {
            val base = entity.seriesTitle?.takeIf { it.isNotBlank() } ?: entity.title
            "$base • S${entity.seasonNumber}E${entity.episodeNumber}"
        } else {
            entity.title.ifBlank { "Cinetra Download" }
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }
}
