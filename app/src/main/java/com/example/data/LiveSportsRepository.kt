package com.example.data

import android.content.Context
import android.util.Log
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.LiveSportsConfig
import com.cinetra.shared.util.M3uParser
import com.cinetra.shared.util.UiState
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON cache serializer/deserializer for Live Sports channels (uses built-in org.json, no Gson).
 */
object LiveSportsCacheCodec {
    fun encode(channels: List<LiveSportsChannel>): String {
        val array = JSONArray()
        for (ch in channels) {
            array.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("name", ch.name)
                    put("logoUrl", ch.logoUrl)
                    put("groupTitle", ch.groupTitle)
                    put("streamUrl", ch.streamUrl)
                }
            )
        }
        return array.toString()
    }

    fun decode(rawJson: String?): List<LiveSportsChannel> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            val result = mutableListOf<LiveSportsChannel>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                val streamUrl = obj.optString("streamUrl", "").trim()
                if (name.isBlank() || !M3uParser.isValidStreamUrl(streamUrl)) continue
                result.add(
                    LiveSportsChannel(
                        id = obj.optString("id", "").trim(),
                        name = name,
                        logoUrl = obj.optString("logoUrl", "").trim(),
                        groupTitle = obj.optString("groupTitle", M3uParser.DEFAULT_GROUP).trim().ifBlank { M3uParser.DEFAULT_GROUP },
                        streamUrl = streamUrl,
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * Read-only Firestore repository for Live Sports channels published by the Admin app.
 * Fail-open: Firestore or cache errors never crash or block Home.
 */
class LiveSportsRepository(
    private val db: FirebaseFirestore?,
    context: Context,
) {
    private companion object {
        const val TAG = "LiveSportsRepo"
        const val PREFS_NAME = "cinetra_live_sports_cache"
        const val KEY_CHANNELS_JSON = "cached_channels_json"
    }

    private val prefs = runCatching {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    fun observeLiveSportsState(): Flow<UiState<List<LiveSportsChannel>>> = callbackFlow {
        val firestore = db
        if (firestore == null) {
            val cached = loadCachedChannels()
            trySend(
                if (cached.isNotEmpty()) UiState.Success(cached)
                else UiState.Error("Live Sports is temporarily unavailable.")
            )
            awaitClose { }
            return@callbackFlow
        }

        trySend(UiState.Loading)
        val configRef = firestore.collection("live_sports").document("config")

        val registration = runCatching {
            configRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "live_sports listener error: ${error.code} ${error.message}")
                    val cached = loadCachedChannels()
                    trySend(
                        if (cached.isNotEmpty()) UiState.Success(cached)
                        else UiState.Error(error.localizedMessage ?: "Unable to load Live Sports right now.")
                    )
                    return@addSnapshotListener
                }

                if (snapshot == null || !snapshot.exists()) {
                    clearCache()
                    trySend(UiState.Success(emptyList()))
                    return@addSnapshotListener
                }

                val config = runCatching { snapshot.toObject(LiveSportsConfig::class.java) }.getOrNull()
                val chunksCount = config?.chunksCount ?: 0
                if (chunksCount <= 0) {
                    clearCache()
                    trySend(UiState.Success(emptyList()))
                    return@addSnapshotListener
                }

                configRef.collection("chunks").get()
                    .addOnSuccessListener { querySnap ->
                        val sortedDocs = querySnap.documents
                            .mapNotNull { doc ->
                                val idx = (doc.get("chunkIndex") as? Number)?.toInt()
                                    ?: doc.id.substringAfter('_', "").toIntOrNull()
                                if (idx != null && idx >= chunksCount) return@mapNotNull null
                                (idx ?: Int.MAX_VALUE) to doc
                            }
                            .sortedBy { it.first }
                            .map { it.second }
                        val allChannels = mutableListOf<LiveSportsChannel>()
                        for (doc in sortedDocs) {
                            val raw = doc.data ?: continue
                            allChannels.addAll(M3uParser.mapChannelsFromRawChunk(raw))
                        }
                        saveCachedChannels(allChannels)
                        trySend(UiState.Success(allChannels))
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "live_sports chunks read error: ${err.message}")
                        val cached = loadCachedChannels()
                        trySend(
                            if (cached.isNotEmpty()) UiState.Success(cached)
                            else UiState.Error(err.localizedMessage ?: "Unable to load channel list.")
                        )
                    }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to register live_sports listener", err)
            val cached = loadCachedChannels()
            trySend(
                if (cached.isNotEmpty()) UiState.Success(cached)
                else UiState.Error(err.localizedMessage ?: "Unable to load Live Sports right now.")
            )
        }.getOrNull()

        awaitClose {
            runCatching { registration?.remove() }
        }
    }

    private fun saveCachedChannels(channels: List<LiveSportsChannel>) {
        runCatching {
            prefs?.edit()?.putString(KEY_CHANNELS_JSON, LiveSportsCacheCodec.encode(channels))?.apply()
        }
    }

    private fun clearCache() {
        runCatching {
            prefs?.edit()?.remove(KEY_CHANNELS_JSON)?.apply()
        }
    }

    private fun loadCachedChannels(): List<LiveSportsChannel> = runCatching {
        LiveSportsCacheCodec.decode(prefs?.getString(KEY_CHANNELS_JSON, null))
    }.getOrDefault(emptyList())
}
