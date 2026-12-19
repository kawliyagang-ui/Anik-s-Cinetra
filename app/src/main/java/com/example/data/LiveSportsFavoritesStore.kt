package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object LiveSportsFavoritesLogic {
    fun toggle(current: Set<String>, channelId: String): Set<String> {
        val id = channelId.trim()
        if (id.isEmpty()) return current
        return if (id in current) current - id else current + id
    }
}

class LiveSportsFavoritesStore(context: Context) {
    private val prefs: SharedPreferences? = runCatching {
        context.applicationContext.getSharedPreferences("cinetra_live_sports_favs", Context.MODE_PRIVATE)
    }.getOrNull()

    private val _favorites = MutableStateFlow(loadFavorites())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private fun loadFavorites(): Set<String> = runCatching {
        prefs?.getStringSet("fav_ids", emptySet())?.toSet().orEmpty()
    }.getOrDefault(emptySet())

    fun toggleFavorite(channelId: String) {
        val updated = LiveSportsFavoritesLogic.toggle(_favorites.value, channelId)
        runCatching {
            prefs?.edit()?.putStringSet("fav_ids", updated)?.apply()
        }
        _favorites.value = updated
    }

    fun isFavorite(channelId: String): Boolean = _favorites.value.contains(channelId)
}
