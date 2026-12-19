package com.example.data

import android.content.Context
import com.cinetra.shared.tmdb.TmdbGenreDto
import com.cinetra.shared.tmdb.TmdbMediaDto
import com.cinetra.shared.util.HomeCacheFreshnessPolicy
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class CachedHomeCatalogSnapshot(
    val fetchedAtMs: Long = 0L,
    val fetchedDate: String = "",
    val trending: List<TmdbMediaDto> = emptyList(),
    val trendingMovies: List<TmdbMediaDto> = emptyList(),
    val trendingTv: List<TmdbMediaDto> = emptyList(),
    val popularMovies: List<TmdbMediaDto> = emptyList(),
    val latestMovies: List<TmdbMediaDto> = emptyList(),
    val topRatedMovies: List<TmdbMediaDto> = emptyList(),
    val popularTv: List<TmdbMediaDto> = emptyList(),
    val latestTv: List<TmdbMediaDto> = emptyList(),
    val topRatedTv: List<TmdbMediaDto> = emptyList(),
    val upcomingMovies: List<TmdbMediaDto> = emptyList(),
    val upcomingTv: List<TmdbMediaDto> = emptyList(),
    val ottMoviesByPlatform: Map<String, List<TmdbMediaDto>> = emptyMap(),
    val ottTvByPlatform: Map<String, List<TmdbMediaDto>> = emptyMap(),
    val genres: List<TmdbGenreDto> = emptyList(),
    val moviesTotalPages: Int = 1,
    val tvTotalPages: Int = 1,
    val todayReleasedMovies: List<TmdbMediaDto> = emptyList(),
    val todayReleasedTv: List<TmdbMediaDto> = emptyList(),
)

/**
 * Local disk cache for Home TMDB catalog sections with strict 6-hour + calendar-date expiry.
 * Never returns snapshots from a previous day or older than 6 hours.
 */
class HomeCatalogCacheStore(private val context: Context) {

    private val cacheFile: File by lazy {
        File(context.applicationContext.cacheDir, CACHE_FILE_NAME)
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val adapter by lazy {
        moshi.adapter(CachedHomeCatalogSnapshot::class.java)
    }

    data class CachedHomeLookup(
        val snapshot: CachedHomeCatalogSnapshot,
        val isExpired: Boolean,
    )

    /**
     * Reads any valid cached snapshot immediately for instant cache-first Home rendering.
     * Does NOT delete expired cache files on read so offline/slow launches never lose posters.
     */
    suspend fun readAnyCached(
        nowMs: Long = System.currentTimeMillis(),
        todayDate: String = LocalDate.now().toString(),
    ): CachedHomeLookup? = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext null
        val snapshot = runCatching {
            adapter.fromJson(cacheFile.readText())
        }.getOrNull() ?: return@withContext null
        val hasContent = snapshot.trendingMovies.isNotEmpty() ||
            snapshot.latestMovies.isNotEmpty() ||
            snapshot.popularMovies.isNotEmpty() ||
            snapshot.trendingTv.isNotEmpty() ||
            snapshot.popularTv.isNotEmpty()
        if (!hasContent) return@withContext null
        val expired = HomeCacheFreshnessPolicy.isCacheExpired(
            fetchedAtMs = snapshot.fetchedAtMs,
            fetchedDate = snapshot.fetchedDate,
            nowMs = nowMs,
            todayDate = todayDate,
        )
        CachedHomeLookup(snapshot = snapshot, isExpired = expired)
    }

    suspend fun readIfFresh(
        nowMs: Long = System.currentTimeMillis(),
        todayDate: String = LocalDate.now().toString(),
    ): CachedHomeCatalogSnapshot? = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext null
        val snapshot = runCatching {
            adapter.fromJson(cacheFile.readText())
        }.getOrNull()

        if (snapshot == null ||
            HomeCacheFreshnessPolicy.isCacheExpired(
                fetchedAtMs = snapshot.fetchedAtMs,
                fetchedDate = snapshot.fetchedDate,
                nowMs = nowMs,
                todayDate = todayDate,
            )
        ) {
            runCatching { cacheFile.delete() }
            return@withContext null
        }
        snapshot
    }

    suspend fun write(snapshot: CachedHomeCatalogSnapshot) = withContext(Dispatchers.IO) {
        runCatching {
            val json = adapter.toJson(snapshot)
            cacheFile.writeText(json)
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching {
            if (cacheFile.exists()) cacheFile.delete()
        }
    }

    private companion object {
        const val CACHE_FILE_NAME = "cinetra_home_catalog_v2.json"
    }
}
