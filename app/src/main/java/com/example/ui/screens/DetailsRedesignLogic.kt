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

    fun resolveTopPlayerSource(
        serverOptions: List<PlaybackServerOption>,
        activeServerIndex: Int,
    ): PlaybackServerOption? {
        val valid = serverOptions.filter { UrlValidator.isValidHttpsUrl(it.url) }
        if (valid.isEmpty()) return null
        return valid.getOrNull(activeServerIndex) ?: valid.first()
    }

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
        muted: Boolean,
    ): String {
        val safeUrl = embedUrl
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val mutedJs = if (muted) "true" else "false"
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
                  window.__cinetraSetMuted = function(m) {
                    if (!frame || !frame.contentWindow) return;
                    try {
                      frame.contentWindow.postMessage({ type: m ? 'mute' : 'unmute', muted: !!m }, '*');
                    } catch (e) {}
                  };
                  window.__cinetraSetPaused = function(p) {
                    if (!frame || !frame.contentWindow) return;
                    try {
                      frame.contentWindow.postMessage({ type: p ? 'pause' : 'play', paused: !!p }, '*');
                    } catch (e) {}
                  };
                  if (frame) {
                    frame.addEventListener("load", function() {
                      if ($mutedJs) { window.__cinetraSetMuted(true); }
                      if (window.CinetraFrameBridge && window.CinetraFrameBridge.onFrameEvent) {
                        window.CinetraFrameBridge.onFrameEvent("load");
                      }
                    });
                    frame.addEventListener("error", function() {
                      if (window.CinetraFrameBridge && window.CinetraFrameBridge.onFrameEvent) {
                        window.CinetraFrameBridge.onFrameEvent("error");
                      }
                    });
                  }
                })();
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
