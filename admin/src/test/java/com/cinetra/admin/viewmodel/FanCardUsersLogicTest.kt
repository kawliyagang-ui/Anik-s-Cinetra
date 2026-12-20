package com.cinetra.admin.viewmodel

import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanCardUsersLogicTest {

    @Test
    fun `mapRawDocument maps full v1_8_1 profile fields and never retains PIN secrets`() {
        val createdTs = Timestamp(Date(1_700_000_000_000L))
        val activeTs = Timestamp(Date(1_700_086_400_000L))
        val raw = mapOf<String, Any?>(
            "profileId" to "CT-AB12CD",
            "ctId" to "ct-ab12cd",
            "displayName" to "  Anik Hasan  ",
            "pinHash" to "super-secret-pbkdf2-hash",
            "pinSalt" to "super-secret-salt",
            "authUid" to "google-uid-123",
            "googleLinked" to true,
            "deviceCount" to 2L,
            "watchlistCount" to 14L,
            "historyCount" to 9L,
            "followedCount" to 3L,
            "createdAt" to createdTs,
            "lastActiveAt" to activeTs,
            "devices" to listOf(
                mapOf(
                    "deviceId" to "dev-1",
                    "deviceName" to "Redmi Note 12",
                    "lastActiveMs" to 1_700_080_000_000L,
                ),
                mapOf(
                    "deviceId" to "dev-2",
                    "deviceName" to "Pixel 8",
                    "lastActiveMs" to 1_700_086_400_000L,
                ),
            ),
        )

        val mapped = FanCardUsersLogic.mapRawDocument(docId = "CT-AB12CD", raw = raw)

        assertEquals("CT-AB12CD", mapped.docId)
        assertEquals("CT-AB12CD", mapped.ctId)
        assertEquals("Anik Hasan", mapped.displayName)
        assertEquals(1_700_000_000_000L, mapped.createdAtMs)
        assertEquals(1_700_086_400_000L, mapped.lastActiveAtMs)
        assertEquals(2, mapped.deviceCount)
        assertEquals(14, mapped.watchlistCount)
        assertEquals(9, mapped.historyCount)
        assertEquals(3, mapped.followedCount)
        assertTrue(mapped.googleLinked)
        assertEquals(2, mapped.devices.size)
        assertEquals("Redmi Note 12", mapped.devices[0].deviceName)

        val serialized = mapped.toString()
        assertFalse(serialized.contains("super-secret-pbkdf2-hash"))
        assertFalse(serialized.contains("super-secret-salt"))
        assertFalse(serialized.lowercase().contains("pinhash"))
        assertFalse(serialized.lowercase().contains("pinsalt"))
    }

    @Test
    fun `mapRawDocument handles legacy v1_8_0 documents without v1_8_1 fields safely`() {
        val updatedTs = Timestamp(Date(1_700_050_000_000L))
        val raw = mapOf<String, Any?>(
            "profileId" to "CT-LEGACY",
            "displayName" to "Legacy Fan",
            "updatedAt" to updatedTs,
            "devices" to listOf(
                mapOf(
                    "deviceId" to "legacy-1",
                    "deviceName" to "",
                    "lastActiveMs" to 1_700_040_000_000L,
                ),
            ),
        )

        val mapped = FanCardUsersLogic.mapRawDocument(docId = "CT-LEGACY", raw = raw)

        assertEquals("CT-LEGACY", mapped.ctId)
        assertEquals("Legacy Fan", mapped.displayName)
        assertNull(mapped.createdAtMs)
        assertEquals(1_700_050_000_000L, mapped.lastActiveAtMs)
        assertEquals(1, mapped.deviceCount)
        assertNull(mapped.watchlistCount)
        assertNull(mapped.historyCount)
        assertNull(mapped.followedCount)
        assertFalse(mapped.googleLinked)
        assertEquals("Android Device", mapped.devices.single().deviceName)
    }

    @Test
    fun `mapRawDocument handles completely sparse or malformed document with dashes and no crashes`() {
        val raw = mapOf<String, Any?>(
            "displayName" to "   ",
            "deviceCount" to "invalid-not-number",
            "watchlistCount" to -5,
            "createdAt" to "not-a-timestamp",
            "devices" to "not-a-list",
        )

        val mapped = FanCardUsersLogic.mapRawDocument(docId = "CT-SPARSE", raw = raw)

        assertEquals("—", mapped.displayName)
        assertEquals("CT-SPARSE", mapped.ctId)
        assertNull(mapped.createdAtMs)
        assertNull(mapped.lastActiveAtMs)
        assertNull(mapped.deviceCount)
        assertEquals("—", FanCardUsersLogic.formatCountOrDash(mapped.deviceCount))
        assertEquals(0, mapped.watchlistCount)
        assertNull(mapped.historyCount)
        assertNull(mapped.followedCount)
        assertFalse(mapped.googleLinked)
        assertTrue(mapped.devices.isEmpty())
        assertEquals("—", FanCardUsersLogic.formatTimestampOrDash(mapped.createdAtMs))
        assertEquals("—", FanCardUsersLogic.formatCountOrDash(mapped.historyCount))

        val malformedList = FanCardUsersLogic.mapRawDocument(
            docId = "CT-LIST",
            raw = mapOf("devices" to listOf("malformed-entry")),
        )
        assertEquals(0, malformedList.deviceCount)
        assertTrue(malformedList.devices.isEmpty())
    }

    @Test
    fun `filterAndSort filters by name or CT-ID and sorts by newest or recently active`() {
        val u1 = AdminFanCardUserItem(
            docId = "CT-AAA111",
            displayName = "Zara Khan",
            ctId = "CT-AAA111",
            createdAtMs = 300_000L,
            lastActiveAtMs = 100_000L,
            deviceCount = 1,
            watchlistCount = 2,
            historyCount = 1,
            followedCount = 0,
            googleLinked = false,
            devices = emptyList(),
        )
        val u2 = AdminFanCardUserItem(
            docId = "CT-BBB222",
            displayName = "Arif Rahman",
            ctId = "CT-BBB222",
            createdAtMs = 100_000L,
            lastActiveAtMs = 500_000L,
            deviceCount = 2,
            watchlistCount = 5,
            historyCount = 4,
            followedCount = 2,
            googleLinked = true,
            devices = emptyList(),
        )
        val u3 = AdminFanCardUserItem(
            docId = "CT-CCC333",
            displayName = "—",
            ctId = "CT-CCC333",
            createdAtMs = null,
            lastActiveAtMs = null,
            deviceCount = null,
            watchlistCount = null,
            historyCount = null,
            followedCount = null,
            googleLinked = false,
            devices = emptyList(),
        )

        val list = listOf(u3, u2, u1)

        val newest = FanCardUsersLogic.filterAndSort(list, query = "", sortOrder = FanCardUserSortOrder.NEWEST_FIRST)
        assertEquals(listOf("CT-AAA111", "CT-BBB222", "CT-CCC333"), newest.map { it.ctId })

        val active = FanCardUsersLogic.filterAndSort(list, query = "", sortOrder = FanCardUserSortOrder.RECENTLY_ACTIVE)
        assertEquals(listOf("CT-BBB222", "CT-AAA111", "CT-CCC333"), active.map { it.ctId })

        val byName = FanCardUsersLogic.filterAndSort(list, query = "  arif ", sortOrder = FanCardUserSortOrder.NEWEST_FIRST)
        assertEquals(listOf("CT-BBB222"), byName.map { it.ctId })

        val byCtId = FanCardUsersLogic.filterAndSort(list, query = "ccc333", sortOrder = FanCardUserSortOrder.NEWEST_FIRST)
        assertEquals(listOf("CT-CCC333"), byCtId.map { it.ctId })
    }

    @Test
    fun `mapRawDocument and filterAndSort include new Fan Card doc with only ctId and displayName`() {
        val raw = mapOf<String, Any?>(
            "ctId" to "CT-NEW999",
            "displayName" to "Fresh Fan",
        )
        val mapped = FanCardUsersLogic.mapRawDocument(docId = "CT-NEW999", raw = raw)

        assertEquals("CT-NEW999", mapped.ctId)
        assertEquals("Fresh Fan", mapped.displayName)
        assertNull(mapped.createdAtMs)
        assertNull(mapped.lastActiveAtMs)

        val sorted = FanCardUsersLogic.filterAndSort(
            users = listOf(mapped),
            query = "",
            sortOrder = FanCardUserSortOrder.NEWEST_FIRST,
        )
        assertEquals(1, sorted.size)
        assertEquals("CT-NEW999", sorted.single().ctId)

        val searched = FanCardUsersLogic.filterAndSort(
            users = listOf(mapped),
            query = "Fresh",
            sortOrder = FanCardUserSortOrder.RECENTLY_ACTIVE,
        )
        assertEquals(listOf("CT-NEW999"), searched.map { it.ctId })
    }

    // ==========================================
    // FAN USERS LOAD STATE MACHINE TESTS
    // ==========================================

    @Test
    fun `resolveLoadResult on success returns FanUsersUiState Success with users and timestamp`() {
        val u1 = AdminFanCardUserItem(
            docId = "CT-111111",
            displayName = "User One",
            ctId = "CT-111111",
            createdAtMs = 1000L,
            lastActiveAtMs = 2000L,
            deviceCount = 1,
            watchlistCount = 0,
            historyCount = 0,
            followedCount = 0,
            googleLinked = false,
            devices = emptyList(),
        )
        val state = FanCardUsersLogic.resolveLoadResult(
            result = Result.success(listOf(u1)),
            loadedAtMs = 123456789L,
        )

        assertTrue(state is FanUsersUiState.Success)
        val success = state as FanUsersUiState.Success
        assertEquals(1, success.users.size)
        assertEquals("CT-111111", success.users.first().ctId)
        assertEquals(123456789L, success.loadedAtMs)
    }

    @Test
    fun `resolveLoadResult on empty success returns FanUsersUiState Success with empty list not Loading`() {
        val state = FanCardUsersLogic.resolveLoadResult(
            result = Result.success(emptyList()),
            loadedAtMs = 999999L,
        )

        assertFalse(state == FanUsersUiState.Loading)
        assertTrue(state is FanUsersUiState.Success)
        val success = state as FanUsersUiState.Success
        assertTrue(success.users.isEmpty())
    }

    @Test
    fun `resolveLoadResult on timeout failure returns Error with canRetry true and TIMEOUT code`() {
        val state = FanCardUsersLogic.resolveLoadResult(
            result = Result.failure(IllegalStateException("[TIMEOUT] Loading Fan Card users timed out after 15 seconds.")),
        )

        assertFalse(state == FanUsersUiState.Loading)
        assertTrue(state is FanUsersUiState.Error)
        val error = state as FanUsersUiState.Error
        assertTrue(error.canRetry)
        assertEquals("TIMEOUT", error.errorCode)
        assertTrue(error.message.contains("timed out", ignoreCase = true))
    }

    @Test
    fun `resolveLoadResult on permission denied returns Error with canRetry true and PERMISSION_DENIED code`() {
        val state = FanCardUsersLogic.resolveLoadResult(
            result = Result.failure(IllegalStateException("[PERMISSION_DENIED] Missing or insufficient permissions (db=named-db, user=test@example.com)")),
        )

        assertFalse(state == FanUsersUiState.Loading)
        assertTrue(state is FanUsersUiState.Error)
        val error = state as FanUsersUiState.Error
        assertTrue(error.canRetry)
        assertEquals("PERMISSION_DENIED", error.errorCode)
        assertTrue(error.message.contains("PERMISSION_DENIED"))
    }

    @Test
    fun `admin access gate check validates bootstrap email and rejects signed-out or non-admin users`() {
        val signedOut = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = false,
            email = null,
            emailVerified = false,
            hasAdminRecord = false,
        )
        assertNotNull(signedOut)
        assertTrue(signedOut!!.contains("sign in", ignoreCase = true))

        val nonAdmin = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "unauthorized_user@example.com",
            emailVerified = true,
            hasAdminRecord = false,
        )
        assertNotNull(nonAdmin)
        assertTrue(nonAdmin!!.contains("not an authorized admin", ignoreCase = true))

        val verifiedBootstrap = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "admincinetra@gmail.com",
            emailVerified = true,
            hasAdminRecord = false,
        )
        assertNull(verifiedBootstrap)

        val unverifiedBootstrap = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "admincinetra@gmail.com",
            emailVerified = false,
            hasAdminRecord = false,
        )
        assertNotNull(unverifiedBootstrap)
        assertTrue(unverifiedBootstrap!!.contains("not verified", ignoreCase = true))

        val activeAdminDoc = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "custom_admin@example.com",
            emailVerified = false,
            hasAdminRecord = true,
        )
        assertNull(activeAdminDoc)
    }

    @Test
    fun `newestFirst always places missing createdAt last even when lastActiveAtMs is newer`() {
        val olderWithCreated = AdminFanCardUserItem(
            docId = "CT-WITH1",
            displayName = "Created Earlier",
            ctId = "CT-WITH1",
            createdAtMs = 1_700_000_000_000L,
            lastActiveAtMs = 1_700_000_100_000L,
            deviceCount = 1,
            watchlistCount = 0,
            historyCount = 0,
            followedCount = 0,
            googleLinked = false,
            devices = emptyList(),
        )
        val newerWithCreated = AdminFanCardUserItem(
            docId = "CT-WITH2",
            displayName = "Created Newer",
            ctId = "CT-WITH2",
            createdAtMs = 1_700_500_000_000L,
            lastActiveAtMs = 1_700_500_100_000L,
            deviceCount = 1,
            watchlistCount = 0,
            historyCount = 0,
            followedCount = 0,
            googleLinked = true,
            devices = emptyList(),
        )
        val missingCreatedVeryRecentActive = AdminFanCardUserItem(
            docId = "CT-NOCREATE",
            displayName = "No CreatedAt",
            ctId = "CT-NOCREATE",
            createdAtMs = null,
            lastActiveAtMs = 1_800_000_000_000L,
            deviceCount = 1,
            watchlistCount = 0,
            historyCount = 0,
            followedCount = 0,
            googleLinked = false,
            devices = emptyList(),
        )

        val sorted = FanCardUsersLogic.filterAndSort(
            users = listOf(missingCreatedVeryRecentActive, olderWithCreated, newerWithCreated),
            query = "",
            sortOrder = FanCardUserSortOrder.NEWEST_FIRST,
        )
        assertEquals(listOf("CT-WITH2", "CT-WITH1", "CT-NOCREATE"), sorted.map { it.ctId })
    }

    @Test
    fun `formatCountSummary reconciles total vs filtered profile counts accurately`() {
        assertEquals(
            "Total Profiles: 42",
            FanCardUsersLogic.formatCountSummary(totalCount = 42, filteredCount = 42, query = ""),
        )
        assertEquals(
            "Total Profiles: 42",
            FanCardUsersLogic.formatCountSummary(totalCount = 42, filteredCount = 42, query = "   "),
        )
        assertEquals(
            "Showing 3 filtered of 42 total",
            FanCardUsersLogic.formatCountSummary(totalCount = 42, filteredCount = 3, query = "anik"),
        )
        assertEquals(
            "Showing 0 filtered of 42 total",
            FanCardUsersLogic.formatCountSummary(totalCount = 42, filteredCount = 0, query = "none"),
        )
        assertEquals(
            "Showing 5 filtered of 5 total",
            FanCardUsersLogic.formatCountSummary(totalCount = 5, filteredCount = 9, query = "ct"),
        )
    }
}
