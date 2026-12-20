package com.example.ai

import com.cinetra.shared.model.LiveSportsChannel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Shared AI data models and pure, JVM-testable logic for Cinetra v1.9.0.
 * Zero Android dependencies here so every rule is fast and directly unit-testable.
 */
object AiConstants {
    const val DEFAULT_DAILY_LIMIT = 30
    const val DHAKA_TIMEZONE_ID = "Asia/Dhaka"

    const val TTL_SEARCH_INTENT_MS = 30 * 60 * 1000L       // 30 minutes
    const val TTL_RECOMMENDATIONS_MS = 6 * 60 * 60 * 1000L // 6 hours
    const val TTL_BANGLA_SUMMARY_MS = 7 * 24 * 60 * 60 * 1000L // 7 days
    const val TTL_CHANNEL_FINDER_MS = 15 * 60 * 1000L      // 15 minutes
    const val TTL_CHAT_MS = 10 * 60 * 1000L                // 10 minutes

    const val LIMIT_REACHED_MESSAGE =
        "আজকের AI সীমা শেষ (%d/%d)। রাত ১২টা (ঢাকা সময়) আবার চেষ্টা করুন।\nDaily AI limit reached (%d/%d). Resets at midnight Asia/Dhaka."
    const val AI_UNAVAILABLE_MESSAGE =
        "AI unavailable right now. Showing standard results instead."
}

data class AiQuotaState(
    val used: Int,
    val limit: Int,
    val dateKey: String,
) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)
    val isReached: Boolean get() = used >= limit
    fun limitMessage(): String = String.format(
        Locale.US,
        AiConstants.LIMIT_REACHED_MESSAGE,
        used,
        limit,
        used,
        limit,
    )
}

/**
 * Tracks per-user daily AI request quota resetting strictly at Asia/Dhaka midnight.
 */
object AiDailyLimitTracker {
    fun dhakaDateKey(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(AiConstants.DHAKA_TIMEZONE_ID)
        }
        return formatter.format(Date(epochMs))
    }

    fun evaluate(
        storedDateKey: String?,
        storedCount: Int,
        limit: Int = AiConstants.DEFAULT_DAILY_LIMIT,
        nowMs: Long,
    ): AiQuotaState {
        val safeLimit = limit.coerceIn(1, 200)
        val today = dhakaDateKey(nowMs)
        val effectiveCount = if (storedDateKey == today) storedCount.coerceAtLeast(0) else 0
        return AiQuotaState(used = effectiveCount, limit = safeLimit, dateKey = today)
    }

    fun canConsume(state: AiQuotaState): Boolean = state.used < state.limit

    fun recordUse(state: AiQuotaState): AiQuotaState = state.copy(used = (state.used + 1).coerceAtMost(state.limit))
}

data class AiCacheEntry(
    val value: String,
    val savedAtMs: Long,
    val ttlMs: Long,
) {
    fun isExpired(nowMs: Long): Boolean = (nowMs - savedAtMs) >= ttlMs || nowMs < savedAtMs
}

object AiCachePolicy {
    fun buildKey(action: String, vararg parts: String): String {
        val normalized = parts.joinToString("|") { p ->
            p.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        }
        return "$action::$normalized"
    }

    fun isValid(entry: AiCacheEntry?, nowMs: Long): Boolean {
        if (entry == null || entry.value.isBlank() || entry.ttlMs <= 0L) return false
        return !entry.isExpired(nowMs)
    }
}

data class SafeCatalogSummary(
    val id: Int,
    val mediaType: String,
    val title: String,
    val genres: String = "",
    val year: String = "",
)

data class SafeChannelSummary(
    val name: String,
    val group: String,
)

/**
 * Strips any stream URL, Admin link, token, PIN, or secret before sending payloads to the AI proxy
 * or displaying AI replies.
 */
object AiPayloadSanitizer {
    private val urlRegex = Regex("""\b(?:https?|m3u8|mpd|rtmp|rtsp)://\S+""", RegexOption.IGNORE_CASE)
    private val sensitiveFieldRegex = Regex(
        """stream\s*url|admin\s*link|token|secret|password|\bpin\b|api[_\s-]?key|authorization""",
        RegexOption.IGNORE_CASE,
    )

