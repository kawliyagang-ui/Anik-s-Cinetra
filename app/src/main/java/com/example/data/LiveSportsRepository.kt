package com.example.data

import android.content.Context
import android.util.Log
import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.util.M3uParser
import com.cinetra.shared.util.OperationType
import com.cinetra.shared.util.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Explicit UI state for Main App Live Sports.
 * Loading always terminates within [LiveSportsLoadLogic.LOAD_TIMEOUT_MS].
 */
sealed interface LiveSportsUiState {
    data class Loading(val cachedChannels: List<LiveSportsChannel> = emptyList()) : LiveSportsUiState
    data class Success(val channels: List<LiveSportsChannel>) : LiveSportsUiState
    data class Error(
        val message: String,
        val cachedChannels: List<LiveSportsChannel> = emptyList(),
    ) : LiveSportsUiState
}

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
 * Pure, JVM-testable coordinator for Live Sports Firestore reads.
 * Enforces a hard total timeout covering metadata + all chunks, safe chunk parsing,
 * explicit state resolution, and non-destructive caching.
 */
object LiveSportsLoadLogic {

    const val LOAD_TIMEOUT_MS = 15_000L

    data class ConfigMeta(
        val exists: Boolean,
        val chunksCount: Int = 0,
        val channelCount: Int = 0,
        val sourceType: String = "file",
    )

    data class ChunkDocPayload(
        val id: String,
        val data: Map<String, Any?>,
    )

    fun parseConfigMeta(exists: Boolean, raw: Map<String, Any?>?): ConfigMeta {
        if (!exists) return ConfigMeta(exists = false)
        val map = raw.orEmpty()
        val chunksCount = (map["chunksCount"] as? Number)?.toInt()
            ?: (map["chunkCount"] as? Number)?.toInt()
            ?: (map["totalChunks"] as? Number)?.toInt()
            ?: 0
        val channelCount = (map["channelCount"] as? Number)?.toInt()
            ?: (map["channelsCount"] as? Number)?.toInt()
            ?: 0
        val sourceType = (map["sourceType"] as? String)?.trim().orEmpty().ifBlank { "file" }
        return ConfigMeta(
            exists = true,
            chunksCount = chunksCount.coerceAtLeast(0),
            channelCount = channelCount.coerceAtLeast(0),
            sourceType = sourceType,
        )
    }

    fun extractChannelsFromChunks(
        chunkDocs: List<ChunkDocPayload>,
        expectedChunksCount: Int,
    ): Pair<List<LiveSportsChannel>, Int> {
        if (chunkDocs.isEmpty()) return emptyList<LiveSportsChannel>() to 0

        val indexedDocs = chunkDocs.map { doc ->
            val idx = (doc.data["chunkIndex"] as? Number)?.toInt()
                ?: doc.id.substringAfter('_', "").toIntOrNull()
            Triple(idx, doc.id, doc.data)
        }

        val scopedDocs = if (expectedChunksCount > 0) {
            val withinCount = indexedDocs.filter { (idx, _, _) -> idx == null || idx < expectedChunksCount }
            // Never silently drop all chunks if chunkIndex/chunksCount numbering diverges
            withinCount.ifEmpty { indexedDocs }
        } else {
            indexedDocs
        }

        val sortedDocs = scopedDocs.sortedWith(
            compareBy<Triple<Int?, String, Map<String, Any?>>> { it.first ?: Int.MAX_VALUE }
                .thenBy { it.second }
        )

        val channels = mutableListOf<LiveSportsChannel>()
        var malformedChunks = 0
        for ((_, _, rawData) in sortedDocs) {
            val parsed = runCatching { M3uParser.mapChannelsFromRawChunk(rawData) }
            val list = parsed.getOrNull()
            if (list == null) {
                malformedChunks++
            } else {
                if (list.isEmpty() && rawData.containsKey("channels")) {
                    malformedChunks++
                }
                channels.addAll(list)
            }
        }
        return channels to malformedChunks
    }

    fun formatError(error: Throwable, databaseId: String = ""): String {
        val dbSuffix = if (databaseId.isNotBlank()) " (db=$databaseId)" else ""
        if (error is TimeoutCancellationException) {
            return "[TIMEOUT] Live Sports took longer than 15s to load. Check connection and tap Retry.$dbSuffix"
        }
        val fe = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return if (fe != null) {
            "[${fe.code.name}] ${fe.message ?: "Unable to load Live Sports."}$dbSuffix"
        } else {
            val msg = error.localizedMessage ?: error.message ?: "Unable to load Live Sports right now."
            "$msg$dbSuffix"
        }
    }

