package com.example.notifications

import com.cinetra.shared.model.FollowedSeriesRecord
import com.cinetra.shared.tmdb.TmdbLastEpisodeDto

data class FollowedEpisodeAlert(
    val series: FollowedSeriesRecord,
    val newSeason: Int,
    val newEpisode: Int,
    val episodeTitle: String,
)

/**
 * Pure episode comparison logic for Followed TV Series alerts.
 */
object FollowedSeriesEpisodeChecker {

    fun evaluateUpdate(
        followed: FollowedSeriesRecord,
        latestEpisode: TmdbLastEpisodeDto?,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<FollowedSeriesRecord, FollowedEpisodeAlert?> {
        if (latestEpisode == null || latestEpisode.seasonNumber <= 0 || latestEpisode.episodeNumber <= 0) {
            return followed.copy(lastCheckedMs = nowMs) to null
        }
        val isBaselineEmpty = followed.lastKnownSeason <= 0 && followed.lastKnownEpisode <= 0
        val isNewer = when {
            latestEpisode.seasonNumber > followed.lastKnownSeason -> true
            latestEpisode.seasonNumber == followed.lastKnownSeason &&
                latestEpisode.episodeNumber > followed.lastKnownEpisode -> true
            else -> false
        }

        val updatedRecord = followed.copy(
            lastKnownSeason = maxOf(followed.lastKnownSeason, latestEpisode.seasonNumber),
            lastKnownEpisode = if (latestEpisode.seasonNumber > followed.lastKnownSeason) {
                latestEpisode.episodeNumber
            } else {
                maxOf(followed.lastKnownEpisode, latestEpisode.episodeNumber)
            },
            lastKnownEpisodeTitle = latestEpisode.name.ifBlank { followed.lastKnownEpisodeTitle },
            lastCheckedMs = nowMs,
        )

        val alert = if (!isBaselineEmpty && isNewer) {
            FollowedEpisodeAlert(
                series = updatedRecord,
                newSeason = latestEpisode.seasonNumber,
                newEpisode = latestEpisode.episodeNumber,
                episodeTitle = latestEpisode.name,
            )
        } else {
            null
        }
        return updatedRecord to alert
    }

    fun formatEpisodeAlertTitle(alert: FollowedEpisodeAlert): String =
        "New Episode • ${alert.series.title}"

    fun formatEpisodeAlertBody(alert: FollowedEpisodeAlert): String {
        val code = "S${alert.newSeason}E${alert.newEpisode}"
        return if (alert.episodeTitle.isNotBlank()) {
            "$code — ${alert.episodeTitle} is out now"
        } else {
            "$code is out now on Cinetra"
        }
    }
}
