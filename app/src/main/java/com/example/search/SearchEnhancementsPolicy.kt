package com.example.search

/**
 * Pure route identifiers for the 6-tab Cinetra bottom navigation bar.
 * Keeps routing assertions unit-testable without Compose/Android dependencies.
 */
enum class AppNavRoute(
    val routeKey: String,
    val label: String,
    val testTag: String,
    val supportsBadge: Boolean = false,
) {
    HOME(routeKey = "home", label = "Home", testTag = "nav_home"),
    MOVIES(routeKey = "movies", label = "Movies", testTag = "nav_movies"),
    TV(routeKey = "tv", label = "TV", testTag = "nav_tv"),
    SEARCH(routeKey = "search", label = "Search", testTag = "nav_search"),
    DOWNLOADS(routeKey = "downloads", label = "Downloads", testTag = "nav_downloads", supportsBadge = true),
    SETTINGS(routeKey = "settings", label = "Settings", testTag = "nav_settings"),
}

/**
 * Pure routing table for the bottom navigation bar.
 * Every tab resolves unambiguously to its own destination and clears overlay screens.
 */
object MainTabRoutingPolicy {
    val orderedTabs: List<AppNavRoute> = listOf(
        AppNavRoute.HOME,
        AppNavRoute.MOVIES,
        AppNavRoute.TV,
        AppNavRoute.SEARCH,
        AppNavRoute.DOWNLOADS,
        AppNavRoute.SETTINGS,
    )

    fun resolveRouteForTap(tab: AppNavRoute): AppNavRoute = tab

    fun shouldShowDownloadsBadge(route: AppNavRoute, badgeCount: Int): Boolean =
        route.supportsBadge && badgeCount > 0

    fun backTargetFrom(route: AppNavRoute): AppNavRoute = AppNavRoute.HOME
}

/**
 * Quick tag chips shown directly inside the D-style "Big Rounded + Tags" search card.
 * Each tag maps directly to a [PopularSearchChip] executed via [MainViewModel.searchByQuickChip]
 * or a direct query if [chip] is null.
 */
data class SearchQuickTag(
    val id: String,
    val label: String,
    val chip: PopularSearchChip,
    val testTag: String,
) {
    val effectiveQueryLabel: String
        get() = chip.label
}

object SearchQuickTagsPolicy {
    const val TRENDING_CHIP_ID = "trending_all"
    const val SEARCH_PLACEHOLDER = "Ki dekhba ajke?"

    val DEFAULT_TAGS: List<SearchQuickTag> = listOf(
        SearchQuickTag(
            id = "tag_trending",
            label = "Trending",
            chip = PopularSearchChip(
                id = TRENDING_CHIP_ID,
                label = "Trending",
                fallbackQuery = "Trending",
            ),
            testTag = "search_d_tag_trending",
        ),
        SearchQuickTag(
            id = "tag_bangla",
            label = "Bangla",
            chip = PopularSearchChip(
                id = "lang_bangla",
                label = "Bangla",
                languageCode = "bn",
            ),
            testTag = "search_d_tag_bangla",
        ),
        SearchQuickTag(
            id = "tag_anime",
            label = "Anime",
            chip = PopularSearchChip(
                id = "genre_anime",
                label = "Anime",
                genreId = 16,
            ),
            testTag = "search_d_tag_anime",
        ),
        SearchQuickTag(
            id = "tag_action",
            label = "Action",
            chip = PopularSearchChip(
                id = "genre_action",
                label = "Action",
                genreId = 28,
            ),
            testTag = "search_d_tag_action",
        ),
        SearchQuickTag(
            id = "tag_thriller",
            label = "Thriller",
            chip = PopularSearchChip(
                id = "genre_thriller",
                label = "Thriller",
                genreId = 53,
            ),
            testTag = "search_d_tag_thriller",
        ),
        SearchQuickTag(
            id = "tag_horror",
            label = "Horror",
            chip = PopularSearchChip(
                id = "genre_horror",
                label = "Horror",
                genreId = 27,
            ),
            testTag = "search_d_tag_horror",
        ),
        SearchQuickTag(
            id = "tag_romance",
            label = "Romance",
            chip = PopularSearchChip(
                id = "genre_romance",
                label = "Romance",
                genreId = 10749,
            ),
            testTag = "search_d_tag_romance",
        ),
        SearchQuickTag(
            id = "tag_comedy",
            label = "Comedy",
            chip = PopularSearchChip(
                id = "genre_comedy",
                label = "Comedy",
                genreId = 35,
            ),
            testTag = "search_d_tag_comedy",
        ),
    )

