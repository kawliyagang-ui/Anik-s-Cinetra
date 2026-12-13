package com.example.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackProgressPolicyTest {

    @Test
    fun `clampSeekTarget clamps below zero, beyond duration, and handles unknown duration`() {
        assertEquals(0L, PlaybackProgressPolicy.clampSeekTarget(-5_000L, 120_000L))
        assertEquals(120_000L, PlaybackProgressPolicy.clampSeekTarget(150_000L, 120_000L))
        assertEquals(45_000L, PlaybackProgressPolicy.clampSeekTarget(45_000L, 120_000L))
        assertEquals(1_200_000L, PlaybackProgressPolicy.clampSeekTarget(1_200_000L, 0L))
        assertEquals(0L, PlaybackProgressPolicy.clampSeekTarget(-100L, 0L))
    }

    @Test
    fun `resolvePositionUpdate ignores stale zero and pre-seek reports while settling`() {
        val seekState = PlaybackProgressPolicy.startSeek(
            targetMs = 1_200_000L, // 20:00
            durationMs = 5_700_000L, // 1:35:00
            nowMs = 10_000L,
        )

        // Engine reports 0ms immediately after seek
        val zeroReport = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 0L,
            isPreparing = false,
            seekState = seekState,
            nowMs = 10_500L,
        )
        assertEquals(1_200_000L, zeroReport.effectivePositionMs)
        assertTrue(zeroReport.nextSeekState.isSettling)
        assertFalse(zeroReport.acceptedEnginePosition)

        // Engine reports stale pre-seek position (2:00)
        val staleReport = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 120_000L,
            isPreparing = false,
            seekState = zeroReport.nextSeekState,
            nowMs = 11_200L,
        )
        assertEquals(1_200_000L, staleReport.effectivePositionMs)
        assertTrue(staleReport.nextSeekState.isSettling)
        assertFalse(staleReport.acceptedEnginePosition)

        // Engine lands within tolerance of target
        val arrivedReport = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 1_199_200L,
            isPreparing = false,
            seekState = staleReport.nextSeekState,
            nowMs = 11_600L,
        )
        assertEquals(1_199_200L, arrivedReport.effectivePositionMs)
        assertFalse(arrivedReport.nextSeekState.isSettling)
        assertTrue(arrivedReport.acceptedEnginePosition)
    }

    @Test
    fun `resolvePositionUpdate keeps target when engine times out reporting zero on non-zero seek`() {
        val seekState = PlaybackProgressPolicy.startSeek(
            targetMs = 600_000L, // 10:00
            durationMs = 3_600_000L,
            nowMs = 1_000L,
        )
        val timedOutZero = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 0L,
            isPreparing = false,
            seekState = seekState,
            nowMs = 5_000L, // > 3500ms timeout
        )
        assertEquals(600_000L, timedOutZero.effectivePositionMs)
        assertFalse(timedOutZero.nextSeekState.isSettling)
        assertFalse(timedOutZero.acceptedEnginePosition)
    }

    @Test
    fun `resolvePositionUpdate accepts explicit seek to start near zero`() {
        val seekState = PlaybackProgressPolicy.startSeek(
            targetMs = 0L,
            durationMs = 3_600_000L,
            nowMs = 2_000L,
        )
        assertTrue(seekState.explicitSeekToStart)
        val settled = PlaybackProgressPolicy.resolvePositionUpdate(
            reportedPositionMs = 400L,
            isPreparing = false,
            seekState = seekState,
            nowMs = 2_300L,
        )
        assertEquals(400L, settled.effectivePositionMs)
        assertFalse(settled.nextSeekState.isSettling)
        assertTrue(settled.acceptedEnginePosition)
    }

    @Test
    fun `resolvePersistDecision protects meaningful saved progress and known duration`() {
        // Transient 0ms during prepare must NOT wipe 20:00 saved progress
        val blocked = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 1_200_000L,
            existingDurationMs = 5_700_000L,
            newPositionMs = 0L,
            newDurationMs = 0L,
            explicitSeekToStart = false,
            completedEvent = false,
        )
        assertFalse(blocked.shouldWrite)
        assertEquals(1_200_000L, blocked.positionToSaveMs)
        assertEquals(5_700_000L, blocked.durationToSaveMs)

        // If duration is newly learned while position is still 0 during prepare, keep pos and save duration
        val learnedDuration = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 1_200_000L,
            existingDurationMs = 0L,
            newPositionMs = 500L,
            newDurationMs = 5_700_000L,
            explicitSeekToStart = false,
            completedEvent = false,
        )
        assertTrue(learnedDuration.shouldWrite)
        assertEquals(1_200_000L, learnedDuration.positionToSaveMs)
        assertEquals(5_700_000L, learnedDuration.durationToSaveMs)

        // Explicit seek to start CAN reset saved progress
        val explicitStart = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 1_200_000L,
            existingDurationMs = 5_700_000L,
            newPositionMs = 0L,
            newDurationMs = 0L,
            explicitSeekToStart = true,
            completedEvent = false,
        )
        assertTrue(explicitStart.shouldWrite)
        assertEquals(0L, explicitStart.positionToSaveMs)
        assertEquals(5_700_000L, explicitStart.durationToSaveMs)
        assertFalse(explicitStart.markedCompleted)

        // Completion event resets progress to 0 and preserves duration
        val completed = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 5_650_000L,
            existingDurationMs = 5_700_000L,
            newPositionMs = 5_700_000L,
            newDurationMs = 0L,
            explicitSeekToStart = false,
            completedEvent = true,
        )
        assertTrue(completed.shouldWrite)
        assertEquals(0L, completed.positionToSaveMs)
        assertEquals(5_700_000L, completed.durationToSaveMs)
        assertTrue(completed.markedCompleted)

        // Manual seek near end with allowNaturalCompletion=false must NOT auto-complete
        val nearEndSeek = PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = 1_200_000L,
            existingDurationMs = 5_700_000L,
            newPositionMs = 5_680_000L,
            newDurationMs = 5_700_000L,
            explicitSeekToStart = false,
            completedEvent = false,
            allowNaturalCompletion = false,
        )
        assertTrue(nearEndSeek.shouldWrite)
        assertEquals(5_680_000L, nearEndSeek.positionToSaveMs)
        assertFalse(nearEndSeek.markedCompleted)
    }

    @Test
    fun `resolveResumePosition handles thresholds, completion reset, rewind, and setting toggle`() {
        val duration = 5_700_000L // 1:35:00
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(3_000L, duration, resumeEnabled = true))
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(5_000L, duration, resumeEnabled = true))
        assertEquals(1_198_000L, PlaybackProgressPolicy.resolveResumePosition(1_200_000L, duration, resumeEnabled = true))
        // >= 95% resets to 0
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition((duration * 0.96f).toLong(), duration, resumeEnabled = true))
        // Final 30s on long movie resets to 0
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(duration - 25_000L, duration, resumeEnabled = true))
        // Short clip (40s) at 20s (50%) must NOT reset just because remaining < 30s
        assertEquals(18_000L, PlaybackProgressPolicy.resolveResumePosition(20_000L, 40_000L, resumeEnabled = true))
        // Resume setting OFF starts at 0
        assertEquals(0L, PlaybackProgressPolicy.resolveResumePosition(1_200_000L, duration, resumeEnabled = false))
    }

    @Test
    fun `display progress and formatting match expected watched, remaining, and percentage`() {
        val watched = 20L * 60L * 1000L // 20:00
        val total = 95L * 60L * 1000L // 1:35:00

        val display = PlaybackProgressPolicy.computeDisplayProgress(watched, total)
        assertTrue(display.hasMeaningfulProgress)
        assertFalse(display.isCompleted)
        assertEquals(75L * 60L * 1000L, display.remainingMs)
        assertEquals(21, display.progressPercent)

        assertEquals(
            "Resume 20:00 / 1:35:00 • 1:15:00 left • 21%",
            PlaybackProgressPolicy.formatCardProgressSummary(watched, total),
        )
        assertEquals(
            "20:00 / 1:35:00 • 1:15:00 left",
            PlaybackProgressPolicy.formatScrubPreview(watched, total),
        )
        assertNull(PlaybackProgressPolicy.formatCardProgressSummary(4_000L, total))
        assertNull(PlaybackProgressPolicy.formatCardProgressSummary(total - 10_000L, total))
    }

    @Test
    fun `buildItemProgressKey isolates movies and each TV episode`() {
        val movieA = PlaybackProgressPolicy.buildItemProgressKey("movie", "dl_1")
        val ep1 = PlaybackProgressPolicy.buildItemProgressKey("episode", "dl_2", seriesId = "tv_99", seasonNumber = 1, episodeNumber = 1)
        val ep2 = PlaybackProgressPolicy.buildItemProgressKey("episode", "dl_3", seriesId = "tv_99", seasonNumber = 1, episodeNumber = 2)
        val s2e1 = PlaybackProgressPolicy.buildItemProgressKey("episode", "dl_4", seriesId = "tv_99", seasonNumber = 2, episodeNumber = 1)

        assertTrue(setOf(movieA, ep1, ep2, s2e1).size == 4)
        assertEquals("ep:tv_99:s1:e1", ep1)
        assertEquals("ep:tv_99:s1:e2", ep2)
    }
}
