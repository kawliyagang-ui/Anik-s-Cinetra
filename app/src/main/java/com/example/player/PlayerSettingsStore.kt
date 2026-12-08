package com.example.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cinetraPlayerSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinetra_player_settings")

class PlayerSettingsStore(private val context: Context) {

    private object Keys {
        val ENGINE = stringPreferencesKey("player_engine")
        val DECODER = stringPreferencesKey("player_decoder")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val LONG_PRESS_SPEED = floatPreferencesKey("long_press_speed")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val AUTO_FULLSCREEN = booleanPreferencesKey("auto_fullscreen")
        val ORIENTATION = stringPreferencesKey("orientation_pref")
        val SUB_SIZE_SP = floatPreferencesKey("sub_size_sp")
        val SUB_COLOR_ARGB = longPreferencesKey("sub_color_argb")
        val SUB_BOTTOM_FRACTION = floatPreferencesKey("sub_bottom_fraction")
        val AUTO_DETECT_SUBS = booleanPreferencesKey("auto_detect_subs")
        val PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val AUDIO_BOOST_PERCENT = intPreferencesKey("audio_boost_percent")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
    }

    val settings: Flow<PlayerSettingsState> = context.cinetraPlayerSettingsDataStore.data.map { prefs ->
        PlayerSettingsState(
            enginePreference = runCatching {
                PlaybackEnginePreference.valueOf(prefs[Keys.ENGINE] ?: PlaybackEnginePreference.AUTO.name)
            }.getOrDefault(PlaybackEnginePreference.AUTO),
            decoderPreference = runCatching {
                DecoderPreference.valueOf(prefs[Keys.DECODER] ?: DecoderPreference.AUTOMATIC.name)
            }.getOrDefault(DecoderPreference.AUTOMATIC),
            defaultPlaybackSpeed = (prefs[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.25f, 2.0f),
            longPressSpeed = (prefs[Keys.LONG_PRESS_SPEED] ?: 2.0f).coerceIn(1.5f, 3.0f),
            resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
            autoFullscreen = prefs[Keys.AUTO_FULLSCREEN] ?: true,
            orientationPreference = runCatching {
                ScreenOrientationPref.valueOf(prefs[Keys.ORIENTATION] ?: ScreenOrientationPref.AUTO_SENSOR.name)
            }.getOrDefault(ScreenOrientationPref.AUTO_SENSOR),
            subtitleSizeSp = (prefs[Keys.SUB_SIZE_SP] ?: 18f).coerceIn(12f, 32f),
            subtitleColorArgb = prefs[Keys.SUB_COLOR_ARGB] ?: 0xFFFFFFFFL,
            subtitleBottomFraction = (prefs[Keys.SUB_BOTTOM_FRACTION] ?: 0.08f).coerceIn(0.02f, 0.30f),
            autoDetectSubtitles = prefs[Keys.AUTO_DETECT_SUBS] ?: true,
            preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANG] ?: "eng",
            safeAudioBoostPercent = (prefs[Keys.AUDIO_BOOST_PERCENT] ?: 0).coerceIn(0, 50),
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
        )
    }

    suspend fun updateAutoplayNext(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun updateEngine(engine: PlaybackEnginePreference) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.ENGINE] = engine.name }
    }

    suspend fun updateDecoder(decoder: DecoderPreference) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DECODER] = decoder.name }
    }

    suspend fun updateDefaultSpeed(speed: Float) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 2.0f) }
    }

    suspend fun updateLongPressSpeed(speed: Float) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.LONG_PRESS_SPEED] = speed.coerceIn(1.5f, 3.0f) }
    }

    suspend fun updateResumePlayback(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.RESUME_PLAYBACK] = enabled }
    }

    suspend fun updateAutoFullscreen(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTO_FULLSCREEN] = enabled }
    }

    suspend fun updateOrientation(pref: ScreenOrientationPref) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.ORIENTATION] = pref.name }
    }

    suspend fun updateSubtitleStyle(sizeSp: Float, colorArgb: Long, bottomFraction: Float) {
        context.cinetraPlayerSettingsDataStore.edit {
            it[Keys.SUB_SIZE_SP] = sizeSp.coerceIn(12f, 32f)
            it[Keys.SUB_COLOR_ARGB] = colorArgb
            it[Keys.SUB_BOTTOM_FRACTION] = bottomFraction.coerceIn(0.02f, 0.30f)
        }
    }

    suspend fun updateAutoDetectSubtitles(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTO_DETECT_SUBS] = enabled }
    }

    suspend fun updatePreferredAudioLanguage(lang: String) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.PREFERRED_AUDIO_LANG] = lang.trim().lowercase().take(12) }
    }

    suspend fun updateSafeAudioBoost(percent: Int) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUDIO_BOOST_PERCENT] = percent.coerceIn(0, 50) }
    }
}
