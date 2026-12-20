package com.example.ui.screens

import com.cinetra.shared.model.DownloadLink
import com.cinetra.shared.model.Episode
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PlaybackServerOption
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.model.WatchLink
import com.cinetra.shared.util.UrlValidator
import java.util.Locale

data class SimilarTitleItem(
    val id: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String,
    val rating: Double,
    val year: String?,
    val qualityBadge: String?,
    val languageBadge: String?,
    val isAdultBadge: Boolean,
    val movie: Movie? = null,
    val tvSeries: TvSeries? = null,
)

enum class InlinePreviewFailureReason {
    INVALID_URL,
    INIT_FAILED,
    RENDER_PROCESS_GONE,
    LOAD_ERROR,
    HTTP_ERROR,
    TIMEOUT,
    EMBEDDING_BLOCKED,
}

sealed interface InlinePreviewState {
    data object Placeholder : InlinePreviewState
    data class Loading(val attemptUnmuted: Boolean) : InlinePreviewState
    data class Ready(val muted: Boolean) : InlinePreviewState
    data class Fallback(
        val reason: InlinePreviewFailureReason,
        val message: String,
        val retryable: Boolean = true,
    ) : InlinePreviewState
}

internal object DetailsRedesignLogic {

    private val UNKNOWN_LANG_CODES = setOf("xx", "und", "zxx", "mul", "unknown", "n/a")

    fun resolveYearLabel(rawDate: String?): String? {
        val candidate = rawDate?.trim().orEmpty()
        if (candidate.length < 4) return null
        val year = candidate.take(4)
        return year.takeIf { it.all(Char::isDigit) && it != "0000" }
    }