    fun isTrendingChip(chip: PopularSearchChip?): Boolean =
        chip?.id == TRENDING_CHIP_ID

    fun resolveTagById(id: String): SearchQuickTag? =
        DEFAULT_TAGS.firstOrNull { it.id == id }
}

/**
 * Pure voice-search policy covering Bengali-first (`bn-BD`) locale selection with
 * automatic English (`en-US`) fallback, spoken result sanitization, and bilingual messages.
 *
 * Numeric error codes mirror `android.speech.SpeechRecognizer.ERROR_*` constants so
 * unit tests run on the standard JVM without Robolectric.
 */
object VoiceSearchPolicy {
    const val LOCALE_BANGLA = "bn-BD"
    const val LOCALE_ENGLISH = "en-US"

    // SpeechRecognizer.ERROR_* values
    const val ERROR_NETWORK_TIMEOUT = 1
    const val ERROR_NETWORK = 2
    const val ERROR_AUDIO = 3
    const val ERROR_SERVER = 4
    const val ERROR_CLIENT = 5
    const val ERROR_SPEECH_TIMEOUT = 6
    const val ERROR_NO_MATCH = 7
    const val ERROR_RECOGNIZER_BUSY = 8
    const val ERROR_INSUFFICIENT_PERMISSIONS = 9
    const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
    const val ERROR_LANGUAGE_UNAVAILABLE = 13

    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

    const val MESSAGE_PERMISSION_DENIED =
        "মাইক পারমিশন দেওয়া হয়নি / Microphone permission denied. Allow mic access to use voice search."
    const val MESSAGE_UNAVAILABLE =
        "ভয়েস সার্চ পাওয়া যায়নি / Voice search is unavailable on this device."
    const val MESSAGE_LISTENING_BN = "শুনছি... / Listening (বাংলা / EN)"
    const val MESSAGE_LISTENING_EN = "Listening in English..."

    fun resolveInitialLocale(preferBangla: Boolean = true): String =
        if (preferBangla) LOCALE_BANGLA else LOCALE_ENGLISH

    /**
     * Falls back from `bn-BD` to `en-US` when Bengali speech recognition is unsupported
     * or unavailable on the device. Returns `null` when no fallback should be retried
     * (prevents infinite retry loops).
     */
    fun resolveFallbackLocale(failedLocale: String, errorCode: Int): String? {
        if (failedLocale != LOCALE_BANGLA) return null
        return when (errorCode) {
            ERROR_LANGUAGE_NOT_SUPPORTED,
            ERROR_LANGUAGE_UNAVAILABLE,
            -> LOCALE_ENGLISH
            else -> null
        }
    }

    /**
     * Picks the best non-blank transcription candidate, trimmed with collapsed whitespace.
     */
    fun extractBestSpokenQuery(matches: List<String>?): String? {
        if (matches.isNullOrEmpty()) return null
        return matches
            .asSequence()
            .map { it.trim().replace(MULTI_WHITESPACE_REGEX, " ") }
            .firstOrNull { it.isNotBlank() }
    }

    fun userMessageForError(errorCode: Int): String = when (errorCode) {
        ERROR_INSUFFICIENT_PERMISSIONS -> MESSAGE_PERMISSION_DENIED
        ERROR_NO_MATCH,
        ERROR_SPEECH_TIMEOUT,
        -> "কিছু শোনা যায়নি, আবার চেষ্টা করুন / Didn't catch that. Please try again."
        ERROR_NETWORK,
        ERROR_NETWORK_TIMEOUT,
        -> "ইন্টারনেট নেই / Network error during voice search. Try again."
        ERROR_AUDIO -> "মাইক থেকে অডিও পাওয়া যায়নি / Audio recording error. Please try again."
        ERROR_RECOGNIZER_BUSY -> "ভয়েস সার্চ ব্যস্ত আছে / Voice search is busy. Try again in a moment."
        ERROR_LANGUAGE_NOT_SUPPORTED,
        ERROR_LANGUAGE_UNAVAILABLE,
        -> "বাংলা ভয়েস প্যাক নেই / Voice language unavailable on this device."
        else -> "ভয়েস সার্চ কাজ করছে না / Voice search failed. Please try again."
    }
}