    fun stripUrls(raw: String): String =
        raw.replace(urlRegex, "")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .trim()

    fun sanitizeChannels(channels: List<LiveSportsChannel>, maxItems: Int = 120): List<SafeChannelSummary> =
        channels.asSequence()
            .map { ch ->
                SafeChannelSummary(
                    name = stripUrls(ch.name).take(80),
                    group = stripUrls(ch.groupTitle).take(60).ifBlank { "General" },
                )
            }
            .filter { it.name.isNotBlank() && !sensitiveFieldRegex.containsMatchIn(it.name) }
            .take(maxItems)
            .toList()

    fun sanitizeCatalog(items: List<SafeCatalogSummary>, maxItems: Int = 50): List<SafeCatalogSummary> =
        items.asSequence()
            .map { item ->
                item.copy(
                    mediaType = if (item.mediaType == "tv") "tv" else "movie",
                    title = stripUrls(item.title).take(100),
                    genres = stripUrls(item.genres).take(120),
                    year = stripUrls(item.year).take(10),
                )
            }
            .filter { it.title.isNotBlank() && !sensitiveFieldRegex.containsMatchIn(it.title) }
            .take(maxItems)
            .toList()

    fun sanitizeChannelJsonArray(channels: List<LiveSportsChannel>): JSONArray {
        val arr = JSONArray()
        for (ch in sanitizeChannels(channels)) {
            arr.put(
                JSONObject().apply {
                    put("name", ch.name)
                    put("group", ch.group)
                }
            )
        }
        return arr
    }

    fun sanitizeCatalogJsonArray(items: List<SafeCatalogSummary>): JSONArray {
        val arr = JSONArray()
        for (item in sanitizeCatalog(items)) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("mediaType", item.mediaType)
                    put("title", item.title)
                    put("genres", item.genres)
                    put("year", item.year)
                }
            )
        }
        return arr
    }
}

data class AiSearchIntent(
    val keywords: String,
    val mediaType: String = "all", // all | movie | tv
    val genres: List<String> = emptyList(),
    val language: String = "",
    val yearHint: String = "",
    val explanation: String = "",
)

data class AiRecommendationItem(
    val id: Int,
    val mediaType: String,
    val title: String,
    val reason: String,
)

data class AiMatchedChannelRef(
    val name: String,
    val group: String,
    val confidence: String,
)

data class AiChannelFinderResult(
    val reply: String,
    val matchedChannels: List<AiMatchedChannelRef>,
    val note: String,
)

data class AiSuggestedTitleRef(
    val id: Int,
    val mediaType: String,
    val title: String,
)

data class AiChatResult(
    val reply: String,
    val suggestedTitles: List<AiSuggestedTitleRef>,
    val suggestedChannels: List<AiMatchedChannelRef>,
)

object AiResponseParser {
    fun parseSearchIntent(rawJson: String, fallbackQuery: String): AiSearchIntent {
        return try {
            val obj = JSONObject(rawJson)
            val keywords = AiPayloadSanitizer.stripUrls(obj.optString("keywords", "")).ifBlank { fallbackQuery.trim() }
            val mediaType = when (obj.optString("mediaType", "all").lowercase(Locale.ROOT).trim()) {
                "movie" -> "movie"
                "tv", "series" -> "tv"
                else -> "all"
            }
            val genresArr = obj.optJSONArray("genres") ?: JSONArray()
            val genres = buildList {
                for (i in 0 until genresArr.length()) {
                    val g = AiPayloadSanitizer.stripUrls(genresArr.optString(i, ""))
                    if (g.isNotBlank()) add(g)
                }
            }
            AiSearchIntent(
                keywords = keywords,
                mediaType = mediaType,
                genres = genres,
                language = AiPayloadSanitizer.stripUrls(obj.optString("language", "")),
                yearHint = AiPayloadSanitizer.stripUrls(obj.optString("yearHint", "")),
                explanation = AiPayloadSanitizer.stripUrls(obj.optString("explanation", "")),
            )
        } catch (_: Exception) {
            AiSearchIntent(keywords = fallbackQuery.trim())
        }
    }

