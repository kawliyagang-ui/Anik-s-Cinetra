package com.example.update

import android.content.Context
import android.content.SharedPreferences

object AppUpdatePreferences {
    private const val PREFS_NAME = "cinetra_app_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_DISMISSED_DATE = "dismissed_date"

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getLastCheckTime(context: Context): Long {
        return prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
    }

    fun setLastCheckTime(context: Context, timeMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, timeMs).apply()
    }

    fun isThrottled(context: Context, nowMs: Long = System.currentTimeMillis(), throttleIntervalMs: Long = 6L * 60L * 60L * 1000L): Boolean {
        val last = getLastCheckTime(context)
        if (last <= 0L) return false
        return (nowMs - last) < throttleIntervalMs
    }

    fun isVersionDismissedToday(context: Context, versionName: String, todayDate: String = java.time.LocalDate.now().toString()): Boolean {
        val sp = prefs(context)
        val dismissedVer = sp.getString(KEY_DISMISSED_VERSION, "").orEmpty()
        val dismissedDate = sp.getString(KEY_DISMISSED_DATE, "").orEmpty()
        return dismissedVer.isNotBlank() && dismissedVer == versionName && dismissedDate == todayDate
    }

    fun dismissVersionToday(context: Context, versionName: String, todayDate: String = java.time.LocalDate.now().toString()) {
        prefs(context).edit()
            .putString(KEY_DISMISSED_VERSION, versionName)
            .putString(KEY_DISMISSED_DATE, todayDate)
            .apply()
    }
}
