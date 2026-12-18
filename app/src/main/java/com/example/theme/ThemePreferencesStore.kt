package com.example.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinetra.shared.theme.CinetraColorMath
import com.cinetra.shared.theme.CinetraThemeDefaults
import com.cinetra.shared.theme.CinetraThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cinetraThemeDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinetra_theme_prefs")

@Immutable
data class AppThemeState(
    val themeMode: CinetraThemeMode = CinetraThemeDefaults.DefaultMode,
    val accentColorArgb: Long = CinetraThemeDefaults.DefaultAccentArgb,
    val customHexInput: String = CinetraThemeDefaults.DefaultAccentHex,
    val isCustomAccent: Boolean = false,
) {
    val accentColor: Color
        get() = CinetraColorMath.colorFromArgbLong(accentColorArgb)

    val accentHex: String
        get() = CinetraColorMath.formatColorHex(accentColor)

    val activePresetName: String
        get() = CinetraThemeDefaults.Presets
            .firstOrNull {
                CinetraColorMath.argbLongFromColor(it.color) == (accentColorArgb or 0xFF000000L)
            }
            ?.name ?: "Custom ($accentHex)"
}

class ThemePreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val bootstrapPrefs: android.content.SharedPreferences? = null,
) {
    constructor(context: Context) : this(
        dataStore = context.applicationContext.cinetraThemeDataStore,
        bootstrapPrefs = context.applicationContext.getSharedPreferences(BOOTSTRAP_PREFS_NAME, Context.MODE_PRIVATE),
    )

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR_ARGB = longPreferencesKey("accent_color_argb")
        val CUSTOM_HEX_INPUT = stringPreferencesKey("custom_hex_input")
        val IS_CUSTOM_ACCENT = booleanPreferencesKey("is_custom_accent")
    }

    fun readInitialSync(): AppThemeState {
        val prefs = bootstrapPrefs ?: return AppThemeState()
        return runCatching {
            val mode = CinetraThemeMode.fromStorageKey(prefs.getString(KEY_MODE, null))
            val argb = prefs.getLong(KEY_ARGB, CinetraThemeDefaults.DefaultAccentArgb) or 0xFF000000L
            val hex = prefs.getString(KEY_HEX, null) ?: CinetraColorMath.formatColorHex(CinetraColorMath.colorFromArgbLong(argb))
            val isCustom = prefs.getBoolean(KEY_IS_CUSTOM, false)
            AppThemeState(
                themeMode = mode,
                accentColorArgb = argb,
                customHexInput = hex,
                isCustomAccent = isCustom,
            )
        }.getOrDefault(AppThemeState())
    }

    val themeState: Flow<AppThemeState> = dataStore.data.map { prefs ->
        val mode = CinetraThemeMode.fromStorageKey(prefs[Keys.THEME_MODE])
        val argb = (prefs[Keys.ACCENT_COLOR_ARGB] ?: CinetraThemeDefaults.DefaultAccentArgb) or 0xFF000000L
        val color = CinetraColorMath.colorFromArgbLong(argb)
        val hex = prefs[Keys.CUSTOM_HEX_INPUT] ?: CinetraColorMath.formatColorHex(color)
        val isCustom = prefs[Keys.IS_CUSTOM_ACCENT] ?: false
        AppThemeState(
            themeMode = mode,
            accentColorArgb = argb,
            customHexInput = hex,
            isCustomAccent = isCustom,
        )
    }

    suspend fun updateThemeMode(mode: CinetraThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
        bootstrapPrefs?.edit()?.putString(KEY_MODE, mode.storageKey)?.apply()
    }

    suspend fun updateAccentColor(color: Color, isCustom: Boolean) {
        val opaque = color.copy(alpha = 1f)
        val argb = CinetraColorMath.argbLongFromColor(opaque)
        val hex = CinetraColorMath.formatColorHex(opaque)
        dataStore.edit { prefs ->
            prefs[Keys.ACCENT_COLOR_ARGB] = argb
            prefs[Keys.CUSTOM_HEX_INPUT] = hex
            prefs[Keys.IS_CUSTOM_ACCENT] = isCustom
        }
        bootstrapPrefs?.edit()
            ?.putLong(KEY_ARGB, argb)
            ?.putString(KEY_HEX, hex)
            ?.putBoolean(KEY_IS_CUSTOM, isCustom)
            ?.apply()
    }

    suspend fun resetToDefault(): AppThemeState {
        val defaults = AppThemeState()
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = defaults.themeMode.storageKey
            prefs[Keys.ACCENT_COLOR_ARGB] = defaults.accentColorArgb
            prefs[Keys.CUSTOM_HEX_INPUT] = defaults.customHexInput
            prefs[Keys.IS_CUSTOM_ACCENT] = defaults.isCustomAccent
        }
        bootstrapPrefs?.edit()
            ?.putString(KEY_MODE, defaults.themeMode.storageKey)
            ?.putLong(KEY_ARGB, defaults.accentColorArgb)
            ?.putString(KEY_HEX, defaults.customHexInput)
            ?.putBoolean(KEY_IS_CUSTOM, defaults.isCustomAccent)
            ?.apply()
        return defaults
    }

    private companion object {
        const val BOOTSTRAP_PREFS_NAME = "cinetra_theme_bootstrap"
        const val KEY_MODE = "theme_mode"
        const val KEY_ARGB = "accent_color_argb"
        const val KEY_HEX = "custom_hex_input"
        const val KEY_IS_CUSTOM = "is_custom_accent"
    }
}
