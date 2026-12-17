package com.example.notifications

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.model.FollowedSeriesRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.followedSeriesDataStore by preferencesDataStore(name = "cinetra_followed_series")

class FollowedSeriesStore(private val context: Context) {

    val followedSeries: Flow<List<FollowedSeriesRecord>> = context.followedSeriesDataStore.data.map { prefs ->
        decode(prefs[KEY_FOLLOWED_JSON])
    }

    suspend fun getSnapshot(): List<FollowedSeriesRecord> =
        decode(context.followedSeriesDataStore.data.first()[KEY_FOLLOWED_JSON])

    suspend fun followOrUpdate(record: FollowedSeriesRecord) {
        context.followedSeriesDataStore.edit { prefs ->
            val current = decode(prefs[KEY_FOLLOWED_JSON]).toMutableList()
            current.removeAll { it.seriesKey == record.seriesKey || (record.tmdbId > 0L && it.tmdbId == record.tmdbId) }
            current.add(0, record)
            prefs[KEY_FOLLOWED_JSON] = encode(current.take(200))
        }
    }

    suspend fun unfollow(seriesKey: String, tmdbId: Long = 0L) {
        context.followedSeriesDataStore.edit { prefs ->
            val current = decode(prefs[KEY_FOLLOWED_JSON]).filterNot {
                it.seriesKey == seriesKey || (tmdbId > 0L && it.tmdbId == tmdbId)
            }
            prefs[KEY_FOLLOWED_JSON] = encode(current)
        }
    }

    suspend fun replaceAll(records: List<FollowedSeriesRecord>) {
        context.followedSeriesDataStore.edit { prefs ->
            prefs[KEY_FOLLOWED_JSON] = encode(records.take(200))
        }
    }

    companion object {
        private val KEY_FOLLOWED_JSON = stringPreferencesKey("followed_series_json")

        fun encode(items: List<FollowedSeriesRecord>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("seriesKey", item.seriesKey)
                        put("tmdbId", item.tmdbId)
                        put("firestoreId", item.firestoreId)
                        put("title", item.title)
                        put("posterUrl", item.posterUrl)
                        put("followedAtMs", item.followedAtMs)
                        put("lastKnownSeason", item.lastKnownSeason)
                        put("lastKnownEpisode", item.lastKnownEpisode)
                        put("lastKnownEpisodeTitle", item.lastKnownEpisodeTitle)
                        put("lastCheckedMs", item.lastCheckedMs)
                    }
                )
            }
            return arr.toString()
        }

        fun decode(json: String?): List<FollowedSeriesRecord> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val key = obj.optString("seriesKey").trim()
                        val title = obj.optString("title").trim()
                        if (key.isBlank() || title.isBlank()) continue
                        add(
                            FollowedSeriesRecord(
                                seriesKey = key,
                                tmdbId = obj.optLong("tmdbId", 0L),
                                firestoreId = obj.optString("firestoreId", ""),
                                title = title,
                                posterUrl = obj.optString("posterUrl", ""),
                                followedAtMs = obj.optLong("followedAtMs", 0L),
                                lastKnownSeason = obj.optInt("lastKnownSeason", 0),
                                lastKnownEpisode = obj.optInt("lastKnownEpisode", 0),
                                lastKnownEpisodeTitle = obj.optString("lastKnownEpisodeTitle", ""),
                                lastCheckedMs = obj.optLong("lastCheckedMs", 0L),
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
