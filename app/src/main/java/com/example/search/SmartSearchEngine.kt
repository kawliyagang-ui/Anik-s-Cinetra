package com.example.search

import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SearchMediaFilter(val label: String, val legacyKey: String) {
    ALL("All", "All"),
    MOVIES("Movies", "Movies"),
    TV("TV", "TV Shows");

    companion object {
        fun fromLegacy(value: String): SearchMediaFilter = when {
            value.equals("Movies", ignoreCase = true) || value.equals("movie", ignoreCase = true) -> MOVIES
            value.equals("TV Shows", ignoreCase = true) || value.equals("TV", ignoreCase = true) || value.equals("tv", ignoreCase = true) -> TV
            else -> ALL
        }
    }
}

enum class SearchSortOption(val label: String, val tmdbDiscoverSortBy: String) {
    RELEVANCE("Relevance", "popularity.desc"),
    RATING("Rating", "vote_average.desc"),
    NEWEST("Newest", "primary_release_date.desc"),
    POPULAR("Popular", "popularity.desc");

    fun tmdbTvDiscoverSortBy(): String = when (this) {
        NEWEST -> "first_air_date.desc"
        else -> tmdbDiscoverSortBy
    }
}

data class PopularSearchChip(
    val id: String,
    val label: String,
    val genreId: Int? = null,
    val languageCode: String? = null,
    val fallbackQuery: String? = null,
) {
    companion object {
        val DEFAULT_CHIPS: List<PopularSearchChip> = listOf(
            PopularSearchChip(id = "genre_action", label = "Action", genreId = 28),
            PopularSearchChip(id = "genre_thriller", label = "Thriller", genreId = 53),
            PopularSearchChip(id = "genre_horror", label = "Horror", genreId = 27),
            PopularSearchChip(id = "genre_romance", label = "Romance", genreId = 10749),
            PopularSearchChip(id = "genre_comedy", label = "Comedy", genreId = 35),
            PopularSearchChip(id = "genre_animation", label = "Animation", genreId = 16),
            PopularSearchChip(id = "lang_bangla", label = "Bangla", languageCode = "bn"),
        )
    }
}

data class ParsedSearchQuery(
    val raw: String,
    val normalized: String,
    val textQuery: String,
    val yearFilter: Int? = null,
    val isBengaliScript: Boolean = false,
    val isBanglaIntent: Boolean = false,
)

data class SearchHistoryItem(
    val query: String,
    val timestampMs: Long,
    val resultType: String? = null,
    val resultTitle: String? = null,
    val tmdbId: Long? = null,
)

/**
 * Pure, normalized candidate used by [SmartSearchRanker] for fuzzy scoring, filtering,
 * deduplication, and "Did you mean...?" suggestions across local and TMDB results.
 */
data class SearchRankableItem(
    val id: String,
    val tmdbId: Long?,
    val mediaType: String, // "movie", "tv", "person"
    val title: String,
    val originalTitle: String = "",
    val alternativeTitles: List<String> = emptyList(),
    val year: Int? = null,
    val rating: Double = 0.0,
    val popularity: Double = 0.0,
    val languageCode: String = "",
    val genres: List<String> = emptyList(),
    val hasImage: Boolean = false,
) {
    val dedupeKey: String
        get() = if (tmdbId != null && tmdbId > 0L) "${mediaType}_$tmdbId" else "${mediaType}_$id"
}

/**
 * On-device search history rules: max 30 items, case-insensitive deduplication,
 * repeats promoted to the top, newest first. Never uploaded.
 */
object SearchHistoryPolicy {
    const val MAX_ITEMS = 30

