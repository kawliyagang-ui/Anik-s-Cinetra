package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.HomeSectionConfig
import com.cinetra.shared.model.PosterSizePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.homeLayoutDataStore by preferencesDataStore(name = "cinetra_home_layout")

data class HomeLayoutPreferences(
    val sectionOrder: List<String> = AppSettings.CANONICAL_SECTION_ORDER,
    val hiddenSections: Set<String> = emptySet(),
    val posterSize: PosterSizePreference = PosterSizePreference.MEDIUM,
    val updatedAtMs: Long = 0L,
) {
    fun orderedConfigs(): List<HomeSectionConfig> {
        val normalized = normalizeOrder(sectionOrder)
        return normalized.map { key ->
            HomeSectionConfig(
                key = key,
                displayName = HomeSectionConfig.DEFAULT_SECTION_NAMES[key] ?: key,
                visible = key !in hiddenSections,
            )
        }
    }

    companion object {
        val CATALOG_CONTENT_SECTION_KEYS: Set<String> = setOf(
            "latest",
            "popular_movies_series",
            "ott_trending",
            "top_10_movies",
            "top_10_series",
            "browse_language",
            "upcoming",
        )

        fun hasVisibleCatalogSections(hiddenSections: Set<String>): Boolean =
            CATALOG_CONTENT_SECTION_KEYS.any { it !in hiddenSections }

        fun normalizeOrder(raw: List<String>): List<String> {
            val canonical = AppSettings.CANONICAL_SECTION_ORDER
            val result = raw.filter { it in canonical }.distinct().toMutableList()
            canonical.forEach { key ->
                if (!result.contains(key)) result.add(key)
            }
            return result
        }
    }
}

class HomeLayoutPreferencesStore(private val context: Context) {

    val layoutFlow: Flow<HomeLayoutPreferences> = context.homeLayoutDataStore.data.map { prefs ->
        val rawOrder = decodeStringList(prefs[KEY_SECTION_ORDER_JSON])
        val hidden = decodeStringList(prefs[KEY_HIDDEN_SECTIONS_JSON]).toSet()
        val sizeName = prefs[KEY_POSTER_SIZE] ?: PosterSizePreference.MEDIUM.name
        val posterSize = runCatching { PosterSizePreference.valueOf(sizeName) }
            .getOrDefault(PosterSizePreference.MEDIUM)
        HomeLayoutPreferences(
            sectionOrder = HomeLayoutPreferences.normalizeOrder(rawOrder),
            hiddenSections = hidden,
            posterSize = posterSize,
            updatedAtMs = prefs[KEY_UPDATED_AT_MS] ?: 0L,
        )
    }

    suspend fun getSnapshot(): HomeLayoutPreferences = layoutFlow.first()

    suspend fun saveSectionOrder(order: List<String>) {
        val normalized = HomeLayoutPreferences.normalizeOrder(order)
        context.homeLayoutDataStore.edit { prefs ->
            prefs[KEY_SECTION_ORDER_JSON] = encodeStringList(normalized)
            prefs[KEY_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun setSectionVisibility(sectionKey: String, visible: Boolean) {
        context.homeLayoutDataStore.edit { prefs ->
            val hidden = decodeStringList(prefs[KEY_HIDDEN_SECTIONS_JSON]).toMutableSet()
            if (visible) hidden.remove(sectionKey) else hidden.add(sectionKey)
            prefs[KEY_HIDDEN_SECTIONS_JSON] = encodeStringList(hidden.toList())
            prefs[KEY_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun setPosterSize(size: PosterSizePreference) {
        context.homeLayoutDataStore.edit { prefs ->
            prefs[KEY_POSTER_SIZE] = size.name
            prefs[KEY_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun applyCloudSettings(
        order: List<String>,
        hiddenSections: Set<String>,
        posterSizeName: String,
        updatedAtMs: Long,
    ) {
        val posterSize = runCatching { PosterSizePreference.valueOf(posterSizeName) }
            .getOrDefault(PosterSizePreference.MEDIUM)
        context.homeLayoutDataStore.edit { prefs ->
            if (order.isNotEmpty()) {
                prefs[KEY_SECTION_ORDER_JSON] = encodeStringList(HomeLayoutPreferences.normalizeOrder(order))
            }
            prefs[KEY_HIDDEN_SECTIONS_JSON] = encodeStringList(hiddenSections.toList())
            prefs[KEY_POSTER_SIZE] = posterSize.name
            prefs[KEY_UPDATED_AT_MS] = updatedAtMs
        }
    }

    suspend fun resetToDefault() {
        context.homeLayoutDataStore.edit { prefs ->
            prefs[KEY_SECTION_ORDER_JSON] = encodeStringList(AppSettings.CANONICAL_SECTION_ORDER)
            prefs[KEY_HIDDEN_SECTIONS_JSON] = encodeStringList(emptyList())
            prefs[KEY_POSTER_SIZE] = PosterSizePreference.MEDIUM.name
            prefs[KEY_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun selfHealIfAllCatalogSectionsHiddenOnce(): Boolean {
        var healed = false
        context.homeLayoutDataStore.edit { prefs ->
            val alreadyHealed = prefs[KEY_LAYOUT_SELF_HEALED_V184] ?: false
            val hidden = decodeStringList(prefs[KEY_HIDDEN_SECTIONS_JSON]).toSet()
            if (!alreadyHealed && !HomeLayoutPreferences.hasVisibleCatalogSections(hidden)) {
                prefs[KEY_HIDDEN_SECTIONS_JSON] = encodeStringList(emptyList())
                prefs[KEY_UPDATED_AT_MS] = System.currentTimeMillis()
                healed = true
            }
            if (!alreadyHealed) {
                prefs[KEY_LAYOUT_SELF_HEALED_V184] = true
            }
        }
        return healed
    }

    private fun encodeStringList(list: List<String>): String = JSONArray(list).toString()

    private fun decodeStringList(json: String?): List<String> {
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
        val KEY_SECTION_ORDER_JSON = stringPreferencesKey("home_section_order_json")
        val KEY_HIDDEN_SECTIONS_JSON = stringPreferencesKey("home_hidden_sections_json")
        val KEY_POSTER_SIZE = stringPreferencesKey("home_poster_size")
        val KEY_UPDATED_AT_MS = longPreferencesKey("home_layout_updated_ms")
        val KEY_LAYOUT_SELF_HEALED_V184 = booleanPreferencesKey("home_layout_self_healed_v184")
    }
}
