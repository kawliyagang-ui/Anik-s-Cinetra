package com.cinetra.shared.util

object ProviderUrlBuilder {

    const val VIDRIFT_ORIGIN = "https://embed.vidrift.net"
    const val STREAMRIP_BASE = "https://streamrip.fun"
    private const val VIDRIFT_QUERY = "brand=CINETRA&brandColor=E50914&exit=1"

    fun resolveTmdbId(explicitTmdbId: Long?, docId: String): Long? {
        if (explicitTmdbId != null && explicitTmdbId > 0L) return explicitTmdbId
        val parsed = docId
            .removePrefix("tmdb_tv_")
            .removePrefix("tmdb_")
            .toLongOrNull()
        return parsed?.takeIf { it > 0L }
    }

    fun buildVidRiftMovieUrl(
        tmdbId: Long?,
        anilistId: Long? = null,
        episodeNumber: Int = 1,
    ): String? {
        if (anilistId != null && anilistId > 0L && episodeNumber > 0) {
            return "$VIDRIFT_ORIGIN/embed/anilist/$anilistId/$episodeNumber?$VIDRIFT_QUERY"
        }
        if (tmdbId != null && tmdbId > 0L) {
            return "$VIDRIFT_ORIGIN/embed/movie/$tmdbId?$VIDRIFT_QUERY"
        }
        return null
    }

    fun buildVidRiftTvEpisodeUrl(
        tmdbId: Long?,
        seasonNumber: Int,
        episodeNumber: Int,
        anilistId: Long? = null,
    ): String? {
        if (anilistId != null && anilistId > 0L && episodeNumber > 0) {
            return "$VIDRIFT_ORIGIN/embed/anilist/$anilistId/$episodeNumber?$VIDRIFT_QUERY"
        }
        if (tmdbId != null && tmdbId > 0L && seasonNumber >= 0 && episodeNumber > 0) {
            return "$VIDRIFT_ORIGIN/embed/tv/$tmdbId/$seasonNumber/$episodeNumber?$VIDRIFT_QUERY"
        }
        return null
    }

    fun buildStreamRipMovieUrl(
        tmdbId: Long?,
        anilistId: Long? = null,
        episodeNumber: Int = 1,
    ): String? {
        if (anilistId != null && anilistId > 0L && episodeNumber > 0) {
            return "$STREAMRIP_BASE/anime/$anilistId/$episodeNumber"
        }
        if (tmdbId != null && tmdbId > 0L) {
            return "$STREAMRIP_BASE/movie/$tmdbId"
        }
        return null
    }

    fun buildStreamRipTvEpisodeUrl(
        tmdbId: Long?,
        seasonNumber: Int,
        episodeNumber: Int,
        anilistId: Long? = null,
    ): String? {
        if (anilistId != null && anilistId > 0L && episodeNumber > 0) {
            return "$STREAMRIP_BASE/anime/$anilistId/$episodeNumber"
        }
        if (tmdbId != null && tmdbId > 0L && seasonNumber >= 0 && episodeNumber > 0) {
            return "$STREAMRIP_BASE/tv/$tmdbId/$seasonNumber/$episodeNumber"
        }
        return null
    }
}
