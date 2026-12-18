package com.example.security

import com.cinetra.shared.model.FanDeviceInfo
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.cinetra.shared.tmdb.TmdbMediaDto
import com.example.data.ActivePingThrottlePolicy
import com.example.data.FanProfileFirestorePayload
import com.example.data.HomeLayoutPreferences
import com.example.viewmodel.AppLockTimeoutPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndSafetyPoliciesTest {

    @Test
    fun `PinSecurityHelper validates 4 and 6 digit PIN formats cleanly`() {
        assertTrue(PinSecurityHelper.isValidFourDigitPin("0429"))
        assertFalse(PinSecurityHelper.isValidFourDigitPin("429"))
        assertFalse(PinSecurityHelper.isValidFourDigitPin("12a4"))

        assertTrue(PinSecurityHelper.isValidSixDigitPin("194827"))
        assertFalse(PinSecurityHelper.isValidSixDigitPin("1234"))
        assertFalse(PinSecurityHelper.isValidSixDigitPin("12345x"))

        val generatedPin = PinSecurityHelper.generateSixDigitPin()
        assertTrue(PinSecurityHelper.isValidSixDigitPin(generatedPin))

        val recoveryCode = PinSecurityHelper.generateRecoveryCode()
        assertEquals(8, recoveryCode.length)
        assertTrue(recoveryCode.all { it.isLetterOrDigit() && it.isUpperCase() || it.isDigit() })
    }

    @Test
    fun `PinSecurityHelper salted PBKDF2 hashing verifies correct PIN and rejects mismatches`() {
        val salt1 = PinSecurityHelper.generateSaltHex()
        val salt2 = PinSecurityHelper.generateSaltHex()
        assertNotEquals(salt1, salt2)

        val hash1 = PinSecurityHelper.hashPin("2580", salt1)
        val hash2 = PinSecurityHelper.hashPin("2580", salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(hash1.length >= 32)

        assertTrue(PinSecurityHelper.verifyPin("2580", hash1, salt1))
        assertFalse(PinSecurityHelper.verifyPin("2581", hash1, salt1))
        assertFalse(PinSecurityHelper.verifyPin("", hash1, salt1))
        assertFalse(PinSecurityHelper.verifyPin("2580", "", salt1))
    }

    @Test
    fun `PinAttemptLimiter enforces temporary escalating cooldown after 5 failures and resets`() {
        var state = PinAttemptState()
        val baseNow = 1_000_000L

        repeat(4) {
            state = PinAttemptLimiter.recordFailure(state, baseNow)
            assertFalse(state.isLockedOut(baseNow))
        }
        assertEquals(4, state.failedAttempts)

        // 5th wrong attempt triggers 30s cooldown
        state = PinAttemptLimiter.recordFailure(state, baseNow)
        assertEquals(5, state.failedAttempts)
        assertTrue(state.isLockedOut(baseNow + 1_000L))
        assertEquals(29, state.remainingCooldownSeconds(baseNow + 1_000L))
        assertFalse(state.isLockedOut(baseNow + 31_000L))

        // 6th wrong attempt doubles cooldown to 60s
        state = PinAttemptLimiter.recordFailure(state, baseNow + 35_000L)
        assertTrue(state.isLockedOut(baseNow + 35_000L + 59_000L))

        val cleared = PinAttemptLimiter.reset()
        assertEquals(0, cleared.failedAttempts)
        assertFalse(cleared.isLockedOut(baseNow))
    }

    @Test
    fun `AppLockTimeoutPolicy triggers on background 60s or longer and skips short switches`() {
        val t0 = 5_000_000L
        assertFalse(AppLockTimeoutPolicy.shouldLockOnForeground(false, t0, t0 + 120_000L))
        assertFalse(AppLockTimeoutPolicy.shouldLockOnForeground(true, 0L, t0 + 120_000L))
        assertFalse(AppLockTimeoutPolicy.shouldLockOnForeground(true, t0, t0 + 59_999L))
        assertTrue(AppLockTimeoutPolicy.shouldLockOnForeground(true, t0, t0 + 60_000L))
        assertTrue(AppLockTimeoutPolicy.shouldLockOnForeground(true, t0, t0 + 180_000L))
    }

    @Test
    fun `ContentSafetyFilter Kids Profile keeps family and animation while hiding adult and mature genres`() {
        val kidsMovie = Movie(id = "m1", title = "Toy Adventure", genres = listOf("Animation", "Family"), adult = false)
        val darkAnime = Movie(id = "m2", title = "Blood Night", genres = listOf("Animation", "Horror"), adult = false)
        val thriller = Movie(id = "m3", title = "Silent Clue", genres = listOf("Thriller", "Crime"), adult = false)
        val adultMovie = Movie(id = "m4", title = "Late Club", genres = listOf("Romance"), adult = true)

        assertTrue(ContentSafetyFilter.shouldShowMovie(kidsMovie, kidsProfileEnabled = true, restrictAdultEnabled = true))
        assertFalse(ContentSafetyFilter.shouldShowMovie(darkAnime, kidsProfileEnabled = true, restrictAdultEnabled = true))
        assertFalse(ContentSafetyFilter.shouldShowMovie(thriller, kidsProfileEnabled = true, restrictAdultEnabled = true))
        assertFalse(ContentSafetyFilter.shouldShowMovie(adultMovie, kidsProfileEnabled = true, restrictAdultEnabled = true))

        val kidsDto = TmdbMediaDto(id = 10L, title = "Family Fun", genreIds = listOf(10751, 16), adult = false)
        val crimeDto = TmdbMediaDto(id = 11L, title = "Mob Boss", genreIds = listOf(80, 18), adult = false)
        assertTrue(ContentSafetyFilter.shouldShowDto(kidsDto, kidsProfileEnabled = true, restrictAdultEnabled = false))
        assertFalse(ContentSafetyFilter.shouldShowDto(crimeDto, kidsProfileEnabled = true, restrictAdultEnabled = false))

        val kidsShow = TvSeries(id = "tv1", title = "Bluey Tales", genres = listOf("Kids", "Family"), adult = false)
        val adultShow = TvSeries(id = "tv2", title = "Explicit Tales", genres = listOf("18+"), adult = false)
        assertTrue(ContentSafetyFilter.shouldShowTv(kidsShow, kidsProfileEnabled = true, restrictAdultEnabled = true))
        assertFalse(ContentSafetyFilter.shouldShowTv(adultShow, kidsProfileEnabled = true, restrictAdultEnabled = true))
    }

    @Test
    fun `ContentSafetyFilter 18+ restriction hides adult titles when active and enables 18+ badge when off`() {
        val adultMovie = Movie(id = "m_adult", title = "Uncut Passion", genres = listOf("Drama"), adult = true)
        val regularMovie = Movie(id = "m_reg", title = "City Lights", genres = listOf("Drama"), adult = false)

        assertFalse(ContentSafetyFilter.shouldShowMovie(adultMovie, kidsProfileEnabled = false, restrictAdultEnabled = true))
        assertTrue(ContentSafetyFilter.shouldShowMovie(regularMovie, kidsProfileEnabled = false, restrictAdultEnabled = true))

        assertTrue(ContentSafetyFilter.shouldShowMovie(adultMovie, kidsProfileEnabled = false, restrictAdultEnabled = false))
        assertTrue(ContentSafetyFilter.shouldShowAdultBadge(isAdultTitle = true, kidsProfileEnabled = false, restrictAdultEnabled = false))
        assertFalse(ContentSafetyFilter.shouldShowAdultBadge(isAdultTitle = true, kidsProfileEnabled = false, restrictAdultEnabled = true))
        assertFalse(ContentSafetyFilter.shouldShowAdultBadge(isAdultTitle = true, kidsProfileEnabled = true, restrictAdultEnabled = false))
    }

    @Test
    fun `ActivePingThrottlePolicy limits lastActiveAt pings to at most once per hour`() {
        val t0 = 10_000_000L
        assertTrue(ActivePingThrottlePolicy.shouldUpdateLastActive(0L, t0))
        assertTrue(ActivePingThrottlePolicy.shouldUpdateLastActive(-1L, t0))
        assertFalse(ActivePingThrottlePolicy.shouldUpdateLastActive(t0, t0 + 1_000L))
        assertFalse(
            ActivePingThrottlePolicy.shouldUpdateLastActive(
                lastPingMs = t0,
                nowMs = t0 + ActivePingThrottlePolicy.ACTIVE_PING_THROTTLE_MS - 1L,
            ),
        )
        assertTrue(
            ActivePingThrottlePolicy.shouldUpdateLastActive(
                lastPingMs = t0,
                nowMs = t0 + ActivePingThrottlePolicy.ACTIVE_PING_THROTTLE_MS,
            ),
        )
    }

    @Test
    fun `fresh profile defaults keep Kids OFF, 18+ Restriction OFF, Private Zone hidden, and normal movies visible`() {
        val defaults = SecurityPreferencesState()
        assertFalse(defaults.kidsProfileEnabled)
        assertFalse(defaults.restrictAdultEnabled)
        assertFalse(defaults.showPrivateZone)

        val noGenresDto = TmdbMediaDto(
            id = 404L,
            title = "Young Adult Journey",
            overview = "A coming-of-age story about adult life in Dhaka.",
            genreIds = emptyList(),
            adult = false,
        )
        val noGenresMovie = Movie(
            id = "m_normal",
            title = "Young Adult Journey",
            overview = "A young adult discovers cinema.",
            genres = emptyList(),
            adult = false,
        )
        assertTrue(
            ContentSafetyFilter.shouldShowDto(
                noGenresDto,
                kidsProfileEnabled = defaults.kidsProfileEnabled,
                restrictAdultEnabled = defaults.restrictAdultEnabled,
            ),
        )
        assertTrue(
            ContentSafetyFilter.shouldShowMovie(
                noGenresMovie,
                kidsProfileEnabled = defaults.kidsProfileEnabled,
                restrictAdultEnabled = defaults.restrictAdultEnabled,
            ),
        )
        // Even if 18+ restriction is turned on, ordinary overview containing "adult" is NOT hidden
        assertTrue(
            ContentSafetyFilter.shouldShowDto(
                noGenresDto,
                kidsProfileEnabled = false,
                restrictAdultEnabled = true,
            ),
        )
        assertTrue(
            ContentSafetyFilter.shouldShowMovie(
                noGenresMovie,
                kidsProfileEnabled = false,
                restrictAdultEnabled = true,
            ),
        )
        // Explicit adult genre or adult film keyword IS still detected
        assertTrue(
            ContentSafetyFilter.isExplicitlyAdult(
                adultFlag = false,
                title = "Midnight",
                overview = "An explicit adult film showcase",
                genres = emptyList(),
            ),
        )
    }

    @Test
    fun `SafetyMigrationPolicy and HomeLayoutPreferences self-heal stuck unpinned defaults once`() {
        assertTrue(
            SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
                hasAdultPin = false,
                restrictAdultEnabled = true,
                alreadyMigrated = false,
            ),
        )
        assertFalse(
            SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
                hasAdultPin = true,
                restrictAdultEnabled = true,
                alreadyMigrated = false,
            ),
        )
        assertFalse(
            SafetyMigrationPolicy.shouldAutoResetAdultRestrictionOnUpgrade(
                hasAdultPin = false,
                restrictAdultEnabled = true,
                alreadyMigrated = true,
            ),
        )

        assertTrue(
            SafetyMigrationPolicy.shouldSelfHealEmptyHome(
                rawMovieCount = 20,
                visibleMovieCount = 0,
                kidsProfileEnabled = true,
                restrictAdultEnabled = false,
                hasKidsPin = false,
                hasAdultPin = false,
                alreadySelfHealed = false,
            ),
        )
        assertFalse(
            SafetyMigrationPolicy.shouldSelfHealEmptyHome(
                rawMovieCount = 20,
                visibleMovieCount = 0,
                kidsProfileEnabled = true,
                restrictAdultEnabled = false,
                hasKidsPin = true,
                hasAdultPin = false,
                alreadySelfHealed = false,
            ),
        )

        assertTrue(HomeLayoutPreferences.hasVisibleCatalogSections(emptySet()))
        assertFalse(
            HomeLayoutPreferences.hasVisibleCatalogSections(
                HomeLayoutPreferences.CATALOG_CONTENT_SECTION_KEYS,
            ),
        )
    }

    @Test
    fun `FanProfileFirestorePayload buildCreateMap satisfies firestore rules schema`() {
        val allowedKeys = setOf(
            "profileId", "ctId", "displayName", "pinHash", "pinSalt", "devices",
            "deviceCount", "watchlistCount", "historyCount", "followedCount",
            "reviewsCount", "cardColor", "avatarId", "authUid", "googleLinked",
            "lastActiveAt", "createdAt", "updatedAt",
        )
        val requiredKeys = setOf(
            "profileId", "displayName", "pinHash", "pinSalt", "devices",
            "watchlistCount", "historyCount", "followedCount", "reviewsCount",
            "createdAt", "updatedAt",
        )
        val payload = FanProfileFirestorePayload.buildCreateMap(
            profileId = "ct-k9m2p4",
            displayName = "Anik Das",
            pinHash = "0123456789abcdef0123456789abcdef",
            pinSalt = "abcdef123456",
            devices = listOf(FanDeviceInfo(deviceId = "dev1", deviceName = "Pixel 8", lastActiveMs = 1_700_000_000_000L)),
            watchlistCount = 0,
            historyCount = 0,
            followedCount = 0,
            googleLinked = false,
            authUid = null,
            cardColor = "deep_red",
            avatarId = "cinema_reel",
            lastActiveAtVal = "SERVER_TS",
            createdAtVal = "SERVER_TS",
            updatedAtVal = "SERVER_TS",
        )
        assertTrue(payload.keys.containsAll(requiredKeys))
        assertTrue(allowedKeys.containsAll(payload.keys))
        assertEquals("CT-K9M2P4", payload["profileId"])
        assertEquals("CT-K9M2P4", payload["ctId"])
        assertFalse(payload.containsKey("authUid"))
        assertEquals(1, payload["deviceCount"])
    }
}
