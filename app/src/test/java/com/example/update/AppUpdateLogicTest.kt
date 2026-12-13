package com.example.update

import com.example.update.GithubUpdater
import com.example.update.AppUpdatePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateLogicTest {

    @Test
    fun `normalizeVersion strips leading v correctly`() {
        assertEquals("1.7", GithubUpdater.normalizeVersion("v1.7"))
        assertEquals("1.7.2", GithubUpdater.normalizeVersion("V1.7.2"))
        assertEquals("1.6", GithubUpdater.normalizeVersion("1.6"))
        assertEquals("", GithubUpdater.normalizeVersion("   "))
    }

    @Test
    fun `compareVersions evaluates semantic versions correctly`() {
        assertTrue(GithubUpdater.compareVersions("v1.7", "1.6") > 0)
        assertTrue(GithubUpdater.compareVersions("1.7.1", "1.7.0") > 0)
        assertTrue(GithubUpdater.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, GithubUpdater.compareVersions("v1.6", "1.6"))
        assertEquals(0, GithubUpdater.compareVersions("1.6.0", "1.6"))
        assertTrue(GithubUpdater.compareVersions("1.5", "1.6") < 0)
        assertTrue(GithubUpdater.compareVersions("1.6", "1.6.1") < 0)
    }

    @Test
    fun `isNewerVersion detects updates accurately`() {
        assertTrue(GithubUpdater.isNewerVersion("v1.7", "1.6"))
        assertTrue(GithubUpdater.isNewerVersion("1.8.0", "1.7.9"))
        assertTrue(GithubUpdater.isNewerVersion("1.6.2", "1.6.1"))
        assertTrue(GithubUpdater.isNewerVersion("v1.6.2", "1.6.1"))
        assertFalse(GithubUpdater.isNewerVersion("1.6", "1.6"))
        assertFalse(GithubUpdater.isNewerVersion("1.5", "1.6"))
    }

    @Test
    fun `isNewerUpdate treats versionCode 6 and 1_6_2 as newer than 5 and 1_6_1`() {
        assertTrue(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "1.6.2",
                installedVersion = "1.6.1",
                remoteVersionCode = 6,
                installedVersionCode = 5,
            )
        )
        assertFalse(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "1.6.2",
                installedVersion = "1.6.2",
                remoteVersionCode = 6,
                installedVersionCode = 6,
            )
        )
    }

    @Test
    fun `later dismissal for 1_6_1 does not suppress 1_6_2 and manual check bypasses dismissal`() {
        assertTrue(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.2",
                installedVersion = "1.6.1",
                dismissedVersion = "1.6.1",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = false,
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.2",
                installedVersion = "1.6.1",
                dismissedVersion = "1.6.2",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = false,
            )
        )
        assertTrue(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.2",
                installedVersion = "1.6.1",
                dismissedVersion = "1.6.2",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = true,
            )
        )
    }

    @Test
    fun `shouldAutoCheck respects 6-hour throttle and recovers after interval`() {
        val base = 1_000_000L
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = 0L, nowMs = base))
        assertFalse(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base, nowMs = base + 5 * 60 * 60 * 1000L))
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base, nowMs = base + 6 * 60 * 60 * 1000L))
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base + 10_000L, nowMs = base))
    }

    @Test
    fun `selectMainApkAsset selects main APK and strictly rejects admin APK`() {
        val adminOnly = listOf(
            GithubAssetDto(
                name = "cinetra-admin-debug.apk",
                browserDownloadUrl = "https://example.com/cinetra-admin-debug.apk",
                size = 10_000_000L,
            )
        )
        assertEquals(null, GithubUpdater.selectMainApkAsset(adminOnly))

        val both = listOf(
            GithubAssetDto(
                name = "cinetra-admin-debug.apk",
                browserDownloadUrl = "https://example.com/cinetra-admin-debug.apk",
                size = 10_000_000L,
            ),
            GithubAssetDto(
                name = "cinetra-main-debug.apk",
                browserDownloadUrl = "https://example.com/cinetra-main-debug.apk",
                size = 45_000_000L,
            ),
        )
        assertEquals("cinetra-main-debug.apk", GithubUpdater.selectMainApkAsset(both)?.name)
    }
}
