package com.example.ui

import com.example.MainTab
import com.example.shouldShowCatalogOfflineBanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineBannerPolicyTest {

    private fun check(
        isInPipMode: Boolean = false,
        isOpeningSplashVisible: Boolean = false,
        isAppLocked: Boolean = false,
        hasActiveAdGate: Boolean = false,
        hasActivePlayer: Boolean = false,
        hasActiveUniversalPlayer: Boolean = false,
        showAppearanceSettings: Boolean = false,
        showPlayerSettings: Boolean = false,
        showLocalLibrary: Boolean = false,
        showDownloadsScreen: Boolean = false,
        showNew24HoursScreen: Boolean = false,
        showAiChatScreen: Boolean = false,
        showMatchCentreScreen: Boolean = false,
        showLiveSportsScreen: Boolean = false,
        showPrivacyPolicy: Boolean = false,
        showTermsAndConditions: Boolean = false,
        showSecurityPolicy: Boolean = false,
        hasSelectedMovie: Boolean = false,
        hasSelectedTv: Boolean = false,
        showPrivateZoneScreen: Boolean = false,
        showSearchScreen: Boolean = false,
        hasActiveBrowseDestination: Boolean = false,
        currentTab: MainTab = MainTab.HOME,
    ): Boolean = shouldShowCatalogOfflineBanner(
        isInPipMode = isInPipMode,
        isOpeningSplashVisible = isOpeningSplashVisible,
        isAppLocked = isAppLocked,
        hasActiveAdGate = hasActiveAdGate,
        hasActivePlayer = hasActivePlayer,
        hasActiveUniversalPlayer = hasActiveUniversalPlayer,
        showAppearanceSettings = showAppearanceSettings,
        showPlayerSettings = showPlayerSettings,
        showLocalLibrary = showLocalLibrary,
        showDownloadsScreen = showDownloadsScreen,
        showNew24HoursScreen = showNew24HoursScreen,
        showAiChatScreen = showAiChatScreen,
        showMatchCentreScreen = showMatchCentreScreen,
        showLiveSportsScreen = showLiveSportsScreen,
        showPrivacyPolicy = showPrivacyPolicy,
        showTermsAndConditions = showTermsAndConditions,
        showSecurityPolicy = showSecurityPolicy,
        hasSelectedMovie = hasSelectedMovie,
        hasSelectedTv = hasSelectedTv,
        showPrivateZoneScreen = showPrivateZoneScreen,
        showSearchScreen = showSearchScreen,
        hasActiveBrowseDestination = hasActiveBrowseDestination,
        currentTab = currentTab,
    )

    @Test
    fun `shows only on catalog screens when unlocked and outside splash, pip, ad gate, and players`() {
        assertTrue(check(currentTab = MainTab.HOME))
        assertTrue(check(currentTab = MainTab.MOVIES))
        assertTrue(check(currentTab = MainTab.TV))
        assertTrue(check(currentTab = MainTab.SEARCH))
        assertTrue(check(hasActiveBrowseDestination = true, currentTab = MainTab.HOME))
        assertTrue(check(showSearchScreen = true, currentTab = MainTab.HOME))
        assertTrue(check(hasSelectedMovie = true, currentTab = MainTab.HOME))
        assertTrue(check(hasSelectedTv = true, currentTab = MainTab.HOME))
        assertTrue(check(hasSelectedMovie = true, currentTab = MainTab.DOWNLOADS))
    }

    @Test
    fun `never shows on players, pip, splash, app lock, ad gate, or non-catalog screens`() {
        assertFalse(check(isInPipMode = true))
        assertFalse(check(isOpeningSplashVisible = true))
        assertFalse(check(isAppLocked = true))
        assertFalse(check(hasActiveAdGate = true))
        assertFalse(check(hasActivePlayer = true))
        assertFalse(check(hasActiveUniversalPlayer = true))
        assertFalse(check(hasSelectedMovie = true, hasActiveUniversalPlayer = true))
        assertFalse(check(hasSelectedMovie = true, hasActivePlayer = true))

        assertFalse(check(currentTab = MainTab.DOWNLOADS))
        assertFalse(check(currentTab = MainTab.SETTINGS))
        assertFalse(check(showDownloadsScreen = true))
        assertFalse(check(showLocalLibrary = true))
        assertFalse(check(showAppearanceSettings = true))
        assertFalse(check(showPlayerSettings = true))
        assertFalse(check(showLiveSportsScreen = true))
        assertFalse(check(showMatchCentreScreen = true))
        assertFalse(check(showAiChatScreen = true))
        assertFalse(check(showPrivateZoneScreen = true))
        assertFalse(check(showPrivacyPolicy = true))
        assertFalse(check(showTermsAndConditions = true))
        assertFalse(check(showSecurityPolicy = true))
    }
}