    fun normalizeKey(query: String): String =
        query.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    fun addOrPromote(
        existing: List<SearchHistoryItem>,
        query: String,
        timestampMs: Long,
        resultType: String? = null,
        resultTitle: String? = null,
        tmdbId: Long? = null,
    ): List<SearchHistoryItem> {
        val cleaned = query.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isBlank()) return existing
        val key = normalizeKey(cleaned)
        val entry = SearchHistoryItem(
            query = cleaned,
            timestampMs = timestampMs,
            resultType = resultType?.takeIf { it.isNotBlank() },
            resultTitle = resultTitle?.takeIf { it.isNotBlank() },
            tmdbId = tmdbId?.takeIf { it > 0L },
        )
        return (listOf(entry) + existing.filterNot { normalizeKey(it.query) == key })
            .take(MAX_ITEMS)
    }

    fun deleteOne(
        existing: List<SearchHistoryItem>,
        query: String,
    ): List<SearchHistoryItem> {
        val key = normalizeKey(query)
        if (key.isEmpty()) return existing
        return existing.filterNot { normalizeKey(it.query) == key }
    }

    fun clearAll(): List<SearchHistoryItem> = emptyList()
}

/**
 * Pure query parser, fuzzy matcher, ranker, deduplicator, highlighter, and spelling suggester.
 */
