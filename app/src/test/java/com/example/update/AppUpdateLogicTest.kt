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
        assertFalse(GithubUpdater.isNewerVersion("1.6", "1.6"))
        assertFalse(GithubUpdater.isNewerVersion("1.5", "1.6"))
    }
}
