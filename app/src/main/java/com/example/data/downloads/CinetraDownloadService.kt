package com.example.data.downloads

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat

class CinetraDownloadService : Service() {

    companion object {
        private const val TAG = "CinetraDownloadSvc"
        const val ACTION_START_OR_SYNC = "com.example.action.DOWNLOAD_START_OR_SYNC"
        const val ACTION_PAUSE = "com.example.action.DOWNLOAD_PAUSE"
        const val ACTION_RESUME = "com.example.action.DOWNLOAD_RESUME"
        const val ACTION_RETRY = "com.example.action.DOWNLOAD_RETRY"
        const val ACTION_CANCEL = "com.example.action.DOWNLOAD_CANCEL"
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"

        fun startOrSync(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, CinetraDownloadService::class.java).apply {
                action = ACTION_START_OR_SYNC
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground download service; falling back to queue kick", e)
            }
        }
    }

    private var isForegroundActive = false
    private lateinit var downloadManager: CinetraDownloadManager
    private lateinit var notificationHelper: DownloadNotificationHelper

    override fun onCreate() {
        super.onCreate()
        downloadManager = CinetraDownloadManager.getInstance(applicationContext)
        notificationHelper = downloadManager.notificationHelper
        downloadManager.attachServiceController(
            onPromoteForeground = { notification -> promoteToForeground(notification) },
            onStopService = { stopForegroundAndSelf() },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val downloadId = intent?.getStringExtra(EXTRA_DOWNLOAD_ID)

        when (action) {
            ACTION_PAUSE -> {
                if (!downloadId.isNullOrBlank()) {
                    downloadManager.pauseDownload(downloadId)
                }
            }

            ACTION_CANCEL -> {
                if (!downloadId.isNullOrBlank()) {
                    downloadManager.cancelDownload(downloadId)
                }
            }

            ACTION_RESUME, ACTION_RETRY -> {
                promoteToForeground(notificationHelper.buildBootstrapNotification())
                if (!downloadId.isNullOrBlank()) {
                    downloadManager.resumeDownload(downloadId)
                } else {
                    downloadManager.syncQueueFromService(autoResumeInterrupted = true)
                }
            }

            ACTION_START_OR_SYNC, null -> {
                // Note: intent == null happens when START_STICKY restarts the service after process kill
                promoteToForeground(notificationHelper.buildBootstrapNotification())
                downloadManager.syncQueueFromService(autoResumeInterrupted = true)
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Intentionally do NOT stop active downloads when the user swipes/closes the app from Recents.
        Log.d(TAG, "Task removed; keeping download foreground service alive")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isForegroundActive = false
        downloadManager.detachServiceController()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(notification: Notification) {
        try {
            if (!isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        DownloadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                    )
                } else {
                    startForeground(
                        DownloadNotificationHelper.FOREGROUND_NOTIFICATION_ID,
                        notification,
                    )
                }
                isForegroundActive = true
            } else {
                val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                mgr.notify(DownloadNotificationHelper.FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote download service to foreground; stopping service to avoid ANR/crash", e)
            runCatching { stopSelf() }
        }
    }

    private fun stopForegroundAndSelf() {
        try {
            if (isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                isForegroundActive = false
            }
            notificationHelper.cancelForegroundNotification()
        } finally {
            stopSelf()
        }
    }
}
