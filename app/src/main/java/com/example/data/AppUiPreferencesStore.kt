package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.model.PosterSizePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.appUiPrefsDataStore by preferencesDataStore(name = "cinetra_app_ui_prefs")

enum class DetailsSectionKey(val key: String, val label: String) {
    OVERVIEW("overview", "Overview"),
    ACTIONS("actions", "Watch, Download & Save Actions"),
    CONTENT("content", "Servers / Seasons & Episodes"),
    REVIEWS("reviews", "Ratings & Reviews"),
    SIMILAR("similar", "Similar & Recommended");

    companion object {
        val CANONICAL_ORDER: List<String> = entries.map { it.key }
        fun displayNameFor(key: String): String =
            entries.firstOrNull { it.key == key }?.label ?: key
    }
}

enum class TvDefaultTab(val label: String) {
    OVERVIEW("Overview"),
    EPISODES("Episodes"),
}

enum class DownloadLocationMode(val key: String, val label: String, val subtitle: String) {
    APP_EXTERNAL_DOWNLOADS(
        key = "external_downloads",
        label = "App External Downloads",
        subtitle = "Android/data/.../Downloads/Cinetra",
    ),
    APP_INTERNAL_PRIVATE(
        key = "internal_private",
        label = "App Private Storage",
        subtitle = "Internal app storage (private to Cinetra)",
    );

    companion object {
        fun fromKey(key: String?): DownloadLocationMode =
            entries.firstOrNull { it.key == key || it.name == key } ?: APP_EXTERNAL_DOWNLOADS
    }
}

enum class ConnectionsPerFileOption(val key: String, val label: String, val maxPerHost: Int) {
    AUTO("auto", "Auto (8–16)", 12),
    EIGHT("8", "8", 8),
    TWELVE("12", "12", 12),
    SIXTEEN("16", "16", 16);

    companion object {
        fun fromKey(key: String?): ConnectionsPerFileOption =
            entries.firstOrNull { it.key == key || it.name == key } ?: AUTO
    }
}

data class DetailsLayoutPreferences(
    val sectionOrder: List<String> = DetailsSectionKey.CANONICAL_ORDER,
    val hiddenSections: Set<String> = emptySet(),
    val defaultTvFirstTab: TvDefaultTab = TvDefaultTab.OVERVIEW,
    val posterSize: PosterSizePreference = PosterSizePreference.MEDIUM,
) {
    fun orderedVisibleKeys(): List<String> =
        normalizeOrder(sectionOrder).filter { it !in hiddenSections }

    fun normalizedOrder(): List<String> = normalizeOrder(sectionOrder)

    companion object {
        fun normalizeOrder(raw: List<String>): List<String> {
            val canonical = DetailsSectionKey.CANONICAL_ORDER
            val result = raw.filter { it in canonical }.distinct().toMutableList()
            canonical.forEach { if (it !in result) result.add(it) }
            return result
        }
    }
}

data class AppUiPreferencesState(
    val detailsLayout: DetailsLayoutPreferences = DetailsLayoutPreferences(),
    val compactChipsEnabled: Boolean = false,
    val tapSoundEnabled: Boolean = true,
    val appTourCompleted: Boolean = false,
    val appTourSeenV187: Boolean = false,
    val playerTourSeenV187: Boolean = false,
    val downloadWithScreenOff: Boolean = true,
    val connectionsPerFile: ConnectionsPerFileOption = ConnectionsPerFileOption.AUTO,
    val downloadLocationMode: DownloadLocationMode = DownloadLocationMode.APP_EXTERNAL_DOWNLOADS,
)

class AppUiPreferencesStore(private val context: Context) {

