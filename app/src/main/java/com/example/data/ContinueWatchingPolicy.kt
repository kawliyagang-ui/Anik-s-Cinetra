package com.example.data

import com.example.data.downloads.DownloadedMediaEntity
import com.example.player.PlaybackProgressPolicy

enum class ContinueWatchingKind {
    BUILT_IN_PLAYER,
    EMBED_PLAYER,
}

data class EmbedWatchHistoryEntry(
    val entryKey: String,
    val mediaType: String, // "movie" or "episode"
    val contentId: String,
    val seriesId: String? = null,
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
    val title: String,
    val subtitle: String = "",
    val posterUrl: String = "",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val embedUrl: String = "",
    val lastWatchedAtMs: Long = 0L,
)

data class ContinueWatchingItem(
    val dedupeKey: String,
    val kind: ContinueWatchingKind,
    val mediaType: String, // "movie" or "episode"
    val title: String,
    val subtitle: String,
    val posterUrl: String,
    val lastWatchedAtMs: Long,
    // Built-in player progress fields (always neutral for EMBED_PLAYER)
    val downloadId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progressFraction: Float = 0f,
    val remainingLabel: String? = null,
    // Target metadata for reopen/resume
    val contentId: String = "",
    val seriesId: String? = null,
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val embedUrl: String? = null,
)

/**
 * Pure Kotlin policy for the Home "Continue Watching" section.
 * Merges built-in player progress (from DownloadedMediaEntity) and embedded player history
 * with strict deduplication, most-recent-first sorting, completion drop-off (~95% / final 30s),
 * neutral non-progress embed entries, and non-destructive dismissal.
 */
object ContinueWatchingPolicy {

    const val MAX_ITEMS = 20

    fun buildDedupeKey(
        mediaType: String,
        contentId: String,
        seriesId: String? = null,
        tmdbId: Long? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
    ): String {
        val isEpisode = mediaType.equals("episode", ignoreCase = true) ||
            mediaType.equals("tv", ignoreCase = true)
        return if (isEpisode) {
            val safeSeries = seriesId?.takeIf { it.isNotBlank() }
                ?: tmdbId?.takeIf { it > 0L }?.let { "tmdb_tv_$it" }
                ?: contentId.ifBlank { "unknown" }
            if (seasonNumber != null && episodeNumber != null) {
                "ep:$safeSeries:s$seasonNumber:e$episodeNumber"
            } else {
                "ep:${contentId.ifBlank { safeSeries }}"
            }
        } else {
            val safeMovie = tmdbId?.takeIf { it > 0L }?.toString()
                ?: contentId.removePrefix("tmdb_").ifBlank { "unknown" }
            "movie:$safeMovie"
        }
    }

    fun formatRemainingCompact(remainingMs: Long): String {
        if (remainingMs <= 0L) return ""
        val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return if (hours > 0L) {
            if (mins > 0L) "${hours}h ${mins}m left" else "${hours}h left"
        } else {
            "${mins}m left"
        }
    }