    fun parseRecommendations(rawJson: String): List<AiRecommendationItem> {
        return try {
            val obj = JSONObject(rawJson)
            val arr = obj.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optInt("id", 0)
                    val title = AiPayloadSanitizer.stripUrls(item.optString("title", ""))
                    if (title.isBlank()) continue
                    add(
                        AiRecommendationItem(
                            id = id,
                            mediaType = if (item.optString("mediaType", "movie") == "tv") "tv" else "movie",
                            title = title,
                            reason = AiPayloadSanitizer.stripUrls(item.optString("reason", "")),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseBanglaSummary(rawJson: String): String {
        return try {
            val obj = JSONObject(rawJson)
            AiPayloadSanitizer.stripUrls(obj.optString("summaryBn", ""))
                .ifBlank { AiPayloadSanitizer.stripUrls(obj.optString("reply", "")) }
        } catch (_: Exception) {
            ""
        }
    }

    fun parseChannelFinder(rawJson: String): AiChannelFinderResult {
        return try {
            val obj = JSONObject(rawJson)
            val reply = AiPayloadSanitizer.stripUrls(obj.optString("reply", ""))
            val note = AiPayloadSanitizer.stripUrls(obj.optString("note", ""))
            val arr = obj.optJSONArray("matchedChannels") ?: JSONArray()
            val matches = buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val name = AiPayloadSanitizer.stripUrls(item.optString("name", ""))
                    if (name.isBlank()) continue
                    add(
                        AiMatchedChannelRef(
                            name = name,
                            group = AiPayloadSanitizer.stripUrls(item.optString("group", "General")).ifBlank { "General" },
                            confidence = item.optString("confidence", "medium").lowercase(Locale.ROOT),
                        )
                    )
                }
            }
            AiChannelFinderResult(reply = reply, matchedChannels = matches, note = note)
        } catch (_: Exception) {
            AiChannelFinderResult(reply = "", matchedChannels = emptyList(), note = "")
        }
    }

    fun parseChat(rawJson: String): AiChatResult {
        return try {
            val obj = JSONObject(rawJson)
            val reply = AiPayloadSanitizer.stripUrls(obj.optString("reply", ""))
            val titlesArr = obj.optJSONArray("suggestedTitles") ?: JSONArray()
            val titles = buildList {
                for (i in 0 until titlesArr.length()) {
                    val item = titlesArr.optJSONObject(i) ?: continue
                    val title = AiPayloadSanitizer.stripUrls(item.optString("title", ""))
                    if (title.isBlank()) continue
                    add(
                        AiSuggestedTitleRef(
                            id = item.optInt("id", 0),
                            mediaType = if (item.optString("mediaType", "movie") == "tv") "tv" else "movie",
                            title = title,
                        )
                    )
                }
            }
            val chArr = obj.optJSONArray("suggestedChannels") ?: JSONArray()
            val channels = buildList {
                for (i in 0 until chArr.length()) {
                    val item = chArr.optJSONObject(i) ?: continue
                    val name = AiPayloadSanitizer.stripUrls(item.optString("name", ""))
                    if (name.isBlank()) continue
                    add(
                        AiMatchedChannelRef(
                            name = name,
                            group = AiPayloadSanitizer.stripUrls(item.optString("group", "General")).ifBlank { "General" },
                            confidence = "medium",
                        )
                    )
                }
            }
            AiChatResult(reply = reply, suggestedTitles = titles, suggestedChannels = channels)
        } catch (_: Exception) {
            AiChatResult(reply = "", suggestedTitles = emptyList(), suggestedChannels = emptyList())
        }
    }
}

/**
 * Maps AI search intent into a concrete catalogue query string with safe fallback.
 */
object AiSearchIntentMapper {
    fun buildEffectiveQuery(intent: AiSearchIntent?, rawUserQuery: String): String {
        val fallback = rawUserQuery.trim()
        if (intent == null) return fallback
        val core = intent.keywords.trim()
        if (core.isNotBlank()) return core
        if (intent.genres.isNotEmpty()) return intent.genres.joinToString(" ")
        return fallback
    }

    fun shouldFallbackToKeywordSearch(
        aiEnabled: Boolean,
        proxyConfigured: Boolean,
        quotaReached: Boolean,
    ): Boolean = !aiEnabled || !proxyConfigured || quotaReached
}

/**
 * Matches a match fixture hint or AI channel suggestion against ONLY published Live Sports channels.
 * Never returns a low-confidence guess — returns null when uncertain so UI shows "Channel not confirmed".
 */
object AiChannelMatcher {
    private const val MIN_CONFIDENCE_SCORE = 0.60

    fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\b(hd|fhd|uhd|4k|sd|live|tv|channel|bd)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun matchConfident(
        hint: String,
        publishedChannels: List<LiveSportsChannel>,
    ): LiveSportsChannel? {
        val cleanHint = hint.trim()
        if (cleanHint.isBlank() || publishedChannels.isEmpty()) return null

        val lowerHint = cleanHint.lowercase(Locale.ROOT)
        // 1) Exact case-insensitive name match
        publishedChannels.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == lowerHint }
            ?.let { return it }

        val normHint = normalize(cleanHint)
        if (normHint.isBlank()) return null
        val hintTokens = normHint.split(" ").filter { it.length >= 2 }.toSet()
        if (hintTokens.isEmpty()) return null

        var bestChannel: LiveSportsChannel? = null
        var bestScore = 0.0

        for (channel in publishedChannels) {
            val normName = normalize(channel.name)
            val normGroup = normalize(channel.groupTitle)
            if (normName.isBlank()) continue

            val score = when {
                normName == normHint -> 1.0
                normName.contains(normHint) || normHint.contains(normName) -> {
                    val shorter = minOf(normName.length, normHint.length).toDouble()
                    val longer = maxOf(normName.length, normHint.length).toDouble()
                    (0.72 + 0.25 * (shorter / longer)).coerceAtMost(0.97)
                }
                else -> {
                    val chTokens = (normName.split(" ") + normGroup.split(" ")).filter { it.length >= 2 }.toSet()
                    if (chTokens.isEmpty()) {
                        0.0
                    } else {
                        val overlap = hintTokens.intersect(chTokens).size.toDouble()
                        val union = hintTokens.union(chTokens).size.toDouble()
                        val nameTokens = normName.split(" ").filter { it.length >= 2 }.toSet()
                        val nameOverlap = hintTokens.intersect(nameTokens).size.toDouble() / hintTokens.size.toDouble()
                        maxOf(overlap / union, nameOverlap * 0.85)
                    }
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestChannel = channel
            }
        }

        return if (bestScore >= MIN_CONFIDENCE_SCORE) bestChannel else null
    }

    /**
     * Local fallback matcher for AI Channel Finder when proxy is unavailable.
     * Matches keywords against published channel name & groupTitle ONLY (never streamUrl).
     */
    fun findSimilarLocal(
        query: String,
        publishedChannels: List<LiveSportsChannel>,
        maxResults: Int = 8,
    ): List<LiveSportsChannel> {
        val normQuery = normalize(query)
        if (normQuery.isBlank() || publishedChannels.isEmpty()) return emptyList()
        val queryTokens = normQuery.split(" ").filter { it.length >= 2 }.toSet()
        val sportSynonyms = mapOf(
            "cricket" to listOf("cricket", "t sports", "tsports", "star sports", "sony sports", "ptv sports", "willow", "gazi"),
            "football" to listOf("football", "soccer", "beinsport", "bein", "sony ten", "star sports", "t sports", "espn"),
        )
        val expanded = buildSet {
            addAll(queryTokens)
            for ((k, syns) in sportSynonyms) {
                if (normQuery.contains(k) || (k == "cricket" && query.contains("ক্রিকেট")) || (k == "football" && query.contains("ফুটবল"))) {
                    addAll(syns)
                }
            }
        }
        return publishedChannels.mapNotNull { ch ->
            val hay = "${ch.name} ${ch.groupTitle}".lowercase(Locale.ROOT)
            val hits = expanded.count { term -> hay.contains(term) }
            if (hits > 0) ch to hits else null
        }
            .sortedByDescending { it.second }
            .take(maxResults)
            .map { it.first }
    }
}
