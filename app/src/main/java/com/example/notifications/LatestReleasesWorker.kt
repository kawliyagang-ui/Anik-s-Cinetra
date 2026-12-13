package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cinetra.shared.tmdb.TmdbImageUrl
import com.cinetra.shared.tmdb.TmdbRepository
import com.example.BuildConfig
import com.example.data.LocalLibraryStore
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * Periodic background worker that checks TMDB Latest Movies & Latest TV Series
 * (same ReleaseEligibilityGate as Home) without requiring Firebase Cloud Functions.
 * First successful run seeds silently; subsequent runs notify genuinely new items only.
 */
class LatestReleasesWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val alertsEnabled = runCatching {
            LocalLibraryStore(applicationContext)
                .notificationPreferences
                .first()
                .notifyNewReleaseAlerts
        }.getOrDefault(true)

        if (!alertsEnabled) {
            return Result.success()
        }

        val apiKey = BuildConfig.TMDB_API_KEY
        if (apiKey.isBlank()) {
            Log.w(TAG, "Skipping Latest Releases check because TMDB API key is blank")
            return Result.success()
        }

        val today = LocalDate.now()
        val repo = TmdbRepository(apiKey)

        val moviesRes = repo.fetchLatestMoviesPage(page = 1, today = today)
        val tvRes = repo.fetchLatestTvPage(page = 1, today = today)

        // If either feed failed, retry later without mutating seen/seed state.
        if (moviesRes.isFailure || tvRes.isFailure) {
            Log.w(TAG, "Latest Releases fetch failed; scheduling retry")
            return Result.retry()
        }

        val candidates = buildList {
            moviesRes.getOrNull()?.items.orEmpty().forEach { dto ->
                add(
                    ReleaseCandidate(
                        tmdbId = dto.id,
                        mediaType = "movie",
                        title = dto.displayTitle,
                        releaseDate = dto.displayDate,
                        posterUrl = TmdbImageUrl.posterWithFallback(dto.posterPath, dto.backdropPath),
                    )
                )
            }
            tvRes.getOrNull()?.items.orEmpty().forEach { dto ->
                add(
                    ReleaseCandidate(
                        tmdbId = dto.id,
                        mediaType = "tv",
                        title = dto.displayTitle,
                        releaseDate = dto.displayDate,
                        posterUrl = TmdbImageUrl.posterWithFallback(dto.posterPath, dto.backdropPath),
                    )
                )
            }
        }

        val alreadySeeded = SeenReleasesStore.isSeeded(applicationContext)
        val seenKeys = SeenReleasesStore.getSeenKeys(applicationContext)
        val evaluation = LatestReleasesCheckerLogic.evaluateLatestReleasesCheck(
            candidates = candidates,
            alreadySeenKeys = seenKeys,
            isSeeded = alreadySeeded,
            today = today,
        )

        // Avoid falsely marking seeded when both feeds came back completely empty.
        if (!alreadySeeded && evaluation.newToSeedOnly.isEmpty()) {
            return Result.retry()
        }

        SeenReleasesStore.commitCheckResult(
            context = applicationContext,
            nextSeenKeys = evaluation.allNextSeenKeys,
            markSeeded = evaluation.shouldMarkSeeded,
        )

        val canPost = LatestReleasesCheckerLogic.shouldPostLocalNotification(
            alertsEnabled = alertsEnabled,
            hasPermission = ReleaseNotificationHelper.hasNotificationPermission(applicationContext),
        )
        if (!canPost) {
            return Result.success()
        }

        for (item in evaluation.toNotifyIndividually) {
            ReleaseNotificationHelper.showNewReleaseNotification(
                context = applicationContext,
                title = LatestReleasesCheckerLogic.formatReleaseNotificationTitle(item),
                body = LatestReleasesCheckerLogic.formatReleaseNotificationBody(item),
                posterUrl = item.posterUrl.ifBlank { null },
                tmdbId = item.tmdbId,
                mediaType = item.mediaType,
                itemTitle = item.title,
            )
        }

        if (evaluation.extraOverflowCount > 0) {
            ReleaseNotificationHelper.showSummaryNotification(
                context = applicationContext,
                extraCount = evaluation.extraOverflowCount,
                sampleTitle = evaluation.toNotifyIndividually.firstOrNull()?.title,
            )
        }

        return Result.success()
    }

    private companion object {
        const val TAG = "LatestReleasesWorker"
    }
}
