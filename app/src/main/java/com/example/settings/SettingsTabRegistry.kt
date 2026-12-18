package com.example.settings

enum class SettingsMainTab(
    val title: String,
    val testTag: String,
) {
    PROFILE("Profile", "settings_tab_profile"),
    PLAYER("Player", "settings_tab_player"),
    DOWNLOADS("Downloads", "settings_tab_downloads"),
    APP("App", "settings_tab_app"),
}

/**
 * Explicit registry proving every pre-existing v1.8.1 setting remains reachable
 * inside the 4-tab v1.8.2 Settings redesign.
 */
object SettingsInventory {
    val tabMapping: Map<String, SettingsMainTab> = linkedMapOf(
        // Profile tab
        "fan_card_front_back" to SettingsMainTab.PROFILE,
        "fan_card_color" to SettingsMainTab.PROFILE,
        "fan_card_export_png" to SettingsMainTab.PROFILE,
        "fan_avatar_picker" to SettingsMainTab.PROFILE,
        "fan_login_id_pin" to SettingsMainTab.PROFILE,
        "fan_edit_name" to SettingsMainTab.PROFILE,
        "fan_devices" to SettingsMainTab.PROFILE,
        "fan_restore_account" to SettingsMainTab.PROFILE,
        "google_cloud_sync" to SettingsMainTab.PROFILE,

        // Player tab
        "player_autoplay_next" to SettingsMainTab.PLAYER,
        "player_autoplay_open" to SettingsMainTab.PLAYER,
        "player_pip" to SettingsMainTab.PLAYER,
        "player_background_play" to SettingsMainTab.PLAYER,
        "player_mini_player" to SettingsMainTab.PLAYER,
        "player_default_quality" to SettingsMainTab.PLAYER,
        "player_data_saver" to SettingsMainTab.PLAYER,
        "player_screen_fit" to SettingsMainTab.PLAYER,
        "player_default_speed" to SettingsMainTab.PLAYER,
        "player_long_press_speed" to SettingsMainTab.PLAYER,
        "player_skip_step" to SettingsMainTab.PLAYER,
        "player_preferred_audio" to SettingsMainTab.PLAYER,
        "player_audio_boost" to SettingsMainTab.PLAYER,
        "player_audio_sync" to SettingsMainTab.PLAYER,
        "player_show_time_left" to SettingsMainTab.PLAYER,
        "player_rotation_lock" to SettingsMainTab.PLAYER,
        "player_orientation_pref" to SettingsMainTab.PLAYER,
        "player_decoder" to SettingsMainTab.PLAYER,
        "player_resume_playback" to SettingsMainTab.PLAYER,
        "player_auto_fullscreen" to SettingsMainTab.PLAYER,
        "player_gestures_brightness" to SettingsMainTab.PLAYER,
        "player_gestures_volume" to SettingsMainTab.PLAYER,
        "player_gestures_seek" to SettingsMainTab.PLAYER,
        "player_gestures_double_tap" to SettingsMainTab.PLAYER,
        "player_gestures_hold_speed" to SettingsMainTab.PLAYER,
        "player_gestures_pinch_zoom" to SettingsMainTab.PLAYER,
        "player_subtitles_default_on" to SettingsMainTab.PLAYER,
        "player_subtitles_autodetect" to SettingsMainTab.PLAYER,
        "player_subtitles_appearance" to SettingsMainTab.PLAYER,
        "player_reset_settings" to SettingsMainTab.PLAYER,
        "player_local_video_library" to SettingsMainTab.PLAYER,

        // Downloads tab
        "downloads_storage_bar" to SettingsMainTab.DOWNLOADS,
        "downloads_wifi_only" to SettingsMainTab.DOWNLOADS,
        "downloads_screen_off" to SettingsMainTab.DOWNLOADS,
        "downloads_connections_per_file" to SettingsMainTab.DOWNLOADS,
        "downloads_location" to SettingsMainTab.DOWNLOADS,
        "downloads_my_downloads" to SettingsMainTab.DOWNLOADS,

        // App tab
        "app_remove_ads" to SettingsMainTab.APP,
        "app_appearance_theme" to SettingsMainTab.APP,
        "app_home_layout" to SettingsMainTab.APP,
        "app_details_layout" to SettingsMainTab.APP,
        "app_compact_chips" to SettingsMainTab.APP,
        "app_lock_pin_biometric" to SettingsMainTab.APP,
        "app_kids_profile" to SettingsMainTab.APP,
        "app_adult_restriction" to SettingsMainTab.APP,
        "app_private_zone_toggle" to SettingsMainTab.APP,
        "app_private_zone_pin" to SettingsMainTab.APP,
        "app_notifications" to SettingsMainTab.APP,
        "app_library_following_fav_watchlist" to SettingsMainTab.APP,
        "app_clear_watch_history" to SettingsMainTab.APP,
        "app_clear_search_history" to SettingsMainTab.APP,
        "app_clear_cache" to SettingsMainTab.APP,
        "app_ratings_reviews_info" to SettingsMainTab.APP,
        "app_tour" to SettingsMainTab.APP,
        "app_check_updates" to SettingsMainTab.APP,
        "app_website" to SettingsMainTab.APP,
        "app_share" to SettingsMainTab.APP,
        "app_community_legal" to SettingsMainTab.APP,
    )
}