    suspend fun executeBoundedLoad(
        timeoutMs: Long = LOAD_TIMEOUT_MS,
        databaseId: String = "",
        cachedChannelsProvider: () -> List<LiveSportsChannel>,
        onCacheUpdated: (List<LiveSportsChannel>) -> Unit,
        fetchConfig: suspend () -> ConfigMeta,
        fetchChunks: suspend () -> List<ChunkDocPayload>,
    ): LiveSportsUiState {
        return try {
            withTimeout(timeoutMs) {
                val config = fetchConfig()
                if (!config.exists) {
                    return@withTimeout LiveSportsUiState.Success(emptyList())
                }
                if (config.chunksCount <= 0 && config.channelCount <= 0) {
                    return@withTimeout LiveSportsUiState.Success(emptyList())
                }

                val chunkDocs = fetchChunks()
                if (chunkDocs.isEmpty()) {
                    val expected = maxOf(config.chunksCount, 1)
                    return@withTimeout LiveSportsUiState.Error(
                        message = "Published playlist expects $expected chunk(s), but no chunk documents were found.",
                        cachedChannels = cachedChannelsProvider(),
                    )
                }

                val (channels, malformedCount) = extractChannelsFromChunks(chunkDocs, config.chunksCount)
                if (channels.isEmpty()) {
                    val detail = if (malformedCount > 0) {
                        "Published playlist chunks ($malformedCount) could not be parsed into playable channels."
                    } else {
                        "Published playlist metadata lists ${config.channelCount} channel(s), but chunks contained 0 valid streams."
                    }
                    return@withTimeout LiveSportsUiState.Error(
                        message = detail,
                        cachedChannels = cachedChannelsProvider(),
                    )
                }

                onCacheUpdated(channels)
                LiveSportsUiState.Success(channels)
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                LiveSportsUiState.Error(
                    message = formatError(ce, databaseId),
                    cachedChannels = cachedChannelsProvider(),
                )
            } else {
                throw ce
            }
        } catch (e: Exception) {
            LiveSportsUiState.Error(
                message = formatError(e, databaseId),
                cachedChannels = cachedChannelsProvider(),
            )
        }
    }
}

/**
 * Read-only Firestore repository for Live Sports channels published by the Admin app.
 * Reads from the named Firestore database with a hard 15s total timeout (config + chunks),
 * never clears a good cache on empty/error reads, and exposes explicit Loading/Success/Error states.
 */
class LiveSportsRepository(
    private val db: FirebaseFirestore?,
    context: Context,
    private val databaseId: String = "",
) {
    private companion object {
        const val TAG = "LiveSportsRepo"
        const val PREFS_NAME = "cinetra_live_sports_cache"
        const val KEY_CHANNELS_JSON = "cached_channels_json"
    }

    private val prefs = runCatching {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    fun loadCachedChannels(): List<LiveSportsChannel> = runCatching {
        LiveSportsCacheCodec.decode(prefs?.getString(KEY_CHANNELS_JSON, null))
    }.getOrDefault(emptyList())

    suspend fun loadLiveSports(): LiveSportsUiState {
        val firestore = db
        if (firestore == null) {
            return LiveSportsUiState.Error(
                message = "Live Sports database configuration is missing.",
                cachedChannels = loadCachedChannels(),
            )
        }

        val configRef = firestore.collection("live_sports").document("config")
        val state = LiveSportsLoadLogic.executeBoundedLoad(
            timeoutMs = LiveSportsLoadLogic.LOAD_TIMEOUT_MS,
            databaseId = databaseId,
            cachedChannelsProvider = ::loadCachedChannels,
            onCacheUpdated = ::saveCachedChannels,
            fetchConfig = {
                try {
                    val snap = configRef.get(Source.SERVER).await()
                    val raw = snap.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    LiveSportsLoadLogic.parseConfigMeta(snap.exists(), raw)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.GET, "live_sports/config")
                    throw e
                }
            },
            fetchChunks = {
                try {
                    val querySnap = configRef.collection("chunks").get(Source.SERVER).await()
                    querySnap.documents.map { doc ->
                        LiveSportsLoadLogic.ChunkDocPayload(
                            id = doc.id,
                            data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyMap(),
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.LIST, "live_sports/config/chunks")
                    throw e
                }
            },
        )
        if (state is LiveSportsUiState.Error) {
            Log.w(TAG, "loadLiveSports failed: ${state.message}")
        }
        return state
    }

    private fun saveCachedChannels(channels: List<LiveSportsChannel>) {
        if (channels.isEmpty()) return
        runCatching {
            prefs?.edit()?.putString(KEY_CHANNELS_JSON, LiveSportsCacheCodec.encode(channels))?.apply()
        }
    }
}