    fun mergeAndBuild(
        downloads: List<DownloadedMediaEntity>,
        embedHistory: List<EmbedWatchHistoryEntry>,
        dismissedAtByKey: Map<String, Long> = emptyMap(),
        maxItems: Int = MAX_ITEMS,
    ): List<ContinueWatchingItem> {
        val builtInItems = downloads.mapNotNull { entity ->
            if (!entity.isCompletedPlayable) return@mapNotNull null
            val display = PlaybackProgressPolicy.computeDisplayProgress(
                positionMs = entity.lastPositionMs,
                durationMs = entity.durationMs,
            )
            // Must have meaningful progress (> 5s) and NOT satisfy completion (~95% / final 30s)
            if (!display.hasMeaningfulProgress || display.isCompleted) return@mapNotNull null

            val watchedAt = entity.lastWatchedAtMs ?: entity.updatedAtMs
            val key = buildDedupeKey(
                mediaType = entity.mediaType,
                contentId = entity.contentId,
                seriesId = entity.seriesId,
                tmdbId = entity.tmdbId,
                seasonNumber = entity.seasonNumber,
                episodeNumber = entity.episodeNumber,
            )
            val dismissedAt = dismissedAtByKey[key]
            if (dismissedAt != null && watchedAt <= dismissedAt) return@mapNotNull null

            val isEpisode = entity.mediaType.equals("episode", ignoreCase = true)
            val displayTitle = if (isEpisode) {
                entity.seriesTitle?.takeIf { it.isNotBlank() } ?: entity.title
            } else {
                entity.title
            }
            val displaySubtitle = if (isEpisode && entity.seasonNumber != null && entity.episodeNumber != null) {
                "S${entity.seasonNumber} • E${entity.episodeNumber}"
            } else {
                "Offline"
            }

            ContinueWatchingItem(
                dedupeKey = key,
                kind = ContinueWatchingKind.BUILT_IN_PLAYER,
                mediaType = if (isEpisode) "episode" else "movie",
                title = displayTitle,
                subtitle = displaySubtitle,
                posterUrl = entity.posterUrl,
                lastWatchedAtMs = watchedAt,
                downloadId = entity.id,
                positionMs = entity.lastPositionMs,
                durationMs = entity.durationMs,
                progressFraction = display.progressFraction,
                remainingLabel = if (display.remainingMs > 0L) formatRemainingCompact(display.remainingMs) else null,
                contentId = entity.contentId,
                seriesId = entity.seriesId,
                tmdbId = entity.tmdbId,
                anilistId = entity.anilistId,
                seasonNumber = entity.seasonNumber,
                episodeNumber = entity.episodeNumber,
            )
        }

        val embedItems = embedHistory.mapNotNull { entry ->
            if (entry.title.isBlank()) return@mapNotNull null
            val key = entry.entryKey.ifBlank {
                buildDedupeKey(
                    mediaType = entry.mediaType,
                    contentId = entry.contentId,
                    seriesId = entry.seriesId,
                    tmdbId = entry.tmdbId,
                    seasonNumber = entry.seasonNumber,
                    episodeNumber = entry.episodeNumber,
                )
            }
            val dismissedAt = dismissedAtByKey[key]
            if (dismissedAt != null && entry.lastWatchedAtMs <= dismissedAt) return@mapNotNull null

            val isEpisode = entry.mediaType.equals("episode", ignoreCase = true) ||
                entry.mediaType.equals("tv", ignoreCase = true)
            val displaySubtitle = entry.subtitle.ifBlank {
                if (isEpisode && entry.seasonNumber != null && entry.episodeNumber != null) {
                    "S${entry.seasonNumber} • E${entry.episodeNumber}"
                } else {
                    "Stream"
                }
            }

            ContinueWatchingItem(
                dedupeKey = key,
                kind = ContinueWatchingKind.EMBED_PLAYER,
                mediaType = if (isEpisode) "episode" else "movie",
                title = entry.title,
                subtitle = displaySubtitle,
                posterUrl = entry.posterUrl,
                lastWatchedAtMs = entry.lastWatchedAtMs,
                // Always neutral for embedded player — never fabricate progress
                downloadId = null,
                positionMs = 0L,
                durationMs = 0L,
                progressFraction = 0f,
                remainingLabel = null,
                contentId = entry.contentId,
                seriesId = entry.seriesId,
                tmdbId = entry.tmdbId,
                anilistId = entry.anilistId,
                seasonNumber = entry.seasonNumber,
                episodeNumber = entry.episodeNumber,
                embedUrl = entry.embedUrl.takeIf { it.isNotBlank() },
            )
        }

        // Dedupe: keep most recent; tie-break prefers BUILT_IN_PLAYER (has real resume progress)
        val mergedByKey = linkedMapOf<String, ContinueWatchingItem>()
        (builtInItems + embedItems).forEach { candidate ->
            val existing = mergedByKey[candidate.dedupeKey]
            if (existing == null ||
                candidate.lastWatchedAtMs > existing.lastWatchedAtMs ||
                (candidate.lastWatchedAtMs == existing.lastWatchedAtMs &&
                    candidate.kind == ContinueWatchingKind.BUILT_IN_PLAYER &&
                    existing.kind == ContinueWatchingKind.EMBED_PLAYER)
            ) {
                mergedByKey[candidate.dedupeKey] = candidate
            }
        }

        return mergedByKey.values
            .sortedWith(
                compareByDescending<ContinueWatchingItem> { it.lastWatchedAtMs }
                    .thenBy { if (it.kind == ContinueWatchingKind.BUILT_IN_PLAYER) 0 else 1 }
            )
            .take(maxItems.coerceAtLeast(0))
    }

    fun recordEmbedEntry(
        existing: List<EmbedWatchHistoryEntry>,
        newEntry: EmbedWatchHistoryEntry,
        maxItems: Int = MAX_ITEMS,
    ): List<EmbedWatchHistoryEntry> {
        val key = newEntry.entryKey.ifBlank {
            buildDedupeKey(
                mediaType = newEntry.mediaType,
                contentId = newEntry.contentId,
                seriesId = newEntry.seriesId,
                tmdbId = newEntry.tmdbId,
                seasonNumber = newEntry.seasonNumber,
                episodeNumber = newEntry.episodeNumber,
            )
        }
        val normalized = newEntry.copy(entryKey = key)
        return (listOf(normalized) + existing.filterNot { it.entryKey == key })
            .sortedByDescending { it.lastWatchedAtMs }
            .take(maxItems.coerceAtLeast(0))
    }

    fun removeEmbedEntry(
        existing: List<EmbedWatchHistoryEntry>,
        dedupeKey: String,
    ): List<EmbedWatchHistoryEntry> = existing.filterNot { it.entryKey == dedupeKey }
}
