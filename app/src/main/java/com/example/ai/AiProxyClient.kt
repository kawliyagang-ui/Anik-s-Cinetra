package com.example.ai

import android.content.Context
import android.content.SharedPreferences
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.ProviderSettings
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface AiResult<out T> {
    data class Success<T>(val data: T, val fromCache: Boolean = false, val quota: AiQuotaState? = null) : AiResult<T>
    data class Unavailable(val reason: String = AiConstants.AI_UNAVAILABLE_MESSAGE) : AiResult<Nothing>
    data class LimitReached(val quota: AiQuotaState, val message: String = quota.limitMessage()) : AiResult<Nothing>
    data class Error(val message: String, val quota: AiQuotaState? = null) : AiResult<Nothing>
}

data class AiChatTurn(
    val role: String, // user | assistant
    val text: String,
    val suggestedTitles: List<AiSuggestedTitleRef> = emptyList(),
    val suggestedChannels: List<AiMatchedChannelRef> = emptyList(),
)

/**
 * Local client store for:
 * - non-sensitive anonymous install ID (used for quota key when not signed in)
 * - daily AI quota counter (Asia/Dhaka midnight reset)
 * - TTL response cache
 */
class AiLocalStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateInstallId(): String {
        val existing = prefs.getString(KEY_INSTALL_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "cinetra_" + UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_INSTALL_ID, created).apply()
        return created
    }

    fun getQuotaState(limit: Int, nowMs: Long = System.currentTimeMillis()): AiQuotaState {
        val storedDate = prefs.getString(KEY_QUOTA_DATE, null)
        val storedCount = prefs.getInt(KEY_QUOTA_COUNT, 0)
        return AiDailyLimitTracker.evaluate(storedDate, storedCount, limit, nowMs)
    }

    fun saveQuotaState(state: AiQuotaState) {
        prefs.edit()
            .putString(KEY_QUOTA_DATE, state.dateKey)
            .putInt(KEY_QUOTA_COUNT, state.used.coerceAtLeast(0))
            .apply()
    }

    fun getCached(key: String, nowMs: Long = System.currentTimeMillis()): String? {
        val raw = prefs.getString(CACHE_PREFIX + key, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val entry = AiCacheEntry(
                value = obj.optString("value", ""),
                savedAtMs = obj.optLong("savedAtMs", 0L),
                ttlMs = obj.optLong("ttlMs", 0L),
            )
            if (AiCachePolicy.isValid(entry, nowMs)) {
                entry.value
            } else {
                prefs.edit().remove(CACHE_PREFIX + key).apply()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun putCached(key: String, value: String, ttlMs: Long, nowMs: Long = System.currentTimeMillis()) {
        if (value.isBlank() || ttlMs <= 0L) return
        val json = JSONObject().apply {
            put("value", value)
            put("savedAtMs", nowMs)
            put("ttlMs", ttlMs)
        }.toString()
        prefs.edit().putString(CACHE_PREFIX + key, json).apply()
    }

    companion object {
        private const val PREFS_NAME = "cinetra_ai_store"
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_QUOTA_DATE = "quota_dhaka_date"
        private const val KEY_QUOTA_COUNT = "quota_used_count"
        private const val CACHE_PREFIX = "cache_"
    }
}

/**
 * Proxy-only Gemini AI client.
 * Reads the non-secret HTTPS proxy URL from Firestore `app_settings/providers`.
 * ZERO API keys exist in the APK, BuildConfig, or resources.
 */
class AiProxyClient(
    private val localStore: AiLocalStore,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(22, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isConfigured(settings: ProviderSettings?): Boolean {
        val url = settings?.ai_proxy_url?.trim().orEmpty()
        return (settings?.ai_enabled ?: true) && url.startsWith("https://")
    }

    fun currentQuota(settings: ProviderSettings?): AiQuotaState {
        val limit = (settings?.ai_daily_limit ?: AiConstants.DEFAULT_DAILY_LIMIT).coerceIn(1, 200)
        return localStore.getQuotaState(limit)
    }

    suspend fun parseSearchIntent(
        query: String,
        settings: ProviderSettings?,
    ): AiResult<AiSearchIntent> {
        val cleanQuery = AiPayloadSanitizer.stripUrls(query).take(240)
        if (cleanQuery.isBlank()) return AiResult.Error("Please enter a search query.")
        val cacheKey = AiCachePolicy.buildKey("search_intent", cleanQuery)
        localStore.getCached(cacheKey)?.let { cached ->
            return AiResult.Success(
                data = AiResponseParser.parseSearchIntent(cached, cleanQuery),
                fromCache = true,
                quota = currentQuota(settings),
            )
        }
        val payload = JSONObject().apply {
            put("action", "search_intent")
            put("query", cleanQuery)
        }
        return when (val res = postJson(payload, settings)) {
            is AiResult.Success -> {
                localStore.putCached(cacheKey, res.data.toString(), AiConstants.TTL_SEARCH_INTENT_MS)
                AiResult.Success(
                    data = AiResponseParser.parseSearchIntent(res.data.toString(), cleanQuery),
                    fromCache = false,
                    quota = res.quota,
                )
            }
            is AiResult.Unavailable -> res
            is AiResult.LimitReached -> res
            is AiResult.Error -> res
        }
    }

    suspend fun generateBanglaSummary(
        mediaType: String,
        tmdbId: Int,
        title: String,
        year: String,
        genres: String,
        overview: String,
        settings: ProviderSettings?,
    ): AiResult<String> {
        val cleanOverview = AiPayloadSanitizer.stripUrls(overview).take(1400)
        if (cleanOverview.isBlank()) {
            return AiResult.Unavailable("No overview available to summarize.")
        }
        val cacheKey = AiCachePolicy.buildKey("bangla_summary", mediaType, tmdbId.toString(), title)
        localStore.getCached(cacheKey)?.let { cached ->
            val summary = AiResponseParser.parseBanglaSummary(cached)
            if (summary.isNotBlank()) {
                return AiResult.Success(summary, fromCache = true, quota = currentQuota(settings))
            }
        }
        val payload = JSONObject().apply {
            put("action", "bangla_summary")
            put("mediaType", if (mediaType == "tv") "tv" else "movie")
            put("title", AiPayloadSanitizer.stripUrls(title).take(120))
            put("year", AiPayloadSanitizer.stripUrls(year).take(10))
            put("genres", AiPayloadSanitizer.stripUrls(genres).take(120))
            put("overview", cleanOverview)
        }
        return when (val res = postJson(payload, settings)) {
            is AiResult.Success -> {
                val summary = AiResponseParser.parseBanglaSummary(res.data.toString())
                if (summary.isBlank()) {
                    AiResult.Error("Could not generate Bangla summary.", res.quota)
                } else {
                    localStore.putCached(cacheKey, res.data.toString(), AiConstants.TTL_BANGLA_SUMMARY_MS)
                    AiResult.Success(summary, fromCache = false, quota = res.quota)
                }
            }
            is AiResult.Unavailable -> res
            is AiResult.LimitReached -> res
            is AiResult.Error -> res
        }
    }

    suspend fun getRecommendations(
        preferredGenres: String,
        historyTitles: String,
        candidates: List<SafeCatalogSummary>,
        settings: ProviderSettings?,
    ): AiResult<List<AiRecommendationItem>> {
        val safeCandidates = AiPayloadSanitizer.sanitizeCatalog(candidates, maxItems = 40)
        if (safeCandidates.isEmpty()) return AiResult.Unavailable("No catalogue items available.")
        val cacheKey = AiCachePolicy.buildKey("recommendations", preferredGenres, historyTitles.take(100))
        localStore.getCached(cacheKey)?.let { cached ->
            val items = AiResponseParser.parseRecommendations(cached)
            if (items.isNotEmpty()) {
                return AiResult.Success(items, fromCache = true, quota = currentQuota(settings))
            }
        }
        val payload = JSONObject().apply {
            put("action", "recommendations")
            put("preferredGenres", AiPayloadSanitizer.stripUrls(preferredGenres).take(200))
            put("historyTitles", AiPayloadSanitizer.stripUrls(historyTitles).take(300))
            put("candidates", AiPayloadSanitizer.sanitizeCatalogJsonArray(safeCandidates))
        }
        return when (val res = postJson(payload, settings)) {
            is AiResult.Success -> {
                val items = AiResponseParser.parseRecommendations(res.data.toString())
                if (items.isNotEmpty()) {
                    localStore.putCached(cacheKey, res.data.toString(), AiConstants.TTL_RECOMMENDATIONS_MS)
                }
                AiResult.Success(items, fromCache = false, quota = res.quota)
            }
            is AiResult.Unavailable -> res
            is AiResult.LimitReached -> res
            is AiResult.Error -> res
        }
    }

    suspend fun findChannels(
        query: String,
        publishedChannels: List<LiveSportsChannel>,
        settings: ProviderSettings?,
    ): AiResult<AiChannelFinderResult> {
        val cleanQuery = AiPayloadSanitizer.stripUrls(query).take(240)
        if (cleanQuery.isBlank()) return AiResult.Error("Please ask about a sport or channel.")
        val cacheKey = AiCachePolicy.buildKey("channel_finder", cleanQuery, publishedChannels.size.toString())
        localStore.getCached(cacheKey)?.let { cached ->
            return AiResult.Success(
                data = AiResponseParser.parseChannelFinder(cached),
                fromCache = true,
                quota = currentQuota(settings),
            )
        }
        val payload = JSONObject().apply {
            put("action", "channel_finder")
            put("query", cleanQuery)
            // Strict rule: ONLY name and groupTitle are sent; streamUrl is NEVER transmitted.
            put("channels", AiPayloadSanitizer.sanitizeChannelJsonArray(publishedChannels))
        }
        return when (val res = postJson(payload, settings)) {
            is AiResult.Success -> {
                localStore.putCached(cacheKey, res.data.toString(), AiConstants.TTL_CHANNEL_FINDER_MS)
                AiResult.Success(
                    data = AiResponseParser.parseChannelFinder(res.data.toString()),
                    fromCache = false,
                    quota = res.quota,
                )
            }
            is AiResult.Unavailable -> res
            is AiResult.LimitReached -> res
            is AiResult.Error -> res
        }
    }

    suspend fun sendChat(
        message: String,
        history: List<AiChatTurn>,
        catalog: List<SafeCatalogSummary>,
        publishedChannels: List<LiveSportsChannel>,
        settings: ProviderSettings?,
    ): AiResult<AiChatResult> {
        val cleanMsg = AiPayloadSanitizer.stripUrls(message).take(500)
        if (cleanMsg.isBlank()) return AiResult.Error("Please type a message.")
        val historyJson = JSONArray().apply {
            history.takeLast(6).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.role == "assistant") "assistant" else "user")
                        put("text", AiPayloadSanitizer.stripUrls(turn.text).take(280))
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("action", "chat")
            put("message", cleanMsg)
            put("history", historyJson)
            put("catalog", AiPayloadSanitizer.sanitizeCatalogJsonArray(catalog))
            // Strict rule: ONLY channel names & groups are sent; streamUrl is NEVER sent.
            put("channels", AiPayloadSanitizer.sanitizeChannelJsonArray(publishedChannels))
        }
        return when (val res = postJson(payload, settings)) {
            is AiResult.Success -> AiResult.Success(
                data = AiResponseParser.parseChat(res.data.toString()),
                fromCache = false,
                quota = res.quota,
            )
            is AiResult.Unavailable -> res
            is AiResult.LimitReached -> res
            is AiResult.Error -> res
        }
    }

    private suspend fun postJson(
        payload: JSONObject,
        settings: ProviderSettings?,
    ): AiResult<JSONObject> = withContext(Dispatchers.IO) {
        val proxyUrl = settings?.ai_proxy_url?.trim().orEmpty()
        val enabled = settings?.ai_enabled ?: true
        val limit = (settings?.ai_daily_limit ?: AiConstants.DEFAULT_DAILY_LIMIT).coerceIn(1, 200)

        if (!enabled) {
            return@withContext AiResult.Unavailable("AI assistant is temporarily turned off.")
        }
        if (proxyUrl.isBlank() || !proxyUrl.startsWith("https://")) {
            return@withContext AiResult.Unavailable("AI unavailable (proxy not configured yet).")
        }

        val currentQuota = localStore.getQuotaState(limit)
        if (!AiDailyLimitTracker.canConsume(currentQuota)) {
            return@withContext AiResult.LimitReached(currentQuota)
        }

        val clientId = localStore.getOrCreateInstallId()
        payload.put("clientId", clientId)

        val authToken = runCatching {
            val user = FirebaseAuth.getInstance().currentUser
            if (user != null) user.getIdToken(false).await().token else null
        }.getOrNull()

        val requestBuilder = Request.Builder()
            .url(proxyUrl)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
        if (!authToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $authToken")
        }

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()

                val serverUsed = json?.optInt("used", -1) ?: -1
                val serverLimit = json?.optInt("limit", limit) ?: limit
                val serverDate = json?.optString("resetDate", "").orEmpty().ifBlank { currentQuota.dateKey }
                val updatedQuota = if (serverUsed >= 0) {
                    AiQuotaState(used = serverUsed, limit = serverLimit.coerceIn(1, 200), dateKey = serverDate).also {
                        localStore.saveQuotaState(it)
                    }
                } else {
                    currentQuota
                }

                when (response.code) {
                    200 -> {
                        val data = json?.optJSONObject("data")
                            ?: return@withContext AiResult.Error("AI returned an unexpected format.", updatedQuota)
                        if (serverUsed < 0) {
                            val incremented = AiDailyLimitTracker.recordUse(currentQuota)
                            localStore.saveQuotaState(incremented)
                            return@withContext AiResult.Success(data, fromCache = false, quota = incremented)
                        }
                        AiResult.Success(data, fromCache = false, quota = updatedQuota)
                    }
                    429 -> {
                        val msg = json?.optString("message", "").orEmpty().ifBlank { updatedQuota.limitMessage() }
                        AiResult.LimitReached(updatedQuota, msg)
                    }
                    503 -> AiResult.Unavailable(
                        json?.optString("message", "").orEmpty().ifBlank { AiConstants.AI_UNAVAILABLE_MESSAGE }
                    )
                    else -> AiResult.Error(
                        json?.optString("message", "").orEmpty().ifBlank { "AI request failed (HTTP ${response.code})." },
                        updatedQuota,
                    )
                }
            }
        } catch (_: Exception) {
            AiResult.Unavailable("AI unavailable — check your connection or try again.")
        }
    }
}
