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
        val DECODER = stringPreferencesKey("player_decoder")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val LONG_PRESS_SPEED = floatPreferencesKey("long_press_speed")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val AUTO_FULLSCREEN = booleanPreferencesKey("auto_fullscreen")
        val ORIENTATION = stringPreferencesKey("orientation_pref")
        val AUTO_DETECT_SUBS = booleanPreferencesKey("auto_detect_subs")
        val PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val AUDIO_BOOST_PERCENT = intPreferencesKey("audio_boost_percent")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val DEFAULT_SCALE_MODE = stringPreferencesKey("default_scale_mode")
        val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")

        // Full subtitle customization settings
        val SUB_SIZE_SP = floatPreferencesKey("sub_size_sp")
        val SUB_BOLD = booleanPreferencesKey("sub_bold")
        val SUB_FONT_FAMILY = stringPreferencesKey("sub_font_family")
        val SUB_COLOR_ARGB = longPreferencesKey("sub_color_argb")
        val SUB_TEXT_OPACITY = floatPreferencesKey("sub_text_opacity")
        val SUB_BG_ENABLED = booleanPreferencesKey("sub_bg_enabled")
        val SUB_BG_COLOR_ARGB = longPreferencesKey("sub_bg_color_argb")
        val SUB_BG_OPACITY = floatPreferencesKey("sub_bg_opacity")
        val SUB_OUTLINE_THICKNESS = floatPreferencesKey("sub_outline_thickness")
        val SUB_SHADOW_ENABLED = booleanPreferencesKey("sub_shadow_enabled")
        val SUB_SHADOW_STRENGTH = floatPreferencesKey("sub_shadow_strength")
        val SUB_VERTICAL_PLACEMENT = stringPreferencesKey("sub_vertical_placement")
        val SUB_BOTTOM_FRACTION = floatPreferencesKey("sub_bottom_fraction")
        val SUB_HORIZONTAL_ALIGN = stringPreferencesKey("sub_horizontal_align")
        val SUB_ASS_RESPECT_ORIGINAL = booleanPreferencesKey("sub_ass_respect_original")

        // Per-file subtitle sync delay map (JSON)
        val PER_FILE_SUB_DELAYS = stringPreferencesKey("per_file_sub_delays_json")
    }

    val perFileSubtitleDelays: Flow<Map<String, Long>> =
        context.cinetraPlayerSettingsDataStore.data.map { prefs ->
            PerFileSubtitleDelayPolicy.decode(prefs[Keys.PER_FILE_SUB_DELAYS])
        }

    suspend fun savePerFileSubtitleDelay(fileKey: String, delayMs: Long) {
        if (fileKey.isBlank()) return
        context.cinetraPlayerSettingsDataStore.edit { prefs ->
            val current = PerFileSubtitleDelayPolicy.decode(prefs[Keys.PER_FILE_SUB_DELAYS])
            val updated = PerFileSubtitleDelayPolicy.record(current, fileKey, delayMs)
            prefs[Keys.PER_FILE_SUB_DELAYS] = PerFileSubtitleDelayPolicy.encode(updated)
        }
    }

    val settings: Flow<PlayerSettingsState> = context.cinetraPlayerSettingsDataStore.data.map { prefs ->
        val subStyle = SubtitleStyleSettings(
            fontSizeSp = prefs[Keys.SUB_SIZE_SP] ?: SubtitleStyleSettings.DEFAULT_FONT_SIZE_SP,
            bold = prefs[Keys.SUB_BOLD] ?: false,
            fontFamily = runCatching {
                SubtitleFontFamily.valueOf(prefs[Keys.SUB_FONT_FAMILY] ?: SubtitleFontFamily.DEFAULT.name)
            }.getOrDefault(SubtitleFontFamily.DEFAULT),
            textColorArgb = prefs[Keys.SUB_COLOR_ARGB] ?: SubtitleStyleSettings.DEFAULT_TEXT_COLOR_ARGB,
            textOpacity = prefs[Keys.SUB_TEXT_OPACITY] ?: 1.0f,
            backgroundEnabled = prefs[Keys.SUB_BG_ENABLED] ?: true,
            backgroundColorArgb = prefs[Keys.SUB_BG_COLOR_ARGB] ?: SubtitleStyleSettings.DEFAULT_BG_COLOR_ARGB,
            backgroundOpacity = prefs[Keys.SUB_BG_OPACITY] ?: SubtitleStyleSettings.DEFAULT_BG_OPACITY,
            outlineThickness = prefs[Keys.SUB_OUTLINE_THICKNESS] ?: SubtitleStyleSettings.DEFAULT_OUTLINE_THICKNESS,
            shadowEnabled = prefs[Keys.SUB_SHADOW_ENABLED] ?: true,
            shadowStrength = prefs[Keys.SUB_SHADOW_STRENGTH] ?: SubtitleStyleSettings.DEFAULT_SHADOW_STRENGTH,
            verticalPlacement = runCatching {
                SubtitleVerticalPlacement.valueOf(
                    prefs[Keys.SUB_VERTICAL_PLACEMENT] ?: SubtitleVerticalPlacement.BOTTOM.name,
                )
            }.getOrDefault(SubtitleVerticalPlacement.BOTTOM),
            bottomOffsetFraction = prefs[Keys.SUB_BOTTOM_FRACTION] ?: SubtitleStyleSettings.DEFAULT_BOTTOM_OFFSET_FRACTION,
            horizontalAlignment = runCatching {
                SubtitleHorizontalAlign.valueOf(
                    prefs[Keys.SUB_HORIZONTAL_ALIGN] ?: SubtitleHorizontalAlign.CENTER.name,
                )
            }.getOrDefault(SubtitleHorizontalAlign.CENTER),
            assRespectOriginalStyle = prefs[Keys.SUB_ASS_RESPECT_ORIGINAL] ?: true,
        ).sanitized()

        PlayerSettingsState(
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
            subtitleStyle = subStyle,
            autoDetectSubtitles = prefs[Keys.AUTO_DETECT_SUBS] ?: true,
            preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANG] ?: "eng",
            safeAudioBoostPercent = (prefs[Keys.AUDIO_BOOST_PERCENT] ?: 0).coerceIn(0, 50),
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
            defaultScaleMode = runCatching {
                VideoScaleMode.valueOf(prefs[Keys.DEFAULT_SCALE_MODE] ?: VideoScaleMode.FIT.name)
            }.getOrDefault(VideoScaleMode.FIT),
            dataSaverEnabled = prefs[Keys.DATA_SAVER_ENABLED] ?: true,
        )
    }

    suspend fun updateAutoplayNext(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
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

    suspend fun updateSubtitleStyle(style: SubtitleStyleSettings) {
        val s = style.sanitized()
        context.cinetraPlayerSettingsDataStore.edit {
            it[Keys.SUB_SIZE_SP] = s.fontSizeSp
            it[Keys.SUB_BOLD] = s.bold
            it[Keys.SUB_FONT_FAMILY] = s.fontFamily.name
            it[Keys.SUB_COLOR_ARGB] = s.textColorArgb
            it[Keys.SUB_TEXT_OPACITY] = s.textOpacity
            it[Keys.SUB_BG_ENABLED] = s.backgroundEnabled
            it[Keys.SUB_BG_COLOR_ARGB] = s.backgroundColorArgb
            it[Keys.SUB_BG_OPACITY] = s.backgroundOpacity
            it[Keys.SUB_OUTLINE_THICKNESS] = s.outlineThickness
            it[Keys.SUB_SHADOW_ENABLED] = s.shadowEnabled
            it[Keys.SUB_SHADOW_STRENGTH] = s.shadowStrength
            it[Keys.SUB_VERTICAL_PLACEMENT] = s.verticalPlacement.name
            it[Keys.SUB_BOTTOM_FRACTION] = s.bottomOffsetFraction
            it[Keys.SUB_HORIZONTAL_ALIGN] = s.horizontalAlignment.name
            it[Keys.SUB_ASS_RESPECT_ORIGINAL] = s.assRespectOriginalStyle
        }
    }

    suspend fun resetSubtitleStyle() {
        updateSubtitleStyle(SubtitleStyleSettings.DEFAULT)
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

    suspend fun updateDefaultScaleMode(mode: VideoScaleMode) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DEFAULT_SCALE_MODE] = mode.name }
    }

    suspend fun updateDataSaverEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DATA_SAVER_ENABLED] = enabled }
    }
}