    fun formatLanguageBadge(rawCode: String?): String? {
        val cleaned = rawCode?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleaned.isEmpty() || cleaned in UNKNOWN_LANG_CODES || cleaned == "null") return null
        return when (cleaned) {
            "en" -> "EN"
            "bn" -> "BN"
            "hi" -> "HI"
            "ta" -> "TA"
            "te" -> "TE"
            "ml" -> "ML"
            "kn" -> "KN"
            "ko" -> "KO"
            "ja" -> "JA"
            "zh" -> "ZH"
            "es" -> "ES"
            "fr" -> "FR"
            "de" -> "DE"
            "it" -> "IT"
            "pt" -> "PT"
            "ru" -> "RU"
            "ar" -> "AR"
            "tr" -> "TR"
            "th" -> "TH"
            "id" -> "ID"
            else -> if (cleaned.length in 2..3 && cleaned.all(Char::isLetter)) {
                cleaned.uppercase(Locale.US)
            } else {
                null
            }
        }
    }

    fun resolvePrimaryQualityBadge(
        watchLinks: List<WatchLink>,
        downloadLinks: List<DownloadLink> = emptyList(),
    ): String? {
        val candidates = (watchLinks.map { it.quality } + downloadLinks.map { it.quality })
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("unknown", ignoreCase = true) }
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { qualityRank(it) }
    }

    private fun qualityRank(label: String): Int {
        val lower = label.lowercase(Locale.US)
        return when {
            "4k" in lower || "2160" in lower || "uhd" in lower -> 500
            "1440" in lower || "2k" in lower -> 400
            "1080" in lower || "fhd" in lower -> 300
            "720" in lower || "hd" in lower -> 200
            "480" in lower || "sd" in lower -> 100
            else -> 50
        }
    }

    fun buildMetaTokens(
        year: String?,
        runtimeMinutes: Int = 0,
        seasonsCount: Int = 0,
        languageCode: String? = null,
    ): List<String> = buildList {
        year?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (runtimeMinutes > 0) {
            val h = runtimeMinutes / 60
            val m = runtimeMinutes % 60
            add(if (h > 0 && m > 0) "${h}h ${m}m" else if (h > 0) "${h}h" else "${m}m")
        } else if (seasonsCount > 0) {
            add(if (seasonsCount == 1) "1 Season" else "$seasonsCount Seasons")
        }
        formatLanguageBadge(languageCode)?.let { add(it) }
    }

    fun buildSimilarMovieItems(
        currentMovieId: String,
        currentGenres: List<String>,
        candidates: List<Movie>,
        languageByMovieId: Map<String, String> = emptyMap(),
        qualityByMovieId: Map<String, String> = emptyMap(),
        shouldShowAdultBadge: (Boolean) -> Boolean = { it },
        limit: Int = 10,
    ): List<SimilarTitleItem> {
        val eligible = candidates
            .distinctBy { it.id }
            .filter { it.id != currentMovieId && it.published }
        val ranked = if (currentGenres.isNotEmpty()) {
            eligible.sortedByDescending { candidate ->
                candidate.genres.count { g -> currentGenres.any { it.equals(g, ignoreCase = true) } }
            }
        } else {
            eligible
        }
        return ranked.take(limit).map { sim ->
            SimilarTitleItem(
                id = sim.id,
                title = sim.title.ifBlank { "Untitled" },
                posterUrl = sim.posterUrl,
                backdropUrl = sim.backdropUrl,
                rating = sim.rating,
                year = resolveYearLabel(sim.releaseDate),
                qualityBadge = qualityByMovieId[sim.id]?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) },
                languageBadge = formatLanguageBadge(languageByMovieId[sim.id]),
                isAdultBadge = shouldShowAdultBadge(sim.adult),
                movie = sim,
            )
        }
    }

    fun buildSimilarTvItems(
        currentSeriesId: String,
        currentGenres: List<String>,
        candidates: List<TvSeries>,
        languageBySeriesId: Map<String, String> = emptyMap(),
        qualityBySeriesId: Map<String, String> = emptyMap(),
        shouldShowAdultBadge: (Boolean) -> Boolean = { it },
        limit: Int = 10,
    ): List<SimilarTitleItem> {
        val eligible = candidates
            .distinctBy { it.id }
            .filter { it.id != currentSeriesId && it.published }
        val ranked = if (currentGenres.isNotEmpty()) {
            eligible.sortedByDescending { candidate ->
                candidate.genres.count { g -> currentGenres.any { it.equals(g, ignoreCase = true) } }
            }
        } else {
            eligible
        }
        return ranked.take(limit).map { sim ->
            SimilarTitleItem(
                id = sim.id,
                title = sim.title.ifBlank { "Untitled" },
                posterUrl = sim.posterUrl,
                backdropUrl = sim.backdropUrl,
                rating = sim.rating,
                year = resolveYearLabel(sim.firstAirDate),
                qualityBadge = qualityBySeriesId[sim.id]?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) },
                languageBadge = formatLanguageBadge(languageBySeriesId[sim.id]),
                isAdultBadge = shouldShowAdultBadge(sim.adult),
                tvSeries = sim,
            )
        }
    }

    fun resolveActiveEpisodeForTopPlayer(
        episodes: List<Episode>,
        explicitSelectedEpisodeId: String?,
        lastWatchedSeason: Int?,
        lastWatchedEpisode: Int?,
    ): Episode? {
        if (episodes.isEmpty()) return null
        if (!explicitSelectedEpisodeId.isNullOrBlank()) {
            episodes.firstOrNull { it.id == explicitSelectedEpisodeId }?.let { return it }
        }
        if (lastWatchedSeason != null && lastWatchedEpisode != null) {
            episodes.firstOrNull {
                it.seasonNumber == lastWatchedSeason && it.episodeNumber == lastWatchedEpisode
            }?.let { return it }
        }
        return episodes.first()
    }

    fun isValidInlineSourceUrl(rawUrl: String?): Boolean {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isEmpty()) return false
        if (candidate.any { it.isWhitespace() || it.code < 0x20 }) return false
        val lower = candidate.lowercase(Locale.US)
        if (!lower.startsWith("https://")) return false
        if (!UrlValidator.isValidHttpsUrl(candidate)) return false
        val parsed = runCatching { java.net.URI(candidate) }.getOrNull() ?: return false
        val host = parsed.host?.trim().orEmpty()
        return host.isNotEmpty() && host.contains('.')
    }

    fun resolveTopPlayerSource(
        serverOptions: List<PlaybackServerOption>,
        activeServerIndex: Int,
    ): PlaybackServerOption? {
        val valid = serverOptions.filter { isValidInlineSourceUrl(it.url) }
        if (valid.isEmpty()) return null
        return valid.getOrNull(activeServerIndex) ?: valid.first()
    }

    /**
     * Server options for the inline details player chip strip (outside/below player).
     * - Default (index 0) is ALWAYS the existing embed server ("Server 1") when available.
     * - Any valid existing Admin watch_links (direct or embed) are appended as "Server 2 (Admin)", etc.
     * - If no Admin link exists, returns only the default embed server (no fake/disabled server).
     */
    fun buildDetailsServerOptions(
        watchLinks: List<WatchLink>,
        fallbackEmbedUrl: String?,
    ): List<PlaybackServerOption> {
        val result = mutableListOf<PlaybackServerOption>()
        val seenUrls = mutableSetOf<String>()

        val cleanFallback = fallbackEmbedUrl?.trim().orEmpty()
        if (isValidInlineSourceUrl(cleanFallback)) {
            result += PlaybackServerOption(
                id = "server_1_embed",
                label = "Server 1",
                provider = "VidRift",
                quality = "Auto",
                url = cleanFallback,
                embedMode = true,
            )
            seenUrls += cleanFallback
        }

        val adminLinks = watchLinks
            .filter { isValidInlineSourceUrl(it.url) }
            .distinctBy { it.url.trim() }
            .filter { seenUrls.add(it.url.trim()) }

        adminLinks.forEachIndexed { idx, link ->
            val trimmedUrl = link.url.trim()
            val isDirect = isLikelyDirectStreamUrl(trimmedUrl, link.embedMode)
            val slot = result.size + 1
            val baseLabel = if (result.isEmpty() && idx == 0) {
                "Server 1 (Admin)"
            } else {
                "Server $slot (Admin)"
            }
            result += PlaybackServerOption(
                id = link.id.ifBlank { "admin_link_${idx + 1}" },
                label = baseLabel,
                provider = link.provider.ifBlank { "Admin" },
                quality = link.quality.ifBlank { "Auto" },
                url = trimmedUrl,
                embedMode = !isDirect,
            )
        }
        return result
    }

    fun resolveInitialInlinePreviewState(source: PlaybackServerOption?): InlinePreviewState {
        if (source == null) return InlinePreviewState.Placeholder
        if (!isValidInlineSourceUrl(source.url)) {
            return resolveFailureState(InlinePreviewFailureReason.INVALID_URL)
        }
        return InlinePreviewState.Loading(attemptUnmuted = true)
    }

    fun resolveFailureState(reason: InlinePreviewFailureReason): InlinePreviewState.Fallback {
        val retryable = reason != InlinePreviewFailureReason.INVALID_URL
        return InlinePreviewState.Fallback(
            reason = reason,
            message = "Preview unavailable",
            retryable = retryable,
        )
    }

    fun resolveTimeoutFallback(
        isReady: Boolean,
        currentState: InlinePreviewState,
    ): InlinePreviewState.Fallback? {
        if (isReady) return null
        return when (currentState) {
            is InlinePreviewState.Loading -> resolveFailureState(InlinePreviewFailureReason.TIMEOUT)
            else -> null
        }
    }

    fun shouldFallbackToMutedOnAutoplayBlock(
        wasAttemptedUnmuted: Boolean,
        alreadyFellBackToMuted: Boolean,
    ): Boolean = wasAttemptedUnmuted && !alreadyFellBackToMuted

    fun shouldResumeAfterLifecycleOrScroll(
        wasPlayingBeforePause: Boolean,
        isManuallyPaused: Boolean,
        isPageVisible: Boolean,
        isScrolledAway: Boolean,
    ): Boolean = wasPlayingBeforePause && !isManuallyPaused && isPageVisible && !isScrolledAway

    fun buildShareText(
        title: String,
        year: String? = null,
        isSeries: Boolean = false,
        appUrl: String = "https://www.cinetra.site/",
    ): String {
        val cleanTitle = title.trim().ifBlank { "Cinetra" }
        val yearSuffix = if (!year.isNullOrBlank()) " ($year)" else ""
        val kind = if (isSeries) "series" else "movie"
        return "Check out this $kind: $cleanTitle$yearSuffix on Cinetra! $appUrl"
    }

    fun cleanGenres(genres: List<String>): List<String> =
        genres
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.US) }

    fun buildInlineEmbedHostHtml(
        embedUrl: String,
    ): String {
        val safeUrl = embedUrl
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <style>
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background-color: #000000;
                  overflow: hidden;
                }
                iframe {
                  border: 0;
                  width: 100%;
                  height: 100%;
                  display: block;
                  background-color: #000000;
                }
              </style>
            </head>
            <body>
              <iframe
                id="cinetra-inline-player"
                src="$safeUrl"
                allowfullscreen
                webkitallowfullscreen
                mozallowfullscreen
                allow="autoplay; fullscreen; picture-in-picture; encrypted-media; clipboard-write"
                referrerpolicy="origin">
              </iframe>
              <script>
                (function() {
                  var frame = document.getElementById("cinetra-inline-player");
                  function emit(evt) {
                    try {
                      if (window.CinetraFrameBridge && window.CinetraFrameBridge.onFrameEvent) {
                        window.CinetraFrameBridge.onFrameEvent(evt);
                      }
                    } catch (e) {}
                  }
                  if (frame) {
                    frame.addEventListener("load", function() {
                      emit("load");
                    });
                    frame.addEventListener("error", function() {
                      emit("error");
                    });
                  }
                })();
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
