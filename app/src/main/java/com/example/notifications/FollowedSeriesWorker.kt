package com.example.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cinetra.shared.tmdb.TmdbRepository
import com.example.BuildConfig
import java.util.concurrent.TimeUnit

class FollowedSeriesWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = FollowedSeriesStore(applicationContext)
        val followed = store.getSnapshot()
        if (followed.isEmpty()) return Result.success()

        val apiKey = BuildConfig.TMDB_API_KEY
        if (apiKey.isBlank()) return Result.success()

        val tmdb = TmdbRepository(apiKey)
        val updatedList = followed.toMutableList()
        val alerts = mutableListOf<FollowedEpisodeAlert>()
        var anyNetworkFailure = false

        followed.forEachIndexed { index, series ->
            if (series.tmdbId <= 0L) return@forEachIndexed
            val detailResult = tmdb.fetchTvDetails(series.tmdbId)
            if (detailResult.isFailure) {
                anyNetworkFailure = true
                return@forEachIndexed
            }
            val detail = detailResult.getOrNull() ?: return@forEachIndexed
            val (nextRecord, alert) = FollowedSeriesEpisodeChecker.evaluateUpdate(
                followed = series,
                latestEpisode = detail.lastEpisodeToAir,
            )
            updatedList[index] = nextRecord
            if (alert != null) alerts.add(alert)
        }

        store.replaceAll(updatedList)

        if (ReleaseNotificationHelper.hasNotificationPermission(applicationContext)) {
            alerts.forEach { alert ->
                ReleaseNotificationHelper.showNewReleaseNotification(
                    context = applicationContext,
                    title = FollowedSeriesEpisodeChecker.formatEpisodeAlertTitle(alert),
                    body = FollowedSeriesEpisodeChecker.formatEpisodeAlertBody(alert),
                    posterUrl = alert.series.posterUrl.ifBlank { null },
                    tmdbId = alert.series.tmdbId,
                    mediaType = "tv",
                    itemTitle = alert.series.title,
                )
            }
        }

        return if (anyNetworkFailure && alerts.isEmpty()) Result.retry() else Result.success()
    }
}

object FollowedSeriesWorkScheduler {
    private const val UNIQUE_WORK_NAME = "cinetra_followed_series_episodes"
    private const val CHECK_INTERVAL_HOURS = 6L

    fun sync(context: Context, hasFollowedShows: Boolean) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!hasFollowedShows) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<FollowedSeriesWorker>(CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
