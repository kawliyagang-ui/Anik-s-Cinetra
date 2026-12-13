package com.example.update

import android.content.Context
import android.content.SharedPreferences

/**
 * Pure, testable policy helpers for in-app update checks and per-version dismissals.
 */
object AppUpdatePolicy {
    const val DEFAULT_THROTTLE_INTERVAL_MS = 6L * 60L * 60L * 1000L

    fun shouldAutoCheck(
        lastCheckMs: Long,
        nowMs: Long,
        throttleIntervalMs: Long = DEFAULT_THROTTLE_INTERVAL_MS,
    ): Boolean {
        if (lastCheckMs <= 0L) return true
        // Guard against clock skew moving backward
        if (nowMs < lastCheckMs) return true
        return (nowMs - lastCheckMs) >= throttleIntervalMs
    }

    fun isDismissedForVersionToday(
        dismissedVersion: String,
        dismissedDate: String,
        remoteVersion: String,
        todayDate: String,
    ): Boolean {
        val cleanDismissed = GithubUpdater.normalizeVersion(dismissedVersion)
        val cleanRemote = GithubUpdater.normalizeVersion(remoteVersion)
        return cleanDismissed.isNotBlank() &&
            cleanDismissed == cleanRemote &&
            dismissedDate == todayDate
    }

    fun shouldOfferUpdate(
        remoteVersion: String,
        installedVersion: String,
        dismissedVersion: String,
        dismissedDate: String,
        todayDate: String,
        manualCheck: Boolean,
        remoteVersionCode: Int? = null,
        installedVersionCode: Int? = null,
    ): Boolean {
        if (!GithubUpdater.isNewerUpdate(remoteVersion, installedVersion, remoteVersionCode, installedVersionCode)) {
            return false
        }
        if (manualCheck) return true
        return !isDismissedForVersionToday(
            dismissedVersion = dismissedVersion,
            dismissedDate = dismissedDate,
            remoteVersion = remoteVersion,
            todayDate = todayDate,
        )
    }
}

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

    fun isThrottled(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        throttleIntervalMs: Long = AppUpdatePolicy.DEFAULT_THROTTLE_INTERVAL_MS,
    ): Boolean {
        return !AppUpdatePolicy.shouldAutoCheck(getLastCheckTime(context), nowMs, throttleIntervalMs)
    }

    fun getDismissedVersion(context: Context): String {
        return prefs(context).getString(KEY_DISMISSED_VERSION, "").orEmpty()
    }

    fun getDismissedDate(context: Context): String {
        return prefs(context).getString(KEY_DISMISSED_DATE, "").orEmpty()
    }

    fun isVersionDismissedToday(
        context: Context,
        versionName: String,
        todayDate: String = java.time.LocalDate.now().toString(),
    ): Boolean {
        val sp = prefs(context)
        return AppUpdatePolicy.isDismissedForVersionToday(
            dismissedVersion = sp.getString(KEY_DISMISSED_VERSION, "").orEmpty(),
            dismissedDate = sp.getString(KEY_DISMISSED_DATE, "").orEmpty(),
            remoteVersion = versionName,
            todayDate = todayDate,
        )
    }

    fun dismissVersionToday(
        context: Context,
        versionName: String,
        todayDate: String = java.time.LocalDate.now().toString(),
    ) {
        prefs(context).edit()
            .putString(KEY_DISMISSED_VERSION, GithubUpdater.normalizeVersion(versionName))
            .putString(KEY_DISMISSED_DATE, todayDate)
            .apply()
    }
}
