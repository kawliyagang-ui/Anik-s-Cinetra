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

data class CachedReleaseMetadata(
    val versionName: String,
    val tagName: String,
    val apkDownloadUrl: String,
    val releaseNotes: String,
    val apkSize: Long,
    val source: String,
    val cachedAtMs: Long,
)

object AppUpdatePreferences {
    private const val PREFS_NAME = "cinetra_app_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_DISMISSED_DATE = "dismissed_date"
    private const val KEY_CACHED_VERSION = "cached_latest_version"
    private const val KEY_CACHED_TAG = "cached_latest_tag"
    private const val KEY_CACHED_APK_URL = "cached_latest_apk_url"
    private const val KEY_CACHED_NOTES = "cached_latest_notes"
    private const val KEY_CACHED_APK_SIZE = "cached_latest_apk_size"
    private const val KEY_CACHED_SOURCE = "cached_latest_source"
    private const val KEY_CACHED_AT_MS = "cached_latest_at_ms"

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getLastCheckTime(context: Context): Long {
        return prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
    }

    fun setLastCheckTime(context: Context, timeMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, timeMs).apply()
    }

    fun saveLastKnownRelease(
        context: Context,
        release: GithubReleaseInfo,
        checkedAtMs: Long = System.currentTimeMillis(),
    ) {
        if (!GithubUpdater.isValidVersion(release.versionName)) return
        if (!GithubUpdater.isSafeMainApkUrl(release.apkDownloadUrl)) return
        prefs(context).edit()
            .putLong(KEY_LAST_CHECK_MS, checkedAtMs)
            .putString(KEY_CACHED_VERSION, GithubUpdater.normalizeVersion(release.versionName))
            .putString(KEY_CACHED_TAG, release.tagName)
            .putString(KEY_CACHED_APK_URL, release.apkDownloadUrl)
            .putString(KEY_CACHED_NOTES, release.releaseNotes)
            .putLong(KEY_CACHED_APK_SIZE, release.apkSize.coerceAtLeast(0L))
            .putString(KEY_CACHED_SOURCE, release.source.name)
            .putLong(KEY_CACHED_AT_MS, checkedAtMs)
            .apply()
    }

    fun getLastKnownRelease(context: Context): CachedReleaseMetadata? {
        val sp = prefs(context)
        val version = sp.getString(KEY_CACHED_VERSION, "").orEmpty()
        val url = sp.getString(KEY_CACHED_APK_URL, "").orEmpty()
        if (!GithubUpdater.isValidVersion(version) || !GithubUpdater.isSafeMainApkUrl(url)) {
            return null
        }
        return CachedReleaseMetadata(
            versionName = version,
            tagName = sp.getString(KEY_CACHED_TAG, "v$version").orEmpty(),
            apkDownloadUrl = url,
            releaseNotes = sp.getString(KEY_CACHED_NOTES, "").orEmpty(),
            apkSize = sp.getLong(KEY_CACHED_APK_SIZE, 0L),
            source = sp.getString(KEY_CACHED_SOURCE, "").orEmpty(),
            cachedAtMs = sp.getLong(KEY_CACHED_AT_MS, 0L),
        )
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