object SmartSearchRanker {
    private val YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2})\\b")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    // Keep ASCII letters/digits, Bengali Unicode block (\u0980-\u09FF), other Unicode letters/digits, and spaces
    private val PUNCT_STRIP_REGEX = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")

    private val ROMANIZED_BANGLA_TERMS = setOf(
        "bangla", "bengali", "bangali", "kolkata", "tollywood", "dhallywood", "natok", "chobi",
    )

    fun normalize(text: String): String =
        text.trim()
            .replace(PUNCT_STRIP_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .lowercase(Locale.ROOT)
            .trim()

    fun isBengaliScript(text: String): Boolean =
        text.any { ch -> ch in '\u0980'..'\u09FF' }

    fun parseQuery(raw: String): ParsedSearchQuery {
        val collapsed = raw.trim().replace(MULTI_SPACE_REGEX, " ")
        val yearMatches = YEAR_REGEX.findAll(collapsed).toList()
        var extractedYear: Int? = null
        var textWithoutYear = collapsed

        // Extract year only when non-year text also exists (so standalone "2019" remains searchable).
        if (yearMatches.isNotEmpty()) {
            val candidate = yearMatches.last()
            val remainder = collapsed.removeRange(candidate.range).replace(MULTI_SPACE_REGEX, " ").trim()
            val parsedYear = candidate.value.toIntOrNull()
            if (remainder.isNotBlank() && parsedYear != null && parsedYear in 1900..2099) {
                extractedYear = parsedYear
                textWithoutYear = remainder
            }
        }

        val normalizedText = normalize(textWithoutYear)
        val tokens = normalizedText.split(' ').filter { it.isNotBlank() }
        val banglaScript = isBengaliScript(collapsed)
        val banglaIntent = banglaScript || tokens.any { it in ROMANIZED_BANGLA_TERMS }

        return ParsedSearchQuery(
            raw = raw,
            normalized = normalize(collapsed),
            textQuery = textWithoutYear,
            yearFilter = extractedYear,
            isBengaliScript = banglaScript,
            isBanglaIntent = banglaIntent,
        )
    }

    fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            for (j in 0..b.length) {
                prev[j] = curr[j]
            }
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Double {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        if (na == nb) return 1.0
        val maxLen = max(na.length, nb.length)
        return (1.0 - levenshteinDistance(na, nb).toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    fun scoreCandidate(
        item: SearchRankableItem,
        parsed: ParsedSearchQuery,
    ): Double {
        val q = normalize(parsed.textQuery)
        if (q.isEmpty()) return item.rating * 10.0 + ln(1.0 + item.popularity.coerceAtLeast(0.0)) * 15.0

        val normTitle = normalize(item.title)
        val normOriginal = normalize(item.originalTitle)
        val normAlts = item.alternativeTitles.map(::normalize).filter { it.isNotBlank() }

        var score = 0.0
        val titleWords = normTitle.split(' ').filter { it.isNotBlank() }
        val queryWords = q.split(' ').filter { it.isNotBlank() }

        when {
            normTitle == q -> score += 1000.0
            normOriginal.isNotBlank() && normOriginal == q -> score += 900.0
            normAlts.any { it == q } -> score += 850.0
            normTitle.startsWith(q) -> score += 750.0
            normOriginal.isNotBlank() && normOriginal.startsWith(q) -> score += 700.0
            normAlts.any { it.startsWith(q) } -> score += 650.0
            titleWords.any { it.startsWith(q) } -> score += 550.0
            queryWords.size > 1 && queryWords.all { qw -> titleWords.any { it.startsWith(qw) } } -> score += 520.0
            normTitle.contains(q) -> score += 380.0
            normOriginal.contains(q) -> score += 320.0
            normAlts.any { it.contains(q) } -> score += 300.0
            else -> {
                val bestSim = max(
                    similarity(q, normTitle),
                    max(
                        if (normOriginal.isNotBlank()) similarity(q, normOriginal) else 0.0,
                        normAlts.maxOfOrNull { similarity(q, it) } ?: 0.0,
                    ),
                )
                val bestWordSim = if (titleWords.isNotEmpty() && queryWords.isNotEmpty()) {
                    queryWords.map { qw ->
                        titleWords.maxOfOrNull { tw -> similarity(qw, tw) } ?: 0.0
                    }.average()
                } else {
                    0.0
                }
                val combinedSim = max(bestSim, bestWordSim * 0.92)
                if (combinedSim >= 0.55) {
                    score += combinedSim * 300.0
                }
            }
        }

        // Boost Bangla-language items gently when the user queries in Bengali script or Romanized Bangla intent.
        if (parsed.isBanglaIntent && item.languageCode.equals("bn", ignoreCase = true)) {
            score += 140.0
        }

        // Year match bonus / mild mismatch penalty
        if (parsed.yearFilter != null && item.year != null) {
            if (item.year == parsed.yearFilter) {
                score += 260.0
            } else {
                score -= 120.0
            }
        }

        // Tie-breakers: media image presence, popularity, and rating
        if (item.hasImage) score += 20.0
        score += item.rating.coerceIn(0.0, 10.0) * 12.0
        score += ln(1.0 + item.popularity.coerceAtLeast(0.0)) * 18.0
        return score
    }

    fun <T> dedupeByIdentity(
        items: List<T>,
        keySelector: (T) -> String,
    ): List<T> = items.distinctBy(keySelector)

    fun filterAndSort(
        items: List<SearchRankableItem>,
        mediaFilter: SearchMediaFilter,
        genreFilter: String?,
        yearFilter: Int?,
        sortOption: SearchSortOption,
        parsedQuery: ParsedSearchQuery,
    ): List<SearchRankableItem> {
        val effectiveYear = yearFilter ?: parsedQuery.yearFilter
        val filtered = items
            .distinctBy { it.dedupeKey }
            .filter { item ->
                when (mediaFilter) {
                    SearchMediaFilter.ALL -> true
                    SearchMediaFilter.MOVIES -> item.mediaType == "movie"
                    SearchMediaFilter.TV -> item.mediaType == "tv"
                }
            }
            .filter { item ->
                genreFilter.isNullOrBlank() ||
                    item.genres.any { it.equals(genreFilter, ignoreCase = true) }
            }
            .filter { item ->
                effectiveYear == null || item.year == effectiveYear
            }

        return when (sortOption) {
            SearchSortOption.RELEVANCE -> filtered.sortedWith(
                compareByDescending<SearchRankableItem> { scoreCandidate(it, parsedQuery) }
                    .thenByDescending { it.hasImage }
                    .thenByDescending { it.rating },
            )
            SearchSortOption.RATING -> filtered.sortedWith(
                compareByDescending<SearchRankableItem> { it.rating }
                    .thenByDescending { it.popularity },
            )
            SearchSortOption.NEWEST -> filtered.sortedWith(
                compareByDescending<SearchRankableItem> { it.year ?: 0 }
                    .thenByDescending { it.rating },
            )
            SearchSortOption.POPULAR -> filtered.sortedWith(
                compareByDescending<SearchRankableItem> { it.popularity }
                    .thenByDescending { it.rating },
            )
        }
    }

    /**
     * Suggests the closest title for near-miss misspellings when results are empty or weak.
     */
    fun suggestSpelling(
        rawQuery: String,
        candidateTitles: Iterable<String>,
    ): String? {
        val q = normalize(parseQuery(rawQuery).textQuery)
        if (q.length < 3) return null

        var bestTitle: String? = null
        var bestScore = 0.0

        for (title in candidateTitles) {
            val cleaned = title.trim()
            if (cleaned.isBlank()) continue
            val normTitle = normalize(cleaned)
            if (normTitle.isBlank() || normTitle == q) continue

            val dist = levenshteinDistance(q, normTitle)
            val sim = 1.0 - dist.toDouble() / max(q.length, normTitle.length).toDouble()
            val maxAllowedDist = when {
                q.length <= 4 -> 1
                q.length <= 8 -> 2
                else -> 3
            }

            if (dist <= maxAllowedDist && sim >= 0.62 && sim > bestScore) {
                bestScore = sim
                bestTitle = cleaned
            } else {
                // Also check prefix-window word matching for multi-word titles (e.g. "avngers" -> "Avengers")
                val words = normTitle.split(' ').filter { it.length >= 3 }
                for (w in words) {
                    val wd = levenshteinDistance(q, w)
                    val ws = 1.0 - wd.toDouble() / max(q.length, w.length).toDouble()
                    if (wd <= 2 && ws >= 0.72 && ws > bestScore) {
                        bestScore = ws
                        bestTitle = cleaned
                    }
                }
            }
        }
        return bestTitle
    }

    /**
     * Finds non-overlapping character ranges inside [text] matching query tokens or prefix
     * for visual highlighting in instant suggestions.
     */
    fun highlightRanges(text: String, query: String): List<IntRange> {
        val qTrim = query.trim()
        if (text.isEmpty() || qTrim.isEmpty()) return emptyList()

        val textLower = text.lowercase(Locale.ROOT)
        val parsed = parseQuery(qTrim)
        val tokens = (listOf(parsed.textQuery.trim()) +
            parsed.textQuery.trim().split(MULTI_SPACE_REGEX))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.length >= 2 }
            .distinct()
            .sortedByDescending { it.length }

        if (tokens.isEmpty()) {
            val single = qTrim.lowercase(Locale.ROOT)
            val idx = textLower.indexOf(single)
            return if (idx >= 0) listOf(idx until (idx + single.length)) else emptyList()
        }

        val rawRanges = mutableListOf<IntRange>()
        for (token in tokens) {
            var start = 0
            while (start < textLower.length) {
                val idx = textLower.indexOf(token, startIndex = start)
                if (idx < 0) break
                rawRanges += idx until (idx + token.length)
                start = idx + token.length
            }
        }
        if (rawRanges.isEmpty()) return emptyList()

        // Merge overlapping/adjacent ranges
        val sorted = rawRanges.sortedBy { it.first }
        val merged = mutableListOf<IntRange>()
        var current = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.first <= current.last + 1) {
                current = current.first..max(current.last, next.last)
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }
}

/**
 * Lightweight bounded in-memory suggestion cache with TTL to keep typing instant and flicker-free.
 */
class SearchSuggestionCache<T>(
    private val maxEntries: Int = 40,
    private val ttlMs: Long = 3 * 60 * 1000L,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class CacheEntry<T>(val value: T, val storedAtMs: Long)

    private val map = object : LinkedHashMap<String, CacheEntry<T>>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<T>>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: String): T? {
        val entry = map[key] ?: return null
        if (clockMs() - entry.storedAtMs > ttlMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: String, value: T) {
        map[key] = CacheEntry(value, clockMs())
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size
}

/**
 * Cancellable search debouncer (default 300ms) with stale-request generation tracking.
 */
class SearchDebouncer(
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
) {
    private var activeJob: Job? = null
    private var generation: Long = 0L

    fun submit(
        scope: CoroutineScope,
        immediate: Boolean = false,
        block: suspend (requestId: Long, isLatest: () -> Boolean) -> Unit,
    ): Long {
        activeJob?.cancel()
        val myGen = ++generation
        activeJob = scope.launch {
            if (!immediate && debounceMs > 0L) {
                delay(debounceMs)
            }
            if (myGen == generation) {
                block(myGen) { myGen == generation }
            }
        }
        return myGen
    }

    fun cancel() {
        generation++
        activeJob?.cancel()
        activeJob = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 300L
    }
}
