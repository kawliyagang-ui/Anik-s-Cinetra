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
        val SUBS_DEFAULT_ENABLED = booleanPreferencesKey("subs_default_enabled")
        val PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val AUDIO_BOOST_PERCENT = intPreferencesKey("audio_boost_percent")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val AUTOPLAY_ON_OPEN = booleanPreferencesKey("autoplay_on_open")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val BACKGROUND_PLAY_ENABLED = booleanPreferencesKey("background_play_enabled")
        val MINI_PLAYER_ENABLED = booleanPreferencesKey("mini_player_enabled")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val SKIP_STEP_SECONDS = intPreferencesKey("skip_step_seconds")
        val DEFAULT_AUDIO_SYNC_MS = longPreferencesKey("default_audio_sync_ms")
        val SHOW_TIME_LEFT = booleanPreferencesKey("show_time_left")
        val ROTATION_LOCK_ENABLED = booleanPreferencesKey("rotation_lock_enabled")
        val GESTURE_BRIGHTNESS = booleanPreferencesKey("gesture_brightness")
        val GESTURE_VOLUME = booleanPreferencesKey("gesture_volume")
        val GESTURE_SWIPE_SEEK = booleanPreferencesKey("gesture_swipe_seek")
        val GESTURE_DOUBLE_TAP_SKIP = booleanPreferencesKey("gesture_double_tap_skip")
        val GESTURE_HOLD_SPEED = booleanPreferencesKey("gesture_hold_speed")
        val GESTURE_PINCH_ZOOM = booleanPreferencesKey("gesture_pinch_zoom")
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

        val rawSkip = prefs[Keys.SKIP_STEP_SECONDS] ?: 10
        val safeSkip = if (rawSkip in PlayerSettingsState.ALLOWED_SKIP_STEPS) rawSkip else 10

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
            subtitlesDefaultEnabled = prefs[Keys.SUBS_DEFAULT_ENABLED] ?: false,
            preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANG] ?: "eng",
            safeAudioBoostPercent = (prefs[Keys.AUDIO_BOOST_PERCENT] ?: 0).coerceIn(0, 50),
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
            autoplayOnOpen = prefs[Keys.AUTOPLAY_ON_OPEN] ?: true,
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: true,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY_ENABLED] ?: false,
            miniPlayerEnabled = prefs[Keys.MINI_PLAYER_ENABLED] ?: false,
            defaultQuality = DefaultQualityOption.fromKey(prefs[Keys.DEFAULT_QUALITY]),
            skipStepSeconds = safeSkip,
            defaultAudioSyncMs = (prefs[Keys.DEFAULT_AUDIO_SYNC_MS] ?: 0L).coerceIn(-10_000L, 10_000L),
            showTimeLeft = prefs[Keys.SHOW_TIME_LEFT] ?: false,
            rotationLockEnabled = prefs[Keys.ROTATION_LOCK_ENABLED] ?: false,
            gestureBrightnessEnabled = prefs[Keys.GESTURE_BRIGHTNESS] ?: true,
            gestureVolumeEnabled = prefs[Keys.GESTURE_VOLUME] ?: true,
            gestureSwipeSeekEnabled = prefs[Keys.GESTURE_SWIPE_SEEK] ?: true,
            gestureDoubleTapSkipEnabled = prefs[Keys.GESTURE_DOUBLE_TAP_SKIP] ?: true,
            gestureHoldSpeedEnabled = prefs[Keys.GESTURE_HOLD_SPEED] ?: true,
            gesturePinchZoomEnabled = prefs[Keys.GESTURE_PINCH_ZOOM] ?: true,
            defaultScaleMode = runCatching {
                VideoScaleMode.valueOf(prefs[Keys.DEFAULT_SCALE_MODE] ?: VideoScaleMode.FIT.name)
            }.getOrDefault(VideoScaleMode.FIT),
            dataSaverEnabled = prefs[Keys.DATA_SAVER_ENABLED] ?: true,
        )
    }

    suspend fun updateAutoplayNext(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun updateAutoplayOnOpen(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.AUTOPLAY_ON_OPEN] = enabled }
    }

    suspend fun updatePipEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    }

    suspend fun updateBackgroundPlayEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.BACKGROUND_PLAY_ENABLED] = enabled }
    }

    suspend fun updateMiniPlayerEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.MINI_PLAYER_ENABLED] = enabled }
    }

    suspend fun updateDefaultQuality(quality: DefaultQualityOption) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.key }
    }

    suspend fun updateSkipStepSeconds(seconds: Int) {
        val safe = if (seconds in PlayerSettingsState.ALLOWED_SKIP_STEPS) seconds else 10
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.SKIP_STEP_SECONDS] = safe }
    }

    suspend fun updateDefaultAudioSyncMs(delayMs: Long) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.DEFAULT_AUDIO_SYNC_MS] = delayMs.coerceIn(-10_000L, 10_000L) }
    }

    suspend fun updateShowTimeLeft(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.SHOW_TIME_LEFT] = enabled }
    }

    suspend fun updateRotationLockEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.ROTATION_LOCK_ENABLED] = enabled }
    }

    suspend fun updateSubtitlesDefaultEnabled(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.SUBS_DEFAULT_ENABLED] = enabled }
    }

    suspend fun updateGestureBrightness(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_BRIGHTNESS] = enabled }
    }

    suspend fun updateGestureVolume(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_VOLUME] = enabled }
    }

    suspend fun updateGestureSwipeSeek(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_SWIPE_SEEK] = enabled }
    }

    suspend fun updateGestureDoubleTapSkip(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_DOUBLE_TAP_SKIP] = enabled }
    }

    suspend fun updateGestureHoldSpeed(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_HOLD_SPEED] = enabled }
    }

    suspend fun updateGesturePinchZoom(enabled: Boolean) {
        context.cinetraPlayerSettingsDataStore.edit { it[Keys.GESTURE_PINCH_ZOOM] = enabled }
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

    suspend fun resetAllToDefaults() {
        val d = PlayerSettingsState()
        context.cinetraPlayerSettingsDataStore.edit { prefs ->
            prefs[Keys.DECODER] = d.decoderPreference.name
            prefs[Keys.DEFAULT_SPEED] = d.defaultPlaybackSpeed
            prefs[Keys.LONG_PRESS_SPEED] = d.longPressSpeed
            prefs[Keys.RESUME_PLAYBACK] = d.resumePlayback
            prefs[Keys.AUTO_FULLSCREEN] = d.autoFullscreen
            prefs[Keys.ORIENTATION] = d.orientationPreference.name
            prefs[Keys.AUTO_DETECT_SUBS] = d.autoDetectSubtitles
            prefs[Keys.SUBS_DEFAULT_ENABLED] = d.subtitlesDefaultEnabled
            prefs[Keys.PREFERRED_AUDIO_LANG] = d.preferredAudioLanguage
            prefs[Keys.AUDIO_BOOST_PERCENT] = d.safeAudioBoostPercent
            prefs[Keys.AUTOPLAY_NEXT] = d.autoplayNext
            prefs[Keys.AUTOPLAY_ON_OPEN] = d.autoplayOnOpen
            prefs[Keys.PIP_ENABLED] = d.pipEnabled
            prefs[Keys.BACKGROUND_PLAY_ENABLED] = d.backgroundPlayEnabled
            prefs[Keys.MINI_PLAYER_ENABLED] = d.miniPlayerEnabled
            prefs[Keys.DEFAULT_QUALITY] = d.defaultQuality.key
            prefs[Keys.SKIP_STEP_SECONDS] = d.skipStepSeconds
            prefs[Keys.DEFAULT_AUDIO_SYNC_MS] = d.defaultAudioSyncMs
            prefs[Keys.SHOW_TIME_LEFT] = d.showTimeLeft
            prefs[Keys.ROTATION_LOCK_ENABLED] = d.rotationLockEnabled
            prefs[Keys.GESTURE_BRIGHTNESS] = d.gestureBrightnessEnabled
            prefs[Keys.GESTURE_VOLUME] = d.gestureVolumeEnabled
            prefs[Keys.GESTURE_SWIPE_SEEK] = d.gestureSwipeSeekEnabled
            prefs[Keys.GESTURE_DOUBLE_TAP_SKIP] = d.gestureDoubleTapSkipEnabled
            prefs[Keys.GESTURE_HOLD_SPEED] = d.gestureHoldSpeedEnabled
            prefs[Keys.GESTURE_PINCH_ZOOM] = d.gesturePinchZoomEnabled
            prefs[Keys.DEFAULT_SCALE_MODE] = d.defaultScaleMode.name
            prefs[Keys.DATA_SAVER_ENABLED] = d.dataSaverEnabled
        }
        resetSubtitleStyle()
    }
}
