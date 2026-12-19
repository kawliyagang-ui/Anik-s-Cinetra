package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.model.RecentlyViewedEntry
import com.cinetra.shared.model.UserMediaEntry
import com.example.search.SearchHistoryItem
import com.example.search.SearchHistoryPolicy
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cinetraLibraryDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinetra_library")

data class NotificationPreferences(
    val notifyNewReleaseAlerts: Boolean = true,
    val notifyMovies: Boolean = true,
    val notifySeries: Boolean = true,
    val notifyEpisodes: Boolean = true,
    val notifyAnnouncements: Boolean = true,
    val notifyDownloadComplete: Boolean = true,
)

/**
 * Device-local persistence for Favorites, Watchlist, Recently Viewed history,
 * and Notification Preferences so users can enjoy Cinetra without signing in.
 */
class LocalLibraryStore(private val context: Context) {

    private val bootstrapPrefs by lazy {
        context.applicationContext.getSharedPreferences(BOOTSTRAP_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private object Keys {
        val FAVORITES_JSON = stringPreferencesKey("favorites_json")
        val WATCHLIST_JSON = stringPreferencesKey("watchlist_json")
        val RECENTLY_VIEWED_JSON = stringPreferencesKey("recently_viewed_json")
        val NOTIFY_NEW_RELEASE_ALERTS = booleanPreferencesKey("notify_new_release_alerts")
        val NOTIFY_MOVIES = booleanPreferencesKey("notify_movies")
        val NOTIFY_SERIES = booleanPreferencesKey("notify_series")
        val NOTIFY_EPISODES = booleanPreferencesKey("notify_episodes")
        val NOTIFY_ANNOUNCEMENTS = booleanPreferencesKey("notify_announcements")
        val NOTIFY_DOWNLOAD_COMPLETE = booleanPreferencesKey("notify_download_complete")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val AD_UNLOCK_UNTIL_MS = androidx.datastore.preferences.core.longPreferencesKey("ad_unlock_until_ms")
        val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
        val SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        val EMBED_WATCH_HISTORY_JSON = stringPreferencesKey("embed_watch_history_json")
        val DISMISSED_CONTINUE_WATCHING_JSON = stringPreferencesKey("dismissed_continue_watching_json")
    }

    fun isNotificationPromptCompletedSync(): Boolean =
        bootstrapPrefs.getBoolean(KEY_NOTIFICATION_PROMPT_COMPLETED, false)

    fun markNotificationPromptCompletedSync() {
        bootstrapPrefs.edit().putBoolean(KEY_NOTIFICATION_PROMPT_COMPLETED, true).apply()
    }

    val wifiOnlyDownloads: Flow<Boolean> = context.cinetraLibraryDataStore.data.map { prefs ->
        prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false
    }

    fun isWifiOnlyDownloadsSync(): Boolean =
        bootstrapPrefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS_SYNC, false)

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        bootstrapPrefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS_SYNC, enabled).apply()
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY_DOWNLOADS] = enabled
        }
    }

    val adUnlockUntilMs: Flow<Long> = context.cinetraLibraryDataStore.data.map { prefs ->
        maxOf(prefs[Keys.AD_UNLOCK_UNTIL_MS] ?: 0L, getAdUnlockUntilSync())
    }

    val notificationPromptShown: Flow<Boolean> = context.cinetraLibraryDataStore.data.map { prefs ->
        (prefs[Keys.NOTIFICATION_PROMPT_SHOWN] == true) || isNotificationPromptCompletedSync()
    }

    fun getAdUnlockUntilSync(): Long =
        bootstrapPrefs.getLong(KEY_AD_UNLOCK_UNTIL_MS, 0L)

    fun setAdUnlockUntilSync(untilMs: Long) {
        bootstrapPrefs.edit().putLong(KEY_AD_UNLOCK_UNTIL_MS, untilMs).apply()
    }

    fun getCachedAdSettingsSync(): Pair<String, Boolean>? {
        if (!bootstrapPrefs.getBoolean(KEY_HAS_CACHED_AD_SETTINGS, false)) return null
        val link = bootstrapPrefs.getString(KEY_CACHED_AD_SMART_LINK, "").orEmpty()
        val enabled = bootstrapPrefs.getBoolean(KEY_CACHED_AD_GATE_ENABLED, true)
        return link to enabled
    }

    fun saveCachedAdSettingsSync(adSmartLink: String, adGateEnabled: Boolean) {
        bootstrapPrefs.edit()
            .putBoolean(KEY_HAS_CACHED_AD_SETTINGS, true)
            .putString(KEY_CACHED_AD_SMART_LINK, adSmartLink.trim())
            .putBoolean(KEY_CACHED_AD_GATE_ENABLED, adGateEnabled)
            .apply()
    }

    suspend fun setAdUnlockUntilMs(untilMs: Long) {
        setAdUnlockUntilSync(untilMs)
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.AD_UNLOCK_UNTIL_MS] = untilMs
        }
    }

    suspend fun setNotificationPromptShown(shown: Boolean) {
        if (shown) {
            markNotificationPromptCompletedSync()
        } else {
            bootstrapPrefs.edit().putBoolean(KEY_NOTIFICATION_PROMPT_COMPLETED, false).apply()
        }
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_PROMPT_SHOWN] = shown
        }
    }

    val favorites: Flow<List<UserMediaEntry>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeMediaEntries(prefs[Keys.FAVORITES_JSON])
    }

    val watchlist: Flow<List<UserMediaEntry>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeMediaEntries(prefs[Keys.WATCHLIST_JSON])
    }

    val recentlyViewed: Flow<List<RecentlyViewedEntry>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeRecentlyViewed(prefs[Keys.RECENTLY_VIEWED_JSON])
    }

    val searchHistory: Flow<List<SearchHistoryItem>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeSearchHistory(prefs[Keys.SEARCH_HISTORY_JSON])
    }

    val embedWatchHistory: Flow<List<EmbedWatchHistoryEntry>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeEmbedWatchHistory(prefs[Keys.EMBED_WATCH_HISTORY_JSON])
    }

    val dismissedContinueWatching: Flow<Map<String, Long>> = context.cinetraLibraryDataStore.data.map { prefs ->
        decodeDismissedMap(prefs[Keys.DISMISSED_CONTINUE_WATCHING_JSON])
    }

    suspend fun recordEmbedWatch(entry: EmbedWatchHistoryEntry) {
        context.cinetraLibraryDataStore.edit { prefs ->
            val current = decodeEmbedWatchHistory(prefs[Keys.EMBED_WATCH_HISTORY_JSON])
            val updated = ContinueWatchingPolicy.recordEmbedEntry(current, entry)
            prefs[Keys.EMBED_WATCH_HISTORY_JSON] = encodeEmbedWatchHistory(updated)
            val dismissed = decodeDismissedMap(prefs[Keys.DISMISSED_CONTINUE_WATCHING_JSON]).toMutableMap()
            val key = entry.entryKey.ifBlank {
                ContinueWatchingPolicy.buildDedupeKey(
                    mediaType = entry.mediaType,
                    contentId = entry.contentId,
                    seriesId = entry.seriesId,
                    tmdbId = entry.tmdbId,
                    seasonNumber = entry.seasonNumber,
                    episodeNumber = entry.episodeNumber,
                )
            }
            if (dismissed.remove(key) != null) {
                prefs[Keys.DISMISSED_CONTINUE_WATCHING_JSON] = encodeDismissedMap(dismissed)
            }
        }
    }

    suspend fun removeContinueWatchingEntry(
        dedupeKey: String,
        kind: ContinueWatchingKind,
        dismissedAtMs: Long = System.currentTimeMillis(),
    ) {
        context.cinetraLibraryDataStore.edit { prefs ->
            if (kind == ContinueWatchingKind.EMBED_PLAYER) {
                val current = decodeEmbedWatchHistory(prefs[Keys.EMBED_WATCH_HISTORY_JSON])
                val updated = ContinueWatchingPolicy.removeEmbedEntry(current, dedupeKey)
                prefs[Keys.EMBED_WATCH_HISTORY_JSON] = encodeEmbedWatchHistory(updated)
            }
            val dismissed = decodeDismissedMap(prefs[Keys.DISMISSED_CONTINUE_WATCHING_JSON]).toMutableMap()
            dismissed[dedupeKey] = dismissedAtMs
            // Cap map size cleanly
            val trimmed = if (dismissed.size > 100) {
                dismissed.entries.sortedByDescending { it.value }.take(100).associate { it.key to it.value }
            } else {
                dismissed
            }
            prefs[Keys.DISMISSED_CONTINUE_WATCHING_JSON] = encodeDismissedMap(trimmed)
        }
    }

    suspend fun recordSearchHistory(
        query: String,
        resultType: String? = null,
        resultTitle: String? = null,
        tmdbId: Long? = null,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        if (query.isBlank()) return
        context.cinetraLibraryDataStore.edit { prefs ->
            val current = decodeSearchHistory(prefs[Keys.SEARCH_HISTORY_JSON])
            val updated = SearchHistoryPolicy.addOrPromote(
                existing = current,
                query = query,
                timestampMs = timestampMs,
                resultType = resultType,
                resultTitle = resultTitle,
                tmdbId = tmdbId,
            )
            prefs[Keys.SEARCH_HISTORY_JSON] = encodeSearchHistory(updated)
        }
    }

    suspend fun removeSearchHistoryItem(query: String) {
        context.cinetraLibraryDataStore.edit { prefs ->
            val current = decodeSearchHistory(prefs[Keys.SEARCH_HISTORY_JSON])
            val updated = SearchHistoryPolicy.deleteOne(current, query)
            prefs[Keys.SEARCH_HISTORY_JSON] = encodeSearchHistory(updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.SEARCH_HISTORY_JSON] = encodeSearchHistory(SearchHistoryPolicy.clearAll())
        }
    }

    val notificationPreferences: Flow<NotificationPreferences> = context.cinetraLibraryDataStore.data.map { prefs ->
        NotificationPreferences(
            notifyNewReleaseAlerts = prefs[Keys.NOTIFY_NEW_RELEASE_ALERTS] ?: true,
            notifyMovies = prefs[Keys.NOTIFY_MOVIES] ?: true,
            notifySeries = prefs[Keys.NOTIFY_SERIES] ?: true,
            notifyEpisodes = prefs[Keys.NOTIFY_EPISODES] ?: true,
            notifyAnnouncements = prefs[Keys.NOTIFY_ANNOUNCEMENTS] ?: true,
            notifyDownloadComplete = prefs[Keys.NOTIFY_DOWNLOAD_COMPLETE] ?: true,
        )
    }

    suspend fun toggleFavorite(
        currentlyFavorite: Boolean,
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        toggleMediaList(Keys.FAVORITES_JSON, currentlyFavorite, mediaType, targetId, title, posterUrl, rating)
    }

    suspend fun toggleWatchlist(
        currentlyInWatchlist: Boolean,
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        toggleMediaList(Keys.WATCHLIST_JSON, currentlyInWatchlist, mediaType, targetId, title, posterUrl, rating)
    }

    private suspend fun toggleMediaList(
        key: Preferences.Key<String>,
        exists: Boolean,
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        val safeTargetId = targetId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val safePoster = if (posterUrl.startsWith("https://")) posterUrl.take(500) else ""
        context.cinetraLibraryDataStore.edit { prefs ->
            val current = decodeMediaEntries(prefs[key]).toMutableList()
            current.removeAll { it.targetId == safeTargetId || it.targetId == targetId }
            if (!exists) {
                current.add(
                    0,
                    UserMediaEntry(
                        id = "${mediaType}_$safeTargetId",
                        userId = "local",
                        mediaType = mediaType,
                        targetId = safeTargetId,
                        title = title.take(200).ifBlank { "Untitled" },
                        posterUrl = safePoster,
                        rating = rating.coerceIn(0.0, 10.0),
                        createdAt = Timestamp.now(),
                        updatedAt = Timestamp.now(),
                    )
                )
            }
            prefs[key] = encodeMediaEntries(current)
        }
    }

    suspend fun recordRecentlyViewed(
        mediaType: String,
        targetId: String,
        title: String,
        posterUrl: String,
        rating: Double,
    ) {
        val safeTargetId = targetId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val safePoster = if (posterUrl.startsWith("https://")) posterUrl.take(500) else ""
        context.cinetraLibraryDataStore.edit { prefs ->
            val current = decodeRecentlyViewed(prefs[Keys.RECENTLY_VIEWED_JSON]).toMutableList()
            current.removeAll { it.targetId == safeTargetId || it.targetId == targetId }
            current.add(
                0,
                RecentlyViewedEntry(
                    id = "${mediaType}_$safeTargetId",
                    userId = "local",
                    mediaType = mediaType,
                    targetId = safeTargetId,
                    title = title.take(200).ifBlank { "Untitled" },
                    posterUrl = safePoster,
                    rating = rating.coerceIn(0.0, 10.0),
                    viewedAt = Timestamp.now(),
                )
            )
            prefs[Keys.RECENTLY_VIEWED_JSON] = encodeRecentlyViewed(current.take(50))
        }
    }

    suspend fun setNewReleaseAlertsEnabled(enabled: Boolean) {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_NEW_RELEASE_ALERTS] = enabled
        }
    }

    suspend fun updateNotificationPreferences(
        notifyMovies: Boolean,
        notifySeries: Boolean,
        notifyEpisodes: Boolean,
        notifyAnnouncements: Boolean,
        notifyDownloadComplete: Boolean = true,
    ) {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_MOVIES] = notifyMovies
            prefs[Keys.NOTIFY_SERIES] = notifySeries
            prefs[Keys.NOTIFY_EPISODES] = notifyEpisodes
            prefs[Keys.NOTIFY_ANNOUNCEMENTS] = notifyAnnouncements
            prefs[Keys.NOTIFY_DOWNLOAD_COMPLETE] = notifyDownloadComplete
        }
    }

    suspend fun replaceWatchlist(items: List<UserMediaEntry>) {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.WATCHLIST_JSON] = encodeMediaEntries(items.take(500))
        }
    }

    suspend fun replaceRecentlyViewed(items: List<RecentlyViewedEntry>) {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.RECENTLY_VIEWED_JSON] = encodeRecentlyViewed(items.take(100))
        }
    }

    suspend fun clearRecentlyViewed() {
        context.cinetraLibraryDataStore.edit { prefs ->
            prefs[Keys.RECENTLY_VIEWED_JSON] = "[]"
        }
    }

    private fun encodeMediaEntries(list: List<UserMediaEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("mediaType", item.mediaType)
                    put("targetId", item.targetId)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("rating", item.rating)
                    put("updatedSec", item.updatedAt?.seconds ?: 0L)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeMediaEntries(json: String?): List<UserMediaEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetId = obj.optString("targetId")
                    if (targetId.isBlank()) continue
                    val sec = obj.optLong("updatedSec", 0L)
                    val ts = if (sec > 0L) Timestamp(sec, 0) else null
                    add(
                        UserMediaEntry(
                            id = obj.optString("id", targetId),
                            userId = "local",
                            mediaType = obj.optString("mediaType", "movie"),
                            targetId = targetId,
                            title = obj.optString("title", "Untitled"),
                            posterUrl = obj.optString("posterUrl", ""),
                            rating = obj.optDouble("rating", 0.0),
                            createdAt = ts,
                            updatedAt = ts,
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeRecentlyViewed(list: List<RecentlyViewedEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("mediaType", item.mediaType)
                    put("targetId", item.targetId)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("rating", item.rating)
                    put("viewedSec", item.viewedAt?.seconds ?: 0L)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeRecentlyViewed(json: String?): List<RecentlyViewedEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val targetId = obj.optString("targetId")
                    if (targetId.isBlank()) continue
                    val sec = obj.optLong("viewedSec", 0L)
                    add(
                        RecentlyViewedEntry(
                            id = obj.optString("id", targetId),
                            userId = "local",
                            mediaType = obj.optString("mediaType", "movie"),
                            targetId = targetId,
                            title = obj.optString("title", "Untitled"),
                            posterUrl = obj.optString("posterUrl", ""),
                            rating = obj.optDouble("rating", 0.0),
                            viewedAt = if (sec > 0L) Timestamp(sec, 0) else null,
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeSearchHistory(list: List<SearchHistoryItem>): String {
        val arr = JSONArray()
        list.take(SearchHistoryPolicy.MAX_ITEMS).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("query", item.query)
                    put("timestampMs", item.timestampMs)
                    item.resultType?.let { put("resultType", it) }
                    item.resultTitle?.let { put("resultTitle", it) }
                    item.tmdbId?.let { put("tmdbId", it) }
                }
            )
        }
        return arr.toString()
    }

    private fun decodeSearchHistory(json: String?): List<SearchHistoryItem> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val query = obj.optString("query").trim()
                    if (query.isBlank()) continue
                    val tmdbIdRaw = obj.optLong("tmdbId", 0L)
                    add(
                        SearchHistoryItem(
                            query = query,
                            timestampMs = obj.optLong("timestampMs", 0L),
                            resultType = obj.optString("resultType").takeIf { it.isNotBlank() },
                            resultTitle = obj.optString("resultTitle").takeIf { it.isNotBlank() },
                            tmdbId = tmdbIdRaw.takeIf { it > 0L },
                        )
                    )
                }
            }.sortedByDescending { it.timestampMs }.take(SearchHistoryPolicy.MAX_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeEmbedWatchHistory(list: List<EmbedWatchHistoryEntry>): String {
        val arr = JSONArray()
        list.take(ContinueWatchingPolicy.MAX_ITEMS).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("entryKey", item.entryKey)
                    put("mediaType", item.mediaType)
                    put("contentId", item.contentId)
                    item.seriesId?.let { put("seriesId", it) }
                    item.tmdbId?.let { put("tmdbId", it) }
                    item.anilistId?.let { put("anilistId", it) }
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("posterUrl", item.posterUrl)
                    item.seasonNumber?.let { put("seasonNumber", it) }
                    item.episodeNumber?.let { put("episodeNumber", it) }
                    put("embedUrl", item.embedUrl)
                    put("lastWatchedAtMs", item.lastWatchedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeEmbedWatchHistory(json: String?): List<EmbedWatchHistoryEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank()) continue
                    val tmdbRaw = obj.optLong("tmdbId", 0L)
                    val anilistRaw = obj.optLong("anilistId", 0L)
                    val hasSeason = obj.has("seasonNumber") && !obj.isNull("seasonNumber")
                    val hasEpisode = obj.has("episodeNumber") && !obj.isNull("episodeNumber")
                    add(
                        EmbedWatchHistoryEntry(
                            entryKey = obj.optString("entryKey", ""),
                            mediaType = obj.optString("mediaType", "movie"),
                            contentId = obj.optString("contentId", ""),
                            seriesId = obj.optString("seriesId").takeIf { it.isNotBlank() },
                            tmdbId = tmdbRaw.takeIf { it > 0L },
                            anilistId = anilistRaw.takeIf { it > 0L },
                            title = title,
                            subtitle = obj.optString("subtitle", ""),
                            posterUrl = obj.optString("posterUrl", ""),
                            seasonNumber = if (hasSeason) obj.optInt("seasonNumber") else null,
                            episodeNumber = if (hasEpisode) obj.optInt("episodeNumber") else null,
                            embedUrl = obj.optString("embedUrl", ""),
                            lastWatchedAtMs = obj.optLong("lastWatchedAtMs", 0L),
                        )
                    )
                }
            }.sortedByDescending { it.lastWatchedAtMs }.take(ContinueWatchingPolicy.MAX_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeDismissedMap(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeDismissedMap(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            val result = linkedMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (k.isNotBlank() && v > 0L) {
                    result[k] = v
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private companion object {
        const val BOOTSTRAP_PREFS_NAME = "cinetra_library_bootstrap"
        const val KEY_NOTIFICATION_PROMPT_COMPLETED = "notification_prompt_completed"
        const val KEY_AD_UNLOCK_UNTIL_MS = "ad_unlock_until_ms"
        const val KEY_HAS_CACHED_AD_SETTINGS = "has_cached_ad_settings"
        const val KEY_CACHED_AD_SMART_LINK = "cached_ad_smart_link"
        const val KEY_CACHED_AD_GATE_ENABLED = "cached_ad_gate_enabled"
        const val KEY_WIFI_ONLY_DOWNLOADS_SYNC = "wifi_only_downloads_sync"
    }
}
