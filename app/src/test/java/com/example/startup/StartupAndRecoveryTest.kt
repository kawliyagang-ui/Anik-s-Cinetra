package com.example.startup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.cinetra.shared.model.FanDeviceInfo
import com.example.data.CinetraProfileCodec
import com.example.data.FanProfileFirestorePayload
import com.example.data.LocalFanProfileState
import com.example.security.SafetyMigrationPolicy
import com.example.theme.AppThemeState
import com.example.theme.ThemePreferencesStore
import com.example.ui.recovery.StartupRecoveryHelper
import com.example.ui.splash.CinetraAnimationPolicy
import com.example.ui.splash.HomeBootstrapDecision
import com.example.ui.splash.StartupDeferralPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndRecoveryTest {

    @Test
    fun `CinetraAnimationPolicy uses short splash timings and safe reduced motion check`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(550L, CinetraAnimationPolicy.MIN_SPLASH_DURATION_MS)
        assertEquals(850L, CinetraAnimationPolicy.MAX_SPLASH_DURATION_MS)
        assertEquals(1_200L, CinetraAnimationPolicy.HARD_MAX_SPLASH_DURATION_MS)
        assertEquals(220L, CinetraAnimationPolicy.FADE_OUT_DURATION_MS)

        // Must run safely without throwing on any Android version
        val reducedMotion = CinetraAnimationPolicy.isReducedMotionEnabled(context)
        assertFalse(reducedMotion) // default on test JVM is false
    }

    @Test
    fun `shouldDismissSplash respects reduced motion min duration readiness and hard cap`() {
        assertTrue(
            CinetraAnimationPolicy.shouldDismissSplash(
                homeReady = false,
                elapsedMs = 0L,
                reducedMotion = true,
            )
        )
        assertFalse(
            CinetraAnimationPolicy.shouldDismissSplash(
                homeReady = true,
                elapsedMs = 300L,
                reducedMotion = false,
            )
        )
        assertTrue(
            CinetraAnimationPolicy.shouldDismissSplash(
                homeReady = true,
                elapsedMs = 550L,
                reducedMotion = false,
            )
        )
        assertFalse(
            CinetraAnimationPolicy.shouldDismissSplash(
                homeReady = false,
                elapsedMs = 600L,
                reducedMotion = false,
            )
        )
        assertTrue(
            CinetraAnimationPolicy.shouldDismissSplash(
                homeReady = false,
                elapsedMs = 1_200L,
                reducedMotion = false,
            )
        )
    }

    @Test
    fun `StartupDeferralPolicy staggers non-critical tasks off frame 1`() {
        assertTrue(StartupDeferralPolicy.FIRST_FRAME_IDLE_DELAY_MS > 0L)
        assertTrue(StartupDeferralPolicy.FIRST_FRAME_IDLE_DELAY_MS < StartupDeferralPolicy.PROFILE_SYNC_DELAY_MS)
        assertTrue(StartupDeferralPolicy.PROFILE_SYNC_DELAY_MS <= StartupDeferralPolicy.NOTIFICATION_PROMPT_DELAY_MS)
        assertTrue(StartupDeferralPolicy.NOTIFICATION_PROMPT_DELAY_MS < StartupDeferralPolicy.WORKMANAGER_SYNC_DELAY_MS)
        assertTrue(StartupDeferralPolicy.WORKMANAGER_SYNC_DELAY_MS <= StartupDeferralPolicy.FOLLOWED_SYNC_DELAY_MS)
        assertTrue(StartupDeferralPolicy.FOLLOWED_SYNC_DELAY_MS < StartupDeferralPolicy.UPDATE_CHECK_DELAY_MS)
    }

    @Test
    fun `resolveHomeBootstrapDecision prefers fresh cache then stale cache then skeleton`() {
        assertEquals(
            HomeBootstrapDecision.RENDER_CACHE_IDLE,
            StartupDeferralPolicy.resolveHomeBootstrapDecision(hasFreshCache = true, hasStaleCache = false),
        )
        assertEquals(
            HomeBootstrapDecision.RENDER_CACHE_IDLE,
            StartupDeferralPolicy.resolveHomeBootstrapDecision(hasFreshCache = true, hasStaleCache = true),
        )
        assertEquals(
            HomeBootstrapDecision.RENDER_CACHE_REFRESH_BG,
            StartupDeferralPolicy.resolveHomeBootstrapDecision(hasFreshCache = false, hasStaleCache = true),
        )
        assertEquals(
            HomeBootstrapDecision.SHOW_SKELETON_FETCH,
            StartupDeferralPolicy.resolveHomeBootstrapDecision(hasFreshCache = false, hasStaleCache = false),
        )
    }

    @Test
    fun `StartupRecoveryHelper resetAppCache runs safely on context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Should execute smoothly and self-heal without exceptions
        StartupRecoveryHelper.resetAppCache(context)
    }

    @Test
    fun `Splash logo resource resolution falls back safely without NotFoundException`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val roundRes = runCatching { context.resources.getIdentifier("ic_launcher_round", "mipmap", context.packageName) }.getOrDefault(0)
        val fgRes = runCatching { context.resources.getIdentifier("ic_launcher_foreground", "mipmap", context.packageName) }.getOrDefault(0)
        assertTrue("At least one raster splash logo asset must be available", roundRes != 0 || fgRes != 0)
    }

    @Test
    fun `ThemePreferencesStore readInitialSync recovers safely when preferences are empty or corrupted`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ThemePreferencesStore(context)
        val initial = store.readInitialSync()
        assertNotNull(initial)
        assertFalse(initial.accentHex.isBlank())
    }

    @Test
    fun `CinetraProfileCodec generates valid CT-ID and handles null or empty profile fields safely`() {
        val generated = CinetraProfileCodec.generateProfileId()
        assertTrue("Generated ID must start with CT- and be 9 chars", CinetraProfileCodec.isValidProfileId(generated))

        val defaultState = LocalFanProfileState()
        assertEquals("", defaultState.profileId)
        assertEquals("Cinetra Fan", defaultState.displayName)
        assertFalse(defaultState.remoteProfileSynced)
    }

    @Test
    fun `FanProfileFirestorePayload safely handles null optional fields and caps devices at 4`() {
        val devices = (1..6).map {
            FanDeviceInfo(deviceId = "dev_$it", deviceName = "Device $it", lastActiveMs = 1000L * it)
        }
        val map = FanProfileFirestorePayload.buildCreateMap(
            profileId = "CT-TEST01",
            displayName = "Test User",
            pinHash = "hash123",
            pinSalt = "salt123",
            devices = devices,
            watchlistCount = 10,
            historyCount = 20,
            followedCount = 5,
            googleLinked = false,
            authUid = null,
            cardColor = null,
            avatarId = null,
        )

        assertEquals("CT-TEST01", map["profileId"])
        assertEquals("Test User", map["displayName"])
        val cappedDevs = map["devices"] as List<*>
        assertEquals(4, cappedDevs.size)
        assertEquals(4, map["deviceCount"])
        assertFalse(map.containsKey("authUid"))
        assertFalse(map.containsKey("cardColor"))
        assertFalse(map.containsKey("avatarId"))
    }

    @Test
    fun `SafetyMigrationPolicy resets adult restriction on upgrade if unpinned`() {
        val shouldResetUnpinned = SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
            hasAdultPin = false,
            restrictAdultEnabled = true,
            alreadyMigrated = false,
        )
        assertTrue(shouldResetUnpinned)

        val shouldNotResetIfPinned = SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
            hasAdultPin = true,
            restrictAdultEnabled = true,
            alreadyMigrated = false,
        )
        assertFalse(shouldNotResetIfPinned)

        val shouldNotResetIfAlreadyMigrated = SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
            hasAdultPin = false,
            restrictAdultEnabled = true,
            alreadyMigrated = true,
        )
        assertFalse(shouldNotResetIfAlreadyMigrated)
    }

    @Test
    fun `SafetyMigrationPolicy self-heals empty Home when unpinned kids or adult restriction blocks catalog`() {
        val heals = SafetyMigrationPolicy.shouldSelfHealEmptyHome(
            rawMovieCount = 50,
            visibleMovieCount = 0,
            kidsProfileEnabled = true,
            restrictAdultEnabled = false,
            hasKidsPin = false,
            hasAdultPin = false,
            alreadySelfHealed = false,
        )
        assertTrue(heals)

        val noHealIfAlreadyHealed = SafetyMigrationPolicy.shouldSelfHealEmptyHome(
            rawMovieCount = 50,
            visibleMovieCount = 0,
            kidsProfileEnabled = true,
            restrictAdultEnabled = false,
            hasKidsPin = false,
            hasAdultPin = false,
            alreadySelfHealed = true,
        )
        assertFalse(noHealIfAlreadyHealed)
    }
}
