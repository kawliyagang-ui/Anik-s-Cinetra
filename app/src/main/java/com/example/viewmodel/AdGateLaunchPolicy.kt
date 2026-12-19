package com.example.viewmodel

enum class AdGateTapAction {
    START_CHECK,
    RUN_DIRECT_ALREADY_APPROVED,
    IGNORE_BUSY_WITH_FEEDBACK,
}

sealed interface WatchNowDecision {
    data class OpenEmbed(val embedUrl: String, val isAnime: Boolean) : WatchNowDecision
    data object OpenCustomSheet : WatchNowDecision
    data class ShowUnavailable(val message: String) : WatchNowDecision
}

/**
 * Pure Kotlin decision policy for Watch Now and ad-gate re-entrancy handling.
 * Prevents the nested runWithAdGate bug where an outer approved callback silently
 * dropped the inner player launch because isCheckingAdGate was still true.
 */
object AdGateLaunchPolicy {

    fun resolveTap(
        isChecking: Boolean,
        insideApprovedCallback: Boolean,
    ): AdGateTapAction = when {
        insideApprovedCallback -> AdGateTapAction.RUN_DIRECT_ALREADY_APPROVED
        isChecking -> AdGateTapAction.IGNORE_BUSY_WITH_FEEDBACK
        else -> AdGateTapAction.START_CHECK
    }

    fun resolveMovieWatchNow(
        preferVidRift: Boolean,
        vidriftEnabled: Boolean,
        vidriftUrl: String?,
        hasAnilistId: Boolean,
        customWatchLinksCount: Int,
    ): WatchNowDecision {
        val validUrl = vidriftUrl?.takeIf { it.isNotBlank() }
        return when {
            preferVidRift && validUrl != null -> WatchNowDecision.OpenEmbed(validUrl, isAnime = hasAnilistId)
            preferVidRift && customWatchLinksCount > 0 -> WatchNowDecision.OpenCustomSheet
            preferVidRift -> WatchNowDecision.ShowUnavailable(
                "Cannot play movie: No valid TMDB or AniList ID is available."
            )
            customWatchLinksCount > 0 -> WatchNowDecision.OpenCustomSheet
            vidriftEnabled && validUrl != null -> WatchNowDecision.OpenEmbed(validUrl, isAnime = hasAnilistId)
            vidriftEnabled -> WatchNowDecision.ShowUnavailable(
                "Cannot play movie: No valid TMDB or AniList ID is available."
            )
            else -> WatchNowDecision.ShowUnavailable(
                "Streaming is currently unavailable for this title."
            )
        }
    }

    fun resolveEpisodeWatchNow(
        preferVidRift: Boolean,
        vidriftEnabled: Boolean,
        vidriftUrl: String?,
        hasAnilistId: Boolean,
        customWatchLinksCount: Int,
    ): WatchNowDecision {
        val validUrl = vidriftUrl?.takeIf { it.isNotBlank() }
        return when {
            preferVidRift && validUrl != null -> WatchNowDecision.OpenEmbed(validUrl, isAnime = hasAnilistId)
            customWatchLinksCount > 0 -> WatchNowDecision.OpenCustomSheet
            vidriftEnabled && validUrl != null -> WatchNowDecision.OpenEmbed(validUrl, isAnime = hasAnilistId)
            else -> WatchNowDecision.ShowUnavailable(
                "Cannot play episode: No valid TMDB/AniList ID or published stream source found."
            )
        }
    }
}
