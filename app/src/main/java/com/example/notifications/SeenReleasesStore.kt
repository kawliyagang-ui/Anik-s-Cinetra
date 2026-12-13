package com.example.notifications

import android.content.Context
import android.content.SharedPreferences

/**
 * Shared seen-release store consulted by both the periodic WorkManager checker
 * and CinetraMessagingService (FCM) to prevent duplicate notifications.
 */
object SeenReleasesStore {
    private const val PREFS_NAME = "cinetra_seen_releases"
    private const val KEY_IS_SEEDED = "is_seeded"
    private const val KEY_SEEN_KEYS = "seen_keys"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isSeeded(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_IS_SEEDED, false)
    }

    fun getSeenKeys(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_SEEN_KEYS, emptySet())?.toSet().orEmpty()
    }

    fun contains(context: Context, key: String): Boolean {
        return key in getSeenKeys(context)
    }

    fun markSeen(context: Context, keys: Set<String>) {
        if (keys.isEmpty()) return
        val merged = LatestReleasesCheckerLogic.buildMergedSeenKeys(getSeenKeys(context), keys)
        prefs(context).edit()
            .putStringSet(KEY_SEEN_KEYS, merged)
            .apply()
    }

    fun commitCheckResult(
        context: Context,
        nextSeenKeys: Set<String>,
        markSeeded: Boolean,
        checkedAtMs: Long = System.currentTimeMillis(),
    ) {
        val editor = prefs(context).edit()
            .putStringSet(KEY_SEEN_KEYS, nextSeenKeys)
            .putLong(KEY_LAST_CHECK_MS, checkedAtMs)
        if (markSeeded) {
            editor.putBoolean(KEY_IS_SEEDED, true)
        }
        editor.apply()
    }

    fun getLastCheckTimeMs(context: Context): Long {
        return prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
    }
}
