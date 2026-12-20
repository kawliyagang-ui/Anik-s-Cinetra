package com.cinetra.shared.tmdb

import com.cinetra.shared.util.ReleaseEligibilityGate
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

object TmdbImageUrl {
    fun poster(path: String?): String =
        if (path.isNullOrBlank()) "" else if (path.startsWith("http")) path else "https://image.tmdb.org/t/p/w500$path"

    fun backdrop(path: String?): String =
        if (path.isNullOrBlank()) "" else if (path.startsWith("http")) path else "https://image.tmdb.org/t/p/w780$path"

    fun posterWithFallback(posterPath: String?, backdropPath: String?): String =
        poster(posterPath).ifBlank { backdrop(backdropPath) }

    fun profile(path: String?): String =
        if (path.isNullOrBlank()) "" else if (path.startsWith("http")) path else "https://image.tmdb.org/t/p/w185$path"
}

data class LatestMoviesQueryParams(
    val primaryReleaseDateGte: String,
    val primaryReleaseDateLte: String,
    val sortBy: String = "primary_release_date.desc",
    val voteCountGte: Int = 5,
)

data class LatestTvQueryParams(
    val firstAirDateGte: String? = null,
    val firstAirDateLte: String? = null,
    val airDateGte: String? = null,
    val airDateLte: String? = null,
    val sortBy: String,
)

data class OttProviderWindowParams(
    val releaseDateGte: String,
    val releaseDateLte: String,
    val sortBy: String = "popularity.desc",
)

data class OttProviderQueryStep(
    val label: String,
    val watchRegion: String?,
    val dateGte: String?,
    val dateLte: String?,
    val sortBy: String = "popularity.desc",
    val allowUndated: Boolean = false,
)

object TmdbDiscoveryQueryBuilder {
    const val LATEST_MOVIES_WINDOW_DAYS = 45L
    const val LATEST_MOVIES_MIN_VOTES = 5
    const val LATEST_TV_PREMIERE_WINDOW_DAYS = 90L
    const val LATEST_TV_AIRING_FALLBACK_DAYS = 14L
    const val LATEST_TV_MIN_RESULTS = 6
    const val OTT_RECENT_WINDOW_DAYS = 540L
    const val OTT_MIN_RESULTS = 6
    private val OTT_FALLBACK_REGIONS = listOf("US", "GB", "IN", "CA")

    fun latestMoviesParams(today: LocalDate = LocalDate.now()): LatestMoviesQueryParams =
        LatestMoviesQueryParams(
            primaryReleaseDateGte = today.minusDays(LATEST_MOVIES_WINDOW_DAYS).toString(),
            primaryReleaseDateLte = today.toString(),
            sortBy = "primary_release_date.desc",
            voteCountGte = LATEST_MOVIES_MIN_VOTES,
        )

    fun latestTvPrimaryParams(today: LocalDate = LocalDate.now()): LatestTvQueryParams =
        LatestTvQueryParams(
            firstAirDateGte = today.minusDays(LATEST_TV_PREMIERE_WINDOW_DAYS).toString(),
            firstAirDateLte = today.toString(),
            sortBy = "first_air_date.desc",
        )

    fun latestTvFallbackParams(today: LocalDate = LocalDate.now()): LatestTvQueryParams =
        LatestTvQueryParams(
            airDateGte = today.minusDays(LATEST_TV_AIRING_FALLBACK_DAYS).toString(),
            airDateLte = today.toString(),
            sortBy = "popularity.desc",
        )

    fun ottProviderWindowParams(today: LocalDate = LocalDate.now()): OttProviderWindowParams =
        OttProviderWindowParams(
            releaseDateGte = today.minusDays(OTT_RECENT_WINDOW_DAYS).toString(),
            releaseDateLte = today.toString(),
            sortBy = "popularity.desc",
        )

