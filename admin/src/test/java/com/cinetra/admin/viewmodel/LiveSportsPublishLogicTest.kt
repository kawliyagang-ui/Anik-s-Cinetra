package com.cinetra.admin.viewmodel

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSportsPublishLogicTest {

    @Test
    fun `validateAdminSession allows verified bootstrap email or active admin record and rejects others`() {
        assertNull(
            LiveSportsPublishLogic.validateAdminSession(
                isSignedIn = true,
                email = "admincinetra@gmail.com",
                emailVerified = true,
                hasAdminRecord = false,
            )
        )
        assertNull(
            LiveSportsPublishLogic.validateAdminSession(
                isSignedIn = true,
                email = "other@example.com",
                emailVerified = false,
                hasAdminRecord = true,
            )
        )
        val signedOutMsg = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = false,
            email = null,
            emailVerified = false,
            hasAdminRecord = false,
        )
        assertNotNull(signedOutMsg)
        assertTrue(signedOutMsg!!.contains("sign in", ignoreCase = true))

        val unverifiedMsg = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "admincinetra@gmail.com",
            emailVerified = false,
            hasAdminRecord = false,
        )
        assertNotNull(unverifiedMsg)
        assertTrue(unverifiedMsg!!.contains("not verified", ignoreCase = true))

        val nonAdminMsg = LiveSportsPublishLogic.validateAdminSession(
            isSignedIn = true,
            email = "fan@example.com",
            emailVerified = true,
            hasAdminRecord = false,
        )
        assertNotNull(nonAdminMsg)
        assertTrue(nonAdminMsg!!.contains("not an authorized admin", ignoreCase = true))
    }

    @Test
    fun `computeStaleChunkIds returns only leftover chunks beyond new published set`() {
        val existing = listOf("chunk_0", "chunk_1", "chunk_2", "chunk_3", "chunk_4", "chunk_5", "chunk_6", "chunk_7", "legacy_extra")
        val newIds = (0 until 6).map { "chunk_$it" }.toSet()

        val stale = LiveSportsPublishLogic.computeStaleChunkIds(existing, newIds)
        assertEquals(listOf("chunk_6", "chunk_7", "legacy_extra"), stale)

        val noStale = LiveSportsPublishLogic.computeStaleChunkIds(newIds, newIds)
        assertTrue(noStale.isEmpty())
    }

    @Test
    fun `runPublishFlow emits chunk progress and finishes in Success with optimistic config`() = runTest {
        val observedStates = mutableListOf<LiveSportsPublishState>()
        val finalState = LiveSportsPublishLogic.runPublishFlow(
            totalChunks = 6,
            databaseId = "ai-studio-test-db",
            userEmail = "admincinetra@gmail.com",
            onState = { observedStates.add(it) },
            execute = { onProgress ->
                for (i in 1..6) {
                    onProgress(i, 6, "Publishing chunk $i/6...")
                }
                Result.success(
                    LiveSportsPublishOutcome(
                        channelCount = 531,
                        chunksCount = 6,
                        sourceType = "url",
                        staleDeletedCount = 2,
                    )
                )
            },
        )

        assertTrue(finalState is LiveSportsPublishState.Success)
        val success = finalState as LiveSportsPublishState.Success
        assertEquals(531, success.channelCount)
        assertEquals(6, success.chunksCount)
        assertEquals(2, success.staleDeletedCount)

        val publishingStates = observedStates.filterIsInstance<LiveSportsPublishState.Publishing>()
        assertTrue(publishingStates.any { it.currentChunk == 1 && it.totalChunks == 6 })
        assertTrue(publishingStates.any { it.currentChunk == 6 && it.totalChunks == 6 })
        assertTrue(observedStates.last() is LiveSportsPublishState.Success)

        val immediate = LiveSportsPublishLogic.buildOptimisticConfig(
            LiveSportsPublishOutcome(531, 6, "url"),
            nowMillis = 1_700_000_000_000L,
        )
        assertEquals(531, immediate.channelCount)
        assertEquals(6, immediate.chunksCount)
        assertEquals("url", immediate.sourceType)
        assertNotNull(immediate.updatedAt)
    }

    @Test
    fun `runPublishFlow resets state to retryable Error on failure and formats permission denied`() = runTest {
        val observedStates = mutableListOf<LiveSportsPublishState>()
        val permissionMessage = LiveSportsPublishLogic.formatCodeError(
            codeName = "PERMISSION_DENIED",
            rawMessage = "Missing or insufficient permissions.",
            databaseId = "ai-studio-test-db",
            userEmail = "admincinetra@gmail.com",
            phase = "chunk 1/6",
        )
        assertTrue(permissionMessage.contains("[PERMISSION_DENIED]"))
        assertTrue(permissionMessage.contains("admincinetra@gmail.com"))
        assertTrue(permissionMessage.contains("chunk 1/6"))

        val finalState = LiveSportsPublishLogic.runPublishFlow(
            totalChunks = 6,
            databaseId = "ai-studio-test-db",
            userEmail = "admincinetra@gmail.com",
            onState = { observedStates.add(it) },
            execute = { onProgress ->
                onProgress(1, 6, "chunk 1/6")
                Result.failure(IllegalStateException(permissionMessage))
            },
        )

        assertTrue(finalState is LiveSportsPublishState.Error)
        val err = finalState as LiveSportsPublishState.Error
        assertTrue(err.canRetry)
        assertTrue(err.message.contains("PERMISSION_DENIED"))
        assertTrue(err.message.contains("chunk 1/6"))
        assertFalse(observedStates.last() is LiveSportsPublishState.Publishing)
    }

    @Test
    fun `runPublishFlow converts TimeoutCancellationException into retryable timeout Error`() = runTest {
        val observedStates = mutableListOf<LiveSportsPublishState>()

        val finalState = LiveSportsPublishLogic.runPublishFlow(
            totalChunks = 6,
            databaseId = "ai-studio-test-db",
            userEmail = "admincinetra@gmail.com",
            onState = { observedStates.add(it) },
            execute = { onProgress ->
                onProgress(3, 6, "chunk 3/6")
                withTimeout(1L) {
                    kotlinx.coroutines.delay(500L)
                }
                Result.success(LiveSportsPublishOutcome(531, 6, "url"))
            },
        )

        assertTrue(finalState is LiveSportsPublishState.Error)
        val err = finalState as LiveSportsPublishState.Error
        assertTrue(err.canRetry)
        assertTrue(err.message.contains("TIMEOUT"))
        assertTrue(err.message.contains("chunk 3/6"))
        assertFalse(observedStates.last() is LiveSportsPublishState.Publishing)
    }

    @Test
    fun `runPublishFlow rejects empty chunk count immediately without publishing`() = runTest {
        val observed = mutableListOf<LiveSportsPublishState>()
        val result = LiveSportsPublishLogic.runPublishFlow(
            totalChunks = 0,
            databaseId = "ai-studio-test-db",
            userEmail = "admincinetra@gmail.com",
            onState = { observed.add(it) },
            execute = { Result.success(LiveSportsPublishOutcome(0, 0, "file")) },
        )
        assertTrue(result is LiveSportsPublishState.Error)
        assertFalse((result as LiveSportsPublishState.Error).canRetry)
        assertTrue(observed.none { it is LiveSportsPublishState.Publishing })
    }
}
