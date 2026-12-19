package com.cinetra.admin.viewmodel

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminTmdbSearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val results: List<TmdbMediaDto> = emptyList(),
    val error: String? = null,
    val hasSearched: Boolean = false,
    val importingTmdbId: Long? = null,
) {
    val trimmedQuery: String get() = query.trim()
    val showMinLengthHint: Boolean get() = trimmedQuery.isNotEmpty() && trimmedQuery.length < AdminTmdbSearchLogic.MIN_QUERY_LENGTH
}

object AdminTmdbSearchLogic {
    const val DEBOUNCE_MS = 400L
    const val MIN_QUERY_LENGTH = 2

    /**
     * Trims leading/trailing whitespace while preserving English, Bengali, or any other script as typed.
     */
    fun normalizeQuery(raw: String): String = raw.trim()

    fun shouldSearch(raw: String): Boolean = normalizeQuery(raw).length >= MIN_QUERY_LENGTH

    fun releaseYear(date: String?): String =
        date?.trim()
            ?.take(4)
            ?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            .orEmpty()

    fun normalizeTitle(title: String?): String =
        title?.trim()
            ?.replace(WHITESPACE_REGEX, " ")
            ?.lowercase()
            .orEmpty()

    fun isMovieAlreadyAdded(result: TmdbMediaDto, existingMovies: List<Movie>): Boolean {
        if (result.id > 0L && existingMovies.any { it.tmdbId == result.id }) {
            return true
        }
        val candidateTitle = normalizeTitle(result.displayTitle)
        if (candidateTitle.isEmpty()) return false
        val candidateYear = releaseYear(result.releaseDate ?: result.displayDate)
        return existingMovies.any { existing ->
            existing.tmdbId == null &&
                normalizeTitle(existing.title) == candidateTitle &&
                yearsCompatible(releaseYear(existing.releaseDate), candidateYear)
        }
    }

    fun isTvAlreadyAdded(result: TmdbMediaDto, existingSeries: List<TvSeries>): Boolean {
        if (result.id > 0L && existingSeries.any { it.tmdbId == result.id }) {
            return true
        }
        val candidateTitle = normalizeTitle(result.displayTitle)
        if (candidateTitle.isEmpty()) return false
        val candidateYear = releaseYear(result.firstAirDate ?: result.displayDate)
        return existingSeries.any { existing ->
            existing.tmdbId == null &&
                normalizeTitle(existing.title) == candidateTitle &&
                yearsCompatible(releaseYear(existing.firstAirDate), candidateYear)
        }
    }

    private fun yearsCompatible(existingYear: String, candidateYear: String): Boolean =
        existingYear.isEmpty() || candidateYear.isEmpty() || existingYear == candidateYear

    private val WHITESPACE_REGEX = Regex("\\s+")
}

class AdminTmdbSearchController(
    private val scope: CoroutineScope,
    private val searchCall: suspend (String) -> Result<List<TmdbMediaDto>>,
    private val debounceMs: Long = AdminTmdbSearchLogic.DEBOUNCE_MS,
) {
    private val _state = MutableStateFlow(AdminTmdbSearchUiState())
    val state: StateFlow<AdminTmdbSearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var requestGeneration = 0L

    fun onQueryChange(newQuery: String) {
        searchJob?.cancel()
        val generation = ++requestGeneration
        val trimmed = AdminTmdbSearchLogic.normalizeQuery(newQuery)

        if (!AdminTmdbSearchLogic.shouldSearch(newQuery)) {
            _state.update {
                it.copy(
                    query = newQuery,
                    isLoading = false,
                    results = emptyList(),
                    error = null,
                    hasSearched = false,
                )
            }
            return
        }

        _state.update {
            it.copy(
                query = newQuery,
                error = null,
            )
        }

        searchJob = scope.launch {
            delay(debounceMs)
            executeSearch(trimmed, generation)
        }
    }

    fun retry() {
        val currentQuery = _state.value.query
        if (!AdminTmdbSearchLogic.shouldSearch(currentQuery)) return
        searchJob?.cancel()
        val generation = ++requestGeneration
        val trimmed = AdminTmdbSearchLogic.normalizeQuery(currentQuery)
        searchJob = scope.launch {
            executeSearch(trimmed, generation)
        }
    }

    fun clear() {
        searchJob?.cancel()
        requestGeneration++
        _state.update { current ->
            AdminTmdbSearchUiState(importingTmdbId = current.importingTmdbId)
        }
    }

    fun setImporting(tmdbId: Long?) {
        _state.update { it.copy(importingTmdbId = tmdbId) }
    }

    private suspend fun executeSearch(trimmedQuery: String, generation: Long) {
        if (generation != requestGeneration) return
        _state.update { it.copy(isLoading = true, error = null) }
        val result = try {
            kotlinx.coroutines.withTimeout(15_000L) {
                searchCall(trimmedQuery)
            }
        } catch (te: kotlinx.coroutines.TimeoutCancellationException) {
            Result.failure(IllegalStateException("TMDB search timed out after 15s. Please tap Retry.", te))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
        if (generation != requestGeneration) return

        result.fold(
            onSuccess = { items ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        results = items,
                        error = null,
                        hasSearched = true,
                    )
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        results = emptyList(),
                        error = err.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Unable to search TMDB. Check your connection and retry.",
                        hasSearched = true,
                    )
                }
            },
        )
    }
}