    fun ottProviderFallbackSteps(
        primaryRegion: String? = "US",
        today: LocalDate = LocalDate.now(),
    ): List<OttProviderQueryStep> {
        val window = ottProviderWindowParams(today)
        val normalizedPrimary = primaryRegion?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val steps = mutableListOf<OttProviderQueryStep>()

        if (normalizedPrimary != null) {
            steps += OttProviderQueryStep(
                label = "primary_${normalizedPrimary}_windowed",
                watchRegion = normalizedPrimary,
                dateGte = window.releaseDateGte,
                dateLte = window.releaseDateLte,
                sortBy = window.sortBy,
                allowUndated = false,
            )
            steps += OttProviderQueryStep(
                label = "primary_${normalizedPrimary}_all_time",
                watchRegion = normalizedPrimary,
                dateGte = null,
                dateLte = window.releaseDateLte,
                sortBy = window.sortBy,
                allowUndated = false,
            )
        }

        val secondaryRegions = OTT_FALLBACK_REGIONS
            .filter { !it.equals(normalizedPrimary, ignoreCase = true) }
            .take(2)
        for (region in secondaryRegions) {
            steps += OttProviderQueryStep(
                label = "fallback_${region}_all_time",
                watchRegion = region,
                dateGte = null,
                dateLte = window.releaseDateLte,
                sortBy = window.sortBy,
                allowUndated = false,
            )
        }

        steps += OttProviderQueryStep(
            label = "global_no_region",
            watchRegion = null,
            dateGte = null,
            dateLte = window.releaseDateLte,
            sortBy = window.sortBy,
            allowUndated = false,
        )
        steps += OttProviderQueryStep(
            label = "global_unfiltered",
            watchRegion = null,
            dateGte = null,
            dateLte = null,
            sortBy = window.sortBy,
            allowUndated = true,
        )
        return steps
    }

    fun shouldContinueOttFallback(
        currentResultCount: Int,
        page: Int,
        minResults: Int = OTT_MIN_RESULTS,
    ): Boolean = if (page <= 1) {
        currentResultCount < minResults
    } else {
        currentResultCount == 0
    }

    fun isOttItemEligible(
        dateStr: String?,
        today: LocalDate = LocalDate.now(),
        allowUndated: Boolean = false,
    ): Boolean {
        val parsed = ReleaseEligibilityGate.parseDate(dateStr) ?: return allowUndated
        return !parsed.isAfter(today)
    }
}

@JsonClass(generateAdapter = true)
data class TmdbPagedResponse(
    val page: Int = 1,
    @Json(name = "total_pages") val totalPages: Int = 1,
    val results: List<TmdbMediaDto> = emptyList(),
)

data class TmdbPagedResult(
    val page: Int,
    val totalPages: Int,
    val items: List<TmdbMediaDto>,
)

@JsonClass(generateAdapter = true)
data class TmdbMediaDto(
    val id: Long = 0L,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "media_type") val mediaType: String? = null,
    @Json(name = "genre_ids") val genreIds: List<Int> = emptyList(),
    @Json(name = "original_title") val originalTitle: String? = null,
    @Json(name = "original_name") val originalName: String? = null,
    @Json(name = "original_language") val originalLanguage: String? = null,
    val popularity: Double = 0.0,
    @Json(name = "profile_path") val profilePath: String? = null,
    @Json(name = "known_for_department") val knownForDepartment: String? = null,
    @Json(name = "known_for") val knownFor: List<TmdbMediaDto> = emptyList(),
    val adult: Boolean = false,
) {
    val displayTitle: String get() = title ?: name ?: "Untitled"
    val displayOriginalTitle: String get() = originalTitle ?: originalName ?: ""
    val displayDate: String get() = releaseDate ?: firstAirDate ?: ""
    val resolvedMediaType: String get() = mediaType ?: if (name != null && title == null) "tv" else "movie"
    val displayYear: String get() = displayDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
    val displayImageUrl: String
        get() = if (resolvedMediaType == "person") {
            TmdbImageUrl.profile(profilePath)
        } else {
            TmdbImageUrl.posterWithFallback(posterPath, backdropPath)
        }
}

