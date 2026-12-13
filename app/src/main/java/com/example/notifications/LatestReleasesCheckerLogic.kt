package com.example.notifications

import com.cinetra.shared.util.ReleaseEligibilityGate
import java.time.LocalDate

data class ReleaseCandidate(
    val tmdbId: Long,
    val mediaType: String, // "movie" or "tv"
    val title: String,
    val releaseDate: String,
    val posterUrl: String = "",
)

data class CheckEvaluation(
    val newToSeedOnly: List<ReleaseCandidate>,
    val toNotifyIndividually: List<ReleaseCandidate>,
    val extraOverflowCount: Int,
    val allNextSeenKeys: Set<String>,
    val shouldMarkSeeded: Boolean,
)

object LatestReleasesCheckerLogic {
    const val MAX_INDIVIDUAL_NOTIFICATIONS = 3
    const val MAX_SEEN_KEYS_RETENTION = 500
    const val LATEST_WINDOW_DAYS = 45L

    fun buildDedupeKey(mediaType: String, tmdbId: Long): String {
        val normalizedType = when (mediaType.trim().lowercase()) {
            "tv", "series", "tv_series" -> "tv"
            else -> "movie"
        }
        return "${normalizedType}_$tmdbId"
    }

    /**
     * Evaluates newly fetched Latest Releases candidates against the persisted seen set.
     * - Only considers valid positive IDs and items released on or before [today] (matching
     *   Home's ReleaseEligibilityGate).
     * - On first successful run ([isSeeded] == false), silently seeds all eligible candidates
     *   so users aren't spammed with existing catalog titles.
     * - On subsequent runs, returns genuinely unseen items capped at [maxIndividual] individual
     *   notifications plus [extraOverflowCount] for a single summary notification.
     */
    fun evaluateLatestReleasesCheck(
        candidates: List<ReleaseCandidate>,
        alreadySeenKeys: Set<String>,
        isSeeded: Boolean,
        today: LocalDate = LocalDate.now(),
        maxIndividual: Int = MAX_INDIVIDUAL_NOTIFICATIONS,
    ): CheckEvaluation {
        val earliestAllowedDate = today.minusDays(LATEST_WINDOW_DAYS)

        val eligibleUnique = LinkedHashMap<String, ReleaseCandidate>()
        for (item in candidates) {
            if (item.tmdbId <= 0L) continue
            val parsedDate = ReleaseEligibilityGate.parseDate(item.releaseDate) ?: continue
            if (!ReleaseEligibilityGate.isReleased(item.releaseDate, today)) continue
            if (parsedDate.isBefore(earliestAllowedDate)) continue
            val key = buildDedupeKey(item.mediaType, item.tmdbId)
            if (key !in eligibleUnique) {
                eligibleUnique[key] = item.copy(
                    mediaType = if (key.startsWith("tv_")) "tv" else "movie",
                )
            }
        }

        val currentKeys = eligibleUnique.keys
        val mergedSeen = buildMergedSeenKeys(alreadySeenKeys, currentKeys)

        if (!isSeeded) {
            return CheckEvaluation(
                newToSeedOnly = eligibleUnique.values.toList(),
                toNotifyIndividually = emptyList(),
                extraOverflowCount = 0,
                allNextSeenKeys = mergedSeen,
                shouldMarkSeeded = true,
            )
        }

        val unseen = eligibleUnique.entries
            .filter { (key, _) -> key !in alreadySeenKeys }
            .map { it.value }

        val safeMax = maxIndividual.coerceAtLeast(1)
        val individual = unseen.take(safeMax)
        val overflow = (unseen.size - individual.size).coerceAtLeast(0)

        return CheckEvaluation(
            newToSeedOnly = emptyList(),
            toNotifyIndividually = individual,
            extraOverflowCount = overflow,
            allNextSeenKeys = mergedSeen,
            shouldMarkSeeded = false,
        )
    }

    fun buildMergedSeenKeys(existing: Set<String>, incoming: Set<String>): Set<String> {
        val combined = LinkedHashSet<String>(incoming.size + existing.size)
        // Put incoming first so active catalog entries are preserved during retention pruning.
        combined.addAll(incoming)
        combined.addAll(existing)
        return if (combined.size > MAX_SEEN_KEYS_RETENTION) {
            combined.take(MAX_SEEN_KEYS_RETENTION).toSet()
        } else {
            combined
        }
    }

    fun shouldPostLocalNotification(
        alertsEnabled: Boolean,
        hasPermission: Boolean,
    ): Boolean = alertsEnabled && hasPermission

    fun formatReleaseNotificationTitle(candidate: ReleaseCandidate): String {
        return "🎬 New in Latest Releases"
    }

    fun formatReleaseNotificationBody(candidate: ReleaseCandidate): String {
        val year = candidate.releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
        val kind = if (candidate.mediaType.equals("tv", ignoreCase = true)) "TV Series" else "Movie"
        return if (year != null) {
            "${candidate.title} ($year) • $kind"
        } else {
            "${candidate.title} • $kind"
        }
    }

    fun formatSummaryNotificationBody(extraCount: Int, sampleTitle: String? = null): String {
        return if (!sampleTitle.isNullOrBlank()) {
            "Plus $extraCount more new release(s) including $sampleTitle."
        } else {
            "$extraCount more new release(s) arrived in Latest Releases."
        }
    }
}