    private val downloadBootstrapPrefs by lazy {
        context.applicationContext.getSharedPreferences(DOWNLOAD_BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
    }

    val stateFlow: Flow<AppUiPreferencesState> = context.appUiPrefsDataStore.data.map { prefs ->
        val order = decodeList(prefs[KEY_DETAILS_ORDER_JSON])
        val hidden = decodeList(prefs[KEY_DETAILS_HIDDEN_JSON]).toSet()
        val tvTab = runCatching {
            TvDefaultTab.valueOf(prefs[KEY_DETAILS_TV_FIRST_TAB] ?: TvDefaultTab.OVERVIEW.name)
        }.getOrDefault(TvDefaultTab.OVERVIEW)
        val posterSize = runCatching {
            PosterSizePreference.valueOf(prefs[KEY_DETAILS_POSTER_SIZE] ?: PosterSizePreference.MEDIUM.name)
        }.getOrDefault(PosterSizePreference.MEDIUM)

        AppUiPreferencesState(
            detailsLayout = DetailsLayoutPreferences(
                sectionOrder = DetailsLayoutPreferences.normalizeOrder(order),
                hiddenSections = hidden,
                defaultTvFirstTab = tvTab,
                posterSize = posterSize,
            ),
            compactChipsEnabled = prefs[KEY_COMPACT_CHIPS] ?: false,
            tapSoundEnabled = prefs[KEY_TAP_SOUND_ENABLED] ?: true,
            appTourCompleted = prefs[KEY_APP_TOUR_COMPLETED] ?: false,
            appTourSeenV187 = prefs[KEY_APP_TOUR_SEEN_V187] ?: false,
            playerTourSeenV187 = prefs[KEY_PLAYER_TOUR_SEEN_V187] ?: false,
            downloadWithScreenOff = prefs[KEY_DL_SCREEN_OFF] ?: true,
            connectionsPerFile = ConnectionsPerFileOption.fromKey(prefs[KEY_DL_CONNECTIONS]),
            downloadLocationMode = DownloadLocationMode.fromKey(prefs[KEY_DL_LOCATION]),
        )
    }

    suspend fun getSnapshot(): AppUiPreferencesState = stateFlow.first()

    fun getConnectionsOptionSync(): ConnectionsPerFileOption =
        ConnectionsPerFileOption.fromKey(downloadBootstrapPrefs.getString(PREF_DL_CONNECTIONS, null))

    fun getDownloadLocationModeSync(): DownloadLocationMode =
        DownloadLocationMode.fromKey(downloadBootstrapPrefs.getString(PREF_DL_LOCATION, null))

    fun isDownloadWithScreenOffSync(): Boolean =
        downloadBootstrapPrefs.getBoolean(PREF_DL_SCREEN_OFF, true)

    fun isTapSoundEnabledSync(): Boolean =
        downloadBootstrapPrefs.getBoolean(PREF_TAP_SOUND_ENABLED, true)

    suspend fun setCompactChipsEnabled(enabled: Boolean) {
        context.appUiPrefsDataStore.edit { it[KEY_COMPACT_CHIPS] = enabled }
    }

    suspend fun setTapSoundEnabled(enabled: Boolean) {
        downloadBootstrapPrefs.edit().putBoolean(PREF_TAP_SOUND_ENABLED, enabled).apply()
        context.appUiPrefsDataStore.edit { it[KEY_TAP_SOUND_ENABLED] = enabled }
    }

    suspend fun setAppTourCompleted(completed: Boolean) {
        context.appUiPrefsDataStore.edit { it[KEY_APP_TOUR_COMPLETED] = completed }
    }

    suspend fun setAppTourSeenV187(seen: Boolean) {
        context.appUiPrefsDataStore.edit { it[KEY_APP_TOUR_SEEN_V187] = seen }
    }

    suspend fun setPlayerTourSeenV187(seen: Boolean) {
        context.appUiPrefsDataStore.edit { it[KEY_PLAYER_TOUR_SEEN_V187] = seen }
    }

    suspend fun saveDetailsSectionOrder(order: List<String>) {
        context.appUiPrefsDataStore.edit {
            it[KEY_DETAILS_ORDER_JSON] = encodeList(DetailsLayoutPreferences.normalizeOrder(order))
        }
    }

    suspend fun setDetailsSectionVisibility(sectionKey: String, visible: Boolean) {
        context.appUiPrefsDataStore.edit { prefs ->
            val hidden = decodeList(prefs[KEY_DETAILS_HIDDEN_JSON]).toMutableSet()
            if (visible) hidden.remove(sectionKey) else hidden.add(sectionKey)
            prefs[KEY_DETAILS_HIDDEN_JSON] = encodeList(hidden.toList())
        }
    }

    suspend fun setDetailsTvFirstTab(tab: TvDefaultTab) {
        context.appUiPrefsDataStore.edit { it[KEY_DETAILS_TV_FIRST_TAB] = tab.name }
    }

    suspend fun setDetailsPosterSize(size: PosterSizePreference) {
        context.appUiPrefsDataStore.edit { it[KEY_DETAILS_POSTER_SIZE] = size.name }
    }

    suspend fun resetDetailsLayout() {
        context.appUiPrefsDataStore.edit {
            it[KEY_DETAILS_ORDER_JSON] = encodeList(DetailsSectionKey.CANONICAL_ORDER)
            it[KEY_DETAILS_HIDDEN_JSON] = encodeList(emptyList())
            it[KEY_DETAILS_TV_FIRST_TAB] = TvDefaultTab.OVERVIEW.name
            it[KEY_DETAILS_POSTER_SIZE] = PosterSizePreference.MEDIUM.name
        }
    }

    suspend fun setDownloadWithScreenOff(enabled: Boolean) {
        downloadBootstrapPrefs.edit().putBoolean(PREF_DL_SCREEN_OFF, enabled).apply()
        context.appUiPrefsDataStore.edit { it[KEY_DL_SCREEN_OFF] = enabled }
    }

    suspend fun setConnectionsPerFile(option: ConnectionsPerFileOption) {
        downloadBootstrapPrefs.edit().putString(PREF_DL_CONNECTIONS, option.key).apply()
        context.appUiPrefsDataStore.edit { it[KEY_DL_CONNECTIONS] = option.key }
    }

    suspend fun setDownloadLocationMode(mode: DownloadLocationMode) {
        downloadBootstrapPrefs.edit().putString(PREF_DL_LOCATION, mode.key).apply()
        context.appUiPrefsDataStore.edit { it[KEY_DL_LOCATION] = mode.key }
    }

    private fun encodeList(items: List<String>): String = JSONArray(items).toString()

    private fun decodeList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val DOWNLOAD_BOOTSTRAP_PREFS = "cinetra_dl_prefs_sync"
        const val PREF_DL_SCREEN_OFF = "dl_screen_off"
        const val PREF_DL_CONNECTIONS = "dl_connections"
        const val PREF_DL_LOCATION = "dl_location"
        const val PREF_TAP_SOUND_ENABLED = "tap_sound_enabled"

        val KEY_DETAILS_ORDER_JSON = stringPreferencesKey("details_section_order_json")
        val KEY_DETAILS_HIDDEN_JSON = stringPreferencesKey("details_hidden_sections_json")
        val KEY_DETAILS_TV_FIRST_TAB = stringPreferencesKey("details_tv_first_tab")
        val KEY_DETAILS_POSTER_SIZE = stringPreferencesKey("details_poster_size")
        val KEY_COMPACT_CHIPS = booleanPreferencesKey("compact_chips_enabled")
        val KEY_TAP_SOUND_ENABLED = booleanPreferencesKey("tap_sound_enabled")
        val KEY_APP_TOUR_COMPLETED = booleanPreferencesKey("app_tour_completed")
        val KEY_APP_TOUR_SEEN_V187 = booleanPreferencesKey("app_tour_seen_v187")
        val KEY_PLAYER_TOUR_SEEN_V187 = booleanPreferencesKey("player_tour_seen_v187")
        val KEY_DL_SCREEN_OFF = booleanPreferencesKey("dl_with_screen_off")
        val KEY_DL_CONNECTIONS = stringPreferencesKey("dl_connections_per_file")
        val KEY_DL_LOCATION = stringPreferencesKey("dl_location_mode")
    }
}