@JsonClass(generateAdapter = true)
data class TmdbGenreDto(
    val id: Int = 0,
    val name: String = "",
)

@JsonClass(generateAdapter = true)
data class TmdbGenresResponse(
    val genres: List<TmdbGenreDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class TmdbMovieDetailDto(
    val id: Long = 0L,
    val title: String = "",
    val overview: String = "",
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "release_date") val releaseDate: String? = null,
    val runtime: Int? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    @Json(name = "original_language") val originalLanguage: String? = null,
    val adult: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class TmdbSeasonSummaryDto(
    val id: Long = 0L,
    val name: String = "",
    val overview: String = "",
    @Json(name = "season_number") val seasonNumber: Int = 0,
    @Json(name = "episode_count") val episodeCount: Int = 0,
    @Json(name = "poster_path") val posterPath: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbLastEpisodeDto(
    val id: Long = 0L,
    val name: String = "",
    @Json(name = "episode_number") val episodeNumber: Int = 0,
    @Json(name = "season_number") val seasonNumber: Int = 0,
    @Json(name = "air_date") val airDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbTvDetailDto(
    val id: Long = 0L,
    val name: String = "",
    val overview: String = "",
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double = 0.0,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
    @Json(name = "number_of_seasons") val numberOfSeasons: Int = 0,
    val status: String? = null,
    @Json(name = "last_episode_to_air") val lastEpisodeToAir: TmdbLastEpisodeDto? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    val seasons: List<TmdbSeasonSummaryDto> = emptyList(),
    @Json(name = "original_language") val originalLanguage: String? = null,
    val adult: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class TmdbEpisodeDto(
    val id: Long = 0L,
    val name: String = "",
    val overview: String = "",
    @Json(name = "episode_number") val episodeNumber: Int = 1,
    @Json(name = "season_number") val seasonNumber: Int = 1,
    @Json(name = "still_path") val stillPath: String? = null,
    val runtime: Int? = null,
    @Json(name = "air_date") val airDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbSeasonDetailDto(
    val id: Long = 0L,
    val name: String = "",
    val overview: String = "",
    @Json(name = "season_number") val seasonNumber: Int = 1,
    @Json(name = "poster_path") val posterPath: String? = null,
    val episodes: List<TmdbEpisodeDto> = emptyList(),
)

interface TmdbApiService {
    @GET("trending/all/day")
    suspend fun getTrendingAll(@Query("api_key") apiKey: String): TmdbPagedResponse

    @GET("trending/movie/day")
    suspend fun getTrendingMoviesDay(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("trending/tv/day")
    suspend fun getTrendingTvDay(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("movie/now_playing")
    suspend fun getNowPlayingMovies(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("tv/popular")
    suspend fun getPopularTv(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("tv/top_rated")
    suspend fun getTopRatedTv(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("page") page: Int = 1,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbPagedResponse

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("page") page: Int = 1,
        @Query("year") year: Int? = null,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbPagedResponse

    @GET("search/tv")
    suspend fun searchTv(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("page") page: Int = 1,
        @Query("first_air_date_year") firstAirDateYear: Int? = null,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbPagedResponse

    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(
        @Path("movie_id") movieId: Long,
        @Query("api_key") apiKey: String,
    ): TmdbMovieDetailDto

    @GET("tv/{tv_id}")
    suspend fun getTvDetails(
        @Path("tv_id") tvId: Long,
        @Query("api_key") apiKey: String,
    ): TmdbTvDetailDto

    @GET("tv/{tv_id}/season/{season_number}")
    suspend fun getTvSeasonDetails(
        @Path("tv_id") tvId: Long,
        @Path("season_number") seasonNumber: Int,
        @Query("api_key") apiKey: String,
    ): TmdbSeasonDetailDto

    @GET("discover/movie")
    suspend fun discoverMovies(
        @Query("api_key") apiKey: String,
        @Query("with_genres") genreId: Int? = null,
        @Query("with_original_language") language: String? = null,
        @Query("sort_by") sortBy: String? = null,
        @Query("with_watch_providers") watchProviders: String? = null,
        @Query("watch_region") watchRegion: String? = null,
        @Query("primary_release_date.gte") primaryReleaseDateGte: String? = null,
        @Query("primary_release_date.lte") primaryReleaseDateLte: String? = null,
        @Query("primary_release_year") primaryReleaseYear: Int? = null,
        @Query("vote_count.gte") voteCountGte: Int? = null,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("discover/tv")
    suspend fun discoverTv(
        @Query("api_key") apiKey: String,
        @Query("with_genres") genreId: Int? = null,
        @Query("with_original_language") language: String? = null,
        @Query("sort_by") sortBy: String? = null,
        @Query("with_watch_providers") watchProviders: String? = null,
        @Query("watch_region") watchRegion: String? = null,
        @Query("first_air_date.gte") firstAirDateGte: String? = null,
        @Query("first_air_date.lte") firstAirDateLte: String? = null,
        @Query("air_date.gte") airDateGte: String? = null,
        @Query("air_date.lte") airDateLte: String? = null,
        @Query("first_air_date_year") firstAirDateYear: Int? = null,
        @Query("vote_count.gte") voteCountGte: Int? = null,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("movie/upcoming")
    suspend fun getUpcomingMovies(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("tv/on_the_air")
    suspend fun getUpcomingTv(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
    ): TmdbPagedResponse

    @GET("genre/movie/list")
    suspend fun getMovieGenres(@Query("api_key") apiKey: String): TmdbGenresResponse

    @GET("genre/tv/list")
    suspend fun getTvGenres(@Query("api_key") apiKey: String): TmdbGenresResponse
}

class TmdbRepository(private val apiKey: String) {
    private val service: TmdbApiService by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TmdbApiService::class.java)
    }

    fun isConfigured(): Boolean = apiKey.isNotBlank() && apiKey != "MY_TMDB_API_KEY"

    suspend fun fetchTrending(): Result<List<TmdbMediaDto>> = runSafe {
        service.getTrendingAll(apiKey).results.filter { it.resolvedMediaType in listOf("movie", "tv") }
    }

    suspend fun fetchTrendingMoviesDay(): Result<List<TmdbMediaDto>> = runSafe {
        service.getTrendingMoviesDay(apiKey, page = 1).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun fetchTrendingMoviesDayPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getTrendingMoviesDay(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun fetchTrendingTvDay(): Result<List<TmdbMediaDto>> = runSafe {
        service.getTrendingTvDay(apiKey, page = 1).results.map { it.copy(mediaType = "tv") }
    }

    suspend fun fetchTrendingTvDayPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getTrendingTvDay(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun fetchPopularMovies(): Result<List<TmdbMediaDto>> = runSafe {
        service.getPopularMovies(apiKey).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun fetchPopularMoviesPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getPopularMovies(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun fetchTopRatedMovies(): Result<List<TmdbMediaDto>> = runSafe {
        service.getTopRatedMovies(apiKey).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun fetchTopRatedMoviesPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getTopRatedMovies(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun fetchTopRatedTv(): Result<List<TmdbMediaDto>> = runSafe {
        service.getPopularTv(apiKey).results.map { it.copy(mediaType = "tv") }.sortedByDescending { it.voteAverage }
    }

    suspend fun fetchTopRatedTvPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getTopRatedTv(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun fetchLatestMovies(today: LocalDate = LocalDate.now()): Result<List<TmdbMediaDto>> {
        val pageRes = fetchLatestMoviesPage(page = 1, today = today)
        val items = pageRes.getOrDefault(TmdbPagedResult(1, 1, emptyList())).items
        if (items.isNotEmpty()) return Result.success(items)
        val popular = fetchPopularMovies().getOrDefault(emptyList())
        if (popular.isNotEmpty()) return Result.success(popular)
        return fetchTrendingMoviesDay()
    }

    suspend fun fetchLatestMoviesPage(
        page: Int = 1,
        today: LocalDate = LocalDate.now(),
    ): Result<TmdbPagedResult> = runSafe {
        val params = TmdbDiscoveryQueryBuilder.latestMoviesParams(today)
        val response = service.discoverMovies(
            apiKey = apiKey,
            sortBy = params.sortBy,
            primaryReleaseDateGte = params.primaryReleaseDateGte,
            primaryReleaseDateLte = params.primaryReleaseDateLte,
            voteCountGte = params.voteCountGte,
            page = page.coerceAtLeast(1),
        )
        val releasedItems = response.results
            .map { it.copy(mediaType = "movie") }
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = releasedItems,
        )
    }

    suspend fun fetchLatestTv(today: LocalDate = LocalDate.now()): Result<List<TmdbMediaDto>> {
        val pageRes = fetchLatestTvPage(page = 1, today = today)
        val items = pageRes.getOrDefault(TmdbPagedResult(1, 1, emptyList())).items
        if (items.isNotEmpty()) return Result.success(items)
        val popular = fetchPopularTv().getOrDefault(emptyList())
        if (popular.isNotEmpty()) return Result.success(popular)
        return fetchTrendingTvDay()
    }

    suspend fun fetchLatestTvPage(
        page: Int = 1,
        today: LocalDate = LocalDate.now(),
    ): Result<TmdbPagedResult> = runSafe {
        val safePage = page.coerceAtLeast(1)
        val primary = TmdbDiscoveryQueryBuilder.latestTvPrimaryParams(today)
        val primaryResp = service.discoverTv(
            apiKey = apiKey,
            sortBy = primary.sortBy,
            firstAirDateGte = primary.firstAirDateGte,
            firstAirDateLte = primary.firstAirDateLte,
            page = safePage,
        )
        val primaryItems = primaryResp.results
            .map { it.copy(mediaType = "tv") }
            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }

        if (primaryItems.size >= TmdbDiscoveryQueryBuilder.LATEST_TV_MIN_RESULTS) {
            TmdbPagedResult(
                page = primaryResp.page,
                totalPages = primaryResp.totalPages.coerceAtLeast(primaryResp.page),
                items = primaryItems,
            )
        } else {
            val fallback = TmdbDiscoveryQueryBuilder.latestTvFallbackParams(today)
            val fallbackResp = service.discoverTv(
                apiKey = apiKey,
                sortBy = fallback.sortBy,
                airDateGte = fallback.airDateGte,
                airDateLte = fallback.airDateLte,
                page = safePage,
            )
            val fallbackItems = fallbackResp.results
                .map { it.copy(mediaType = "tv") }
                .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
            val merged = (primaryItems + fallbackItems).distinctBy { it.id }
            TmdbPagedResult(
                page = maxOf(primaryResp.page, fallbackResp.page),
                totalPages = maxOf(primaryResp.totalPages, fallbackResp.totalPages).coerceAtLeast(safePage),
                items = merged,
            )
        }
    }

    suspend fun fetchPopularTv(): Result<List<TmdbMediaDto>> = runSafe {
        service.getPopularTv(apiKey).results.map { it.copy(mediaType = "tv") }
    }

    suspend fun fetchPopularTvPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getPopularTv(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun fetchUpcomingMovies(): Result<List<TmdbMediaDto>> = runSafe {
        service.getUpcomingMovies(apiKey).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun fetchUpcomingMoviesPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getUpcomingMovies(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun fetchUpcomingTv(): Result<List<TmdbMediaDto>> = runSafe {
        service.getUpcomingTv(apiKey).results.map { it.copy(mediaType = "tv") }
    }

    suspend fun fetchUpcomingTvPage(page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.getUpcomingTv(apiKey, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun discoverMoviesByGenre(genreId: Int): Result<List<TmdbMediaDto>> = runSafe {
        service.discoverMovies(apiKey, genreId = genreId).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun discoverMoviesByGenrePage(genreId: Int, page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverMovies(apiKey, genreId = genreId, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun discoverTvByGenrePage(genreId: Int, page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverTv(apiKey, genreId = genreId, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun discoverMoviesByLanguage(languageCode: String): Result<List<TmdbMediaDto>> = runSafe {
        service.discoverMovies(apiKey, language = languageCode).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun discoverMoviesByLanguagePage(languageCode: String, page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverMovies(apiKey, language = languageCode, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun discoverTvByLanguage(languageCode: String): Result<List<TmdbMediaDto>> = runSafe {
        service.discoverTv(apiKey, language = languageCode).results.map { it.copy(mediaType = "tv") }
    }

    suspend fun discoverTvByLanguagePage(languageCode: String, page: Int = 1): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverTv(apiKey, language = languageCode, page = page.coerceAtLeast(1))
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun discoverMoviesByProvider(
        providerId: String,
        region: String = "US",
        today: LocalDate = LocalDate.now(),
    ): Result<List<TmdbMediaDto>> =
        discoverMoviesByProviderPage(
            providerId = providerId,
            page = 1,
            region = region,
            today = today,
        ).map { it.items }

    suspend fun discoverMoviesByProviderPage(
        providerId: String,
        page: Int = 1,
        region: String = "US",
        today: LocalDate = LocalDate.now(),
    ): Result<TmdbPagedResult> = runSafe {
        val safePage = page.coerceAtLeast(1)
        val steps = TmdbDiscoveryQueryBuilder.ottProviderFallbackSteps(primaryRegion = region, today = today)
        val merged = LinkedHashMap<Long, TmdbMediaDto>()
        var bestTotalPages = safePage
        var anyStepSucceeded = false
        var lastError: Throwable? = null

        for (step in steps) {
            val attempt = runCatching {
                service.discoverMovies(
                    apiKey = apiKey,
                    sortBy = step.sortBy,
                    watchProviders = providerId,
                    watchRegion = step.watchRegion,
                    primaryReleaseDateGte = step.dateGte,
                    primaryReleaseDateLte = step.dateLte,
                    page = safePage,
                )
            }
            attempt.onSuccess { resp ->
                anyStepSucceeded = true
                if (resp.totalPages > bestTotalPages) bestTotalPages = resp.totalPages
                resp.results
                    .map { it.copy(mediaType = "movie") }
                    .filter { TmdbDiscoveryQueryBuilder.isOttItemEligible(it.releaseDate, today, step.allowUndated) }
                    .forEach { dto -> merged.putIfAbsent(dto.id, dto) }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                lastError = err
            }

            if (!TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(merged.size, safePage)) {
                break
            }
        }

        if (merged.isEmpty() && !anyStepSucceeded && lastError != null) {
            throw lastError
        }

        TmdbPagedResult(
            page = safePage,
            totalPages = bestTotalPages.coerceAtLeast(safePage),
            items = merged.values.toList(),
        )
    }

    suspend fun discoverTvByProvider(
        providerId: String,
        region: String = "US",
        today: LocalDate = LocalDate.now(),
    ): Result<List<TmdbMediaDto>> =
        discoverTvByProviderPage(
            providerId = providerId,
            page = 1,
            region = region,
            today = today,
        ).map { it.items }

    suspend fun discoverTvByProviderPage(
        providerId: String,
        page: Int = 1,
        region: String = "US",
        today: LocalDate = LocalDate.now(),
    ): Result<TmdbPagedResult> = runSafe {
        val safePage = page.coerceAtLeast(1)
        val steps = TmdbDiscoveryQueryBuilder.ottProviderFallbackSteps(primaryRegion = region, today = today)
        val merged = LinkedHashMap<Long, TmdbMediaDto>()
        var bestTotalPages = safePage
        var anyStepSucceeded = false
        var lastError: Throwable? = null

        for (step in steps) {
            val attempt = runCatching {
                service.discoverTv(
                    apiKey = apiKey,
                    sortBy = step.sortBy,
                    watchProviders = providerId,
                    watchRegion = step.watchRegion,
                    firstAirDateGte = step.dateGte,
                    firstAirDateLte = step.dateLte,
                    page = safePage,
                )
            }
            attempt.onSuccess { resp ->
                anyStepSucceeded = true
                if (resp.totalPages > bestTotalPages) bestTotalPages = resp.totalPages
                resp.results
                    .map { it.copy(mediaType = "tv") }
                    .filter { TmdbDiscoveryQueryBuilder.isOttItemEligible(it.firstAirDate, today, step.allowUndated) }
                    .forEach { dto -> merged.putIfAbsent(dto.id, dto) }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                lastError = err
            }

            if (!TmdbDiscoveryQueryBuilder.shouldContinueOttFallback(merged.size, safePage)) {
                break
            }
        }

        if (merged.isEmpty() && !anyStepSucceeded && lastError != null) {
            throw lastError
        }

        TmdbPagedResult(
            page = safePage,
            totalPages = bestTotalPages.coerceAtLeast(safePage),
            items = merged.values.toList(),
        )
    }

    suspend fun search(query: String): Result<List<TmdbMediaDto>> = runSafe {
        if (query.isBlank()) emptyList()
        else service.searchMulti(apiKey, query).results.filter { it.resolvedMediaType in listOf("movie", "tv") }
    }

    suspend fun searchMultiPage(
        query: String,
        page: Int = 1,
        includePeople: Boolean = true,
        includeAdult: Boolean = false,
    ): Result<TmdbPagedResult> = runSafe {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            TmdbPagedResult(page = 1, totalPages = 1, items = emptyList())
        } else {
            val response = service.searchMulti(
                apiKey = apiKey,
                query = trimmed,
                page = page.coerceAtLeast(1),
                includeAdult = includeAdult,
            )
            val allowed = if (includePeople) setOf("movie", "tv", "person") else setOf("movie", "tv")
            TmdbPagedResult(
                page = response.page,
                totalPages = response.totalPages.coerceAtLeast(response.page),
                items = response.results.filter { it.resolvedMediaType in allowed },
            )
        }
    }

    suspend fun searchMovies(query: String): Result<List<TmdbMediaDto>> = runSafe {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else service.searchMovies(apiKey, trimmed).results.map { it.copy(mediaType = "movie") }
    }

    suspend fun searchMoviesPage(
        query: String,
        page: Int = 1,
        year: Int? = null,
    ): Result<TmdbPagedResult> = runSafe {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            TmdbPagedResult(page = 1, totalPages = 1, items = emptyList())
        } else {
            val response = service.searchMovies(apiKey, trimmed, page = page.coerceAtLeast(1), year = year)
            TmdbPagedResult(
                page = response.page,
                totalPages = response.totalPages.coerceAtLeast(response.page),
                items = response.results.map { it.copy(mediaType = "movie") },
            )
        }
    }

    suspend fun searchTv(query: String): Result<List<TmdbMediaDto>> = runSafe {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else service.searchTv(apiKey, trimmed).results.map { it.copy(mediaType = "tv") }
    }

    suspend fun searchTvPage(
        query: String,
        page: Int = 1,
        firstAirDateYear: Int? = null,
    ): Result<TmdbPagedResult> = runSafe {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            TmdbPagedResult(page = 1, totalPages = 1, items = emptyList())
        } else {
            val response = service.searchTv(
                apiKey = apiKey,
                query = trimmed,
                page = page.coerceAtLeast(1),
                firstAirDateYear = firstAirDateYear,
            )
            TmdbPagedResult(
                page = response.page,
                totalPages = response.totalPages.coerceAtLeast(response.page),
                items = response.results.map { it.copy(mediaType = "tv") },
            )
        }
    }

    suspend fun discoverMoviesFilteredPage(
        genreId: Int? = null,
        languageCode: String? = null,
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        includeAdult: Boolean = false,
    ): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverMovies(
            apiKey = apiKey,
            genreId = genreId,
            language = languageCode,
            sortBy = sortBy,
            primaryReleaseYear = year,
            voteCountGte = if (sortBy.startsWith("vote_average")) 25 else null,
            includeAdult = includeAdult,
            page = page.coerceAtLeast(1),
        )
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "movie") },
        )
    }

    suspend fun discoverTvFilteredPage(
        genreId: Int? = null,
        languageCode: String? = null,
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
    ): Result<TmdbPagedResult> = runSafe {
        val response = service.discoverTv(
            apiKey = apiKey,
            genreId = genreId,
            language = languageCode,
            sortBy = sortBy,
            firstAirDateYear = year,
            voteCountGte = if (sortBy.startsWith("vote_average")) 20 else null,
            page = page.coerceAtLeast(1),
        )
        TmdbPagedResult(
            page = response.page,
            totalPages = response.totalPages.coerceAtLeast(response.page),
            items = response.results.map { it.copy(mediaType = "tv") },
        )
    }

    suspend fun fetchMovieDetails(movieId: Long): Result<TmdbMovieDetailDto> = runSafe {
        service.getMovieDetails(movieId, apiKey)
    }

    suspend fun fetchTvDetails(tvId: Long): Result<TmdbTvDetailDto> = runSafe {
        service.getTvDetails(tvId, apiKey)
    }

    suspend fun fetchSeasonDetails(tvId: Long, seasonNumber: Int): Result<TmdbSeasonDetailDto> = runSafe {
        service.getTvSeasonDetails(tvId, seasonNumber, apiKey)
    }

    suspend fun fetchAllGenres(): Result<List<TmdbGenreDto>> = runSafe {
        val m = service.getMovieGenres(apiKey).genres
        val t = service.getTvGenres(apiKey).genres
        (m + t).distinctBy { it.id }
    }

    suspend fun fetchTodayReleasedMovies(today: LocalDate = LocalDate.now()): Result<List<TmdbMediaDto>> = runSafe {
        val todayStr = today.toString()
        val resp = service.discoverMovies(
            apiKey = apiKey,
            sortBy = "popularity.desc",
            primaryReleaseDateGte = todayStr,
            primaryReleaseDateLte = todayStr,
            page = 1,
        )
        resp.results
            .map { it.copy(mediaType = "movie") }
            .filter { ReleaseEligibilityGate.isReleased(it.releaseDate, today) }
    }

    suspend fun fetchTodayReleasedTv(today: LocalDate = LocalDate.now()): Result<List<TmdbMediaDto>> = runSafe {
        val todayStr = today.toString()
        val resp = service.discoverTv(
            apiKey = apiKey,
            sortBy = "popularity.desc",
            airDateGte = todayStr,
            airDateLte = todayStr,
            page = 1,
        )
        resp.results
            .map { it.copy(mediaType = "tv") }
            .filter { ReleaseEligibilityGate.isReleased(it.firstAirDate, today) }
    }

    private suspend fun <T> runSafe(block: suspend () -> T): Result<T> {
        if (!isConfigured()) {
            android.util.Log.e("TmdbRepository", "TMDB_API_KEY is blank or unconfigured at runtime.")
            return Result.failure(IllegalStateException("TMDB_API_KEY not configured in AI Studio Secrets."))
        }
        return try {
            Result.success(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
