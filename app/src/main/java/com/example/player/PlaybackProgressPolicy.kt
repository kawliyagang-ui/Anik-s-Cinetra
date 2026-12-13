package com.example.player

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, testable playback seek coordination and watch-progress persistence policy.
 * Shared across UnifiedVideoController, engine adapters, repositories, and UI screens.
 */
data class SeekCoordinatorState(
    val pendingTargetMs: Long? = null,
    val requestedAtMs: Long = 0L,
    val explicitSeekToStart: Boolean = false,
) {
    val isSettling: Boolean get() = pendingTargetMs != null
}

data class PositionResolution(
    val effectivePositionMs: Long,
    val nextSeekState: SeekCoordinatorState,
    val acceptedEnginePosition: Boolean,
)

data class PersistProgressDecision(
    val shouldWrite: Boolean,
    val positionToSaveMs: Long,
    val durationToSaveMs: Long,
    val markedCompleted: Boolean,
)

data class WatchProgressDisplay(
    val watchedMs: Long,
    val totalMs: Long,
    val remainingMs: Long,
    val progressFraction: Float,
    val progressPercent: Int,
    val hasMeaningfulProgress: Boolean,
    val isCompleted: Boolean,
)

object PlaybackProgressPolicy {
    const val RESUME_MIN_POSITION_MS = 5_000L
    const val RESUME_REWIND_MS = 2_000L
    const val COMPLETION_PERCENT_THRESHOLD = 0.95f
    const val COMPLETION_REMAINING_THRESHOLD_MS = 30_000L
    const val EXPLICIT_START_THRESHOLD_MS = 5_000L
    const val SEEK_ARRIVAL_TOLERANCE_MS = 2_500L
    const val SEEK_SETTLE_TIMEOUT_MS = 3_500L

    fun clampSeekTarget(positionMs: Long, durationMs: Long): Long {
        val nonNegative = positionMs.coerceAtLeast(0L)
        return if (durationMs > 0L) nonNegative.coerceAtMost(durationMs) else nonNegative
    }

    fun startSeek(
        targetMs: Long,
        durationMs: Long,
        nowMs: Long,
    ): SeekCoordinatorState {
        val clamped = clampSeekTarget(targetMs, durationMs)
        return SeekCoordinatorState(
            pendingTargetMs = clamped,
            requestedAtMs = nowMs,
            explicitSeekToStart = clamped <= EXPLICIT_START_THRESHOLD_MS,
        )
    }

    /**
     * Guards UI/saved position against stale pre-seek or transient 0ms engine reports
     * while a seek is settling. Releases the settling lock once the engine reports near
     * the requested target or after [timeoutMs] expires.
     */
    fun resolvePositionUpdate(
        reportedPositionMs: Long,
        isPreparing: Boolean,
        seekState: SeekCoordinatorState,
        nowMs: Long,
        toleranceMs: Long = SEEK_ARRIVAL_TOLERANCE_MS,
        timeoutMs: Long = SEEK_SETTLE_TIMEOUT_MS,
    ): PositionResolution {
        val safeReported = reportedPositionMs.coerceAtLeast(0L)
        val pendingTarget = seekState.pendingTargetMs

        if (pendingTarget != null) {
            val nearTarget = abs(safeReported - pendingTarget) <= toleranceMs
            val timedOut = (nowMs - seekState.requestedAtMs) >= timeoutMs

            if (isPreparing) {
                return PositionResolution(
                    effectivePositionMs = pendingTarget,
                    nextSeekState = seekState,
                    acceptedEnginePosition = false,
                )
            }
            if (nearTarget) {
                return PositionResolution(
                    effectivePositionMs = safeReported,
                    nextSeekState = SeekCoordinatorState(explicitSeekToStart = false),
                    acceptedEnginePosition = true,
                )
            }
            if (!timedOut) {
                return PositionResolution(
                    effectivePositionMs = pendingTarget,
                    nextSeekState = seekState,
                    acceptedEnginePosition = false,
                )
            }
            // Timed out waiting for engine to hit target.
            // If engine fell back to 0 when the user asked for a non-zero seek, keep reporting
            // the target rather than letting a broken report silently wipe progress.
            return if (safeReported <= 1_000L && pendingTarget > EXPLICIT_START_THRESHOLD_MS) {
                PositionResolution(
                    effectivePositionMs = pendingTarget,
                    nextSeekState = SeekCoordinatorState(explicitSeekToStart = false),
                    acceptedEnginePosition = false,
                )
            } else {
                PositionResolution(
                    effectivePositionMs = safeReported,
                    nextSeekState = SeekCoordinatorState(explicitSeekToStart = false),
                    acceptedEnginePosition = true,
                )
            }
        }

        if (isPreparing) {
            return PositionResolution(
                effectivePositionMs = safeReported,
                nextSeekState = seekState,
                acceptedEnginePosition = false,
            )
        }

        return PositionResolution(
            effectivePositionMs = safeReported,
            nextSeekState = seekState,
            acceptedEnginePosition = true,
        )
    }

    /**
     * Unified completion threshold: >=95% of duration or within the final 30 seconds
     * (for items longer than 60s so short clips still use the 95% rule sensibly).
     */
    fun isCompleted(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        val safePos = positionMs.coerceAtLeast(0L)
        if (safePos >= durationMs) return true
        val percent = safePos.toFloat() / durationMs.toFloat()
        if (percent >= COMPLETION_PERCENT_THRESHOLD) return true
        // Only apply the final-30s rule when the item is long enough (> 60s)
        // so short clips aren't prematurely marked completed mid-way.
        if (durationMs > COMPLETION_REMAINING_THRESHOLD_MS * 2L) {
            val remaining = durationMs - safePos
            if (remaining <= COMPLETION_REMAINING_THRESHOLD_MS) return true
        }
        return false
    }

    /**
     * Determines the starting position when reopening an item.
     * - If resume setting is OFF, always starts at 0.
     * - If saved progress is <= 5s, starts at 0.
     * - If saved progress satisfies the completion rule, starts at 0.
     * - Otherwise resumes at saved position minus up to 2s rewind for context.
     */
    fun resolveResumePosition(
        savedPositionMs: Long,
        durationMs: Long,
        resumeEnabled: Boolean,
    ): Long {
        if (!resumeEnabled) return 0L
        if (savedPositionMs <= RESUME_MIN_POSITION_MS) return 0L
        if (durationMs > 0L && isCompleted(savedPositionMs, durationMs)) return 0L
        val withRewind = (savedPositionMs - RESUME_REWIND_MS).coerceAtLeast(0L)
        return if (durationMs > 0L) withRewind.coerceAtMost(durationMs) else withRewind
    }

    /**
     * Guards database writes so meaningful saved progress is never wiped by transient
     * 0 / near-zero values during prepare, buffering, seek settling, fallback, or release.
     * Also guarantees a known positive duration is never overwritten with 0.
     */
    fun resolvePersistDecision(
        existingSavedPositionMs: Long,
        existingDurationMs: Long,
        newPositionMs: Long,
        newDurationMs: Long,
        explicitSeekToStart: Boolean = false,
        completedEvent: Boolean = false,
        allowNaturalCompletion: Boolean = true,
    ): PersistProgressDecision {
        val safeExistingPos = existingSavedPositionMs.coerceAtLeast(0L)
        val safeExistingDur = existingDurationMs.coerceAtLeast(0L)
        val safeNewDur = if (newDurationMs > 0L) newDurationMs else safeExistingDur
        val safeNewPos = clampSeekTarget(newPositionMs, safeNewDur)

        if (completedEvent) {
            return PersistProgressDecision(
                shouldWrite = true,
                positionToSaveMs = 0L,
                durationToSaveMs = safeNewDur,
                markedCompleted = true,
            )
        }

        // Only auto-complete from position when real playback reaches the threshold,
        // not merely because the user sought/scrubbed near the end.
        if (allowNaturalCompletion && safeNewDur > 0L && isCompleted(safeNewPos, safeNewDur)) {
            return PersistProgressDecision(
                shouldWrite = true,
                positionToSaveMs = 0L,
                durationToSaveMs = safeNewDur,
                markedCompleted = true,
            )
        }

        val existingIsMeaningful = safeExistingPos > RESUME_MIN_POSITION_MS
        val newIsNearZero = safeNewPos <= EXPLICIT_START_THRESHOLD_MS

        if (existingIsMeaningful && newIsNearZero && !explicitSeekToStart) {
            // Preserve existing meaningful saved position; still update duration if we just learned it.
            val learnedDuration = safeNewDur > 0L && safeNewDur != safeExistingDur
            return PersistProgressDecision(
                shouldWrite = learnedDuration,
                positionToSaveMs = safeExistingPos,
                durationToSaveMs = safeNewDur,
                markedCompleted = false,
            )
        }

        // Avoid writing a pure no-op (0 pos, 0 dur) when nothing exists yet.
        if (safeNewPos == 0L && safeNewDur == 0L && !explicitSeekToStart) {
            return PersistProgressDecision(
                shouldWrite = false,
                positionToSaveMs = 0L,
                durationToSaveMs = 0L,
                markedCompleted = false,
            )
        }

        return PersistProgressDecision(
            shouldWrite = true,
            positionToSaveMs = safeNewPos,
            durationToSaveMs = safeNewDur,
            markedCompleted = false,
        )
    }

    fun computeDisplayProgress(
        positionMs: Long,
        durationMs: Long,
    ): WatchProgressDisplay {
        val safeDur = durationMs.coerceAtLeast(0L)
        val safePos = clampSeekTarget(positionMs, safeDur)
        val completed = safeDur > 0L && isCompleted(safePos, safeDur)
        val meaningful = safePos > RESUME_MIN_POSITION_MS && !completed
        val fraction = if (safeDur > 0L) (safePos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f
        val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
        val remaining = if (safeDur > 0L) (safeDur - safePos).coerceAtLeast(0L) else 0L
        return WatchProgressDisplay(
            watchedMs = safePos,
            totalMs = safeDur,
            remainingMs = remaining,
            progressFraction = if (completed) 1f else fraction,
            progressPercent = if (completed) 100 else percent,
            hasMeaningfulProgress = meaningful,
            isCompleted = completed,
        )
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSec = ms / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats progress summary for Downloads / Local Library cards.
     * Example: "Resume 20:00 / 1:35:00 • 1:15:00 left • 21%"
     */
    fun formatCardProgressSummary(positionMs: Long, durationMs: Long): String? {
        val info = computeDisplayProgress(positionMs, durationMs)
        if (!info.hasMeaningfulProgress) return null
        return if (info.totalMs > 0L) {
            "Resume ${formatDuration(info.watchedMs)} / ${formatDuration(info.totalMs)} • ${formatDuration(info.remainingMs)} left • ${info.progressPercent}%"
        } else {
            "Resume ${formatDuration(info.watchedMs)}"
        }
    }

    /**
     * Formats scrub preview label shown inside the player timeline HUD.
     * Example: "20:00 / 1:35:00 • 1:15:00 left"
     */
    fun formatScrubPreview(targetMs: Long, durationMs: Long): String {
        val safeDur = durationMs.coerceAtLeast(0L)
        val safeTarget = clampSeekTarget(targetMs, safeDur)
        return if (safeDur > 0L) {
            val remaining = (safeDur - safeTarget).coerceAtLeast(0L)
            "${formatDuration(safeTarget)} / ${formatDuration(safeDur)} • ${formatDuration(remaining)} left"
        } else {
            formatDuration(safeTarget)
        }
    }

    /**
     * Stable per-item progress key so each movie and each TV episode retains its own position.
     */
    fun buildItemProgressKey(
        mediaType: String,
        playbackId: String,
        seriesId: String? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
    ): String {
        return when (mediaType) {
            "episode" -> {
                val safeSeries = seriesId?.takeIf { it.isNotBlank() } ?: playbackId
                if (seasonNumber != null && episodeNumber != null) {
                    "ep:${safeSeries}:s${seasonNumber}:e${episodeNumber}"
                } else {
                    "ep:$playbackId"
                }
            }
            "local" -> "local:$playbackId"
            else -> "movie:$playbackId"
        }
    }
}

/**
 * Snapshot of playback state preserved across automatic fallback and manual engine switching.
 */
data class EngineSwitchSnapshot(
    val positionMs: Long,
    val playWhenReady: Boolean,
    val speed: Float,
    val isMuted: Boolean,
    val scaleMode: VideoScaleMode,
    val audioBoostPercent: Int,
    val audioDelayMs: Long,
    val subtitleDelayMs: Long,
    val audioTrackLabel: String? = null,
    val audioTrackLanguage: String? = null,
    val subtitleDisabled: Boolean = false,
    val subtitleTrackLabel: String? = null,
    val subtitleTrackLanguage: String? = null,
    val subtitleTrackIsExternal: Boolean = false,
)

object EngineSwitchPolicy {
    fun capture(
        uiState: UnifiedPlayerUiState,
        seekState: SeekCoordinatorState,
        playWhenReady: Boolean,
    ): EngineSwitchSnapshot {
        val pos = (seekState.pendingTargetMs ?: uiState.currentPositionMs).coerceAtLeast(0L)
        val clampedPos = PlaybackProgressPolicy.clampSeekTarget(pos, uiState.durationMs)
        val selectedAudio = uiState.audioTracks.firstOrNull { it.isSelected }
        val selectedSub = uiState.subtitleTracks.firstOrNull { it.isSelected }
        val subExplicitlyOff = uiState.subtitleTracks.isNotEmpty() && selectedSub == null
        return EngineSwitchSnapshot(
            positionMs = clampedPos,
            playWhenReady = playWhenReady,
            speed = uiState.normalSpeed.coerceIn(0.25f, 2.0f),
            isMuted = uiState.isMuted,
            scaleMode = uiState.scaleMode,
            audioBoostPercent = uiState.audioBoostPercent.coerceIn(0, 50),
            audioDelayMs = uiState.audioDelayMs,
            subtitleDelayMs = uiState.subtitleDelayMs,
            audioTrackLabel = selectedAudio?.label,
            audioTrackLanguage = selectedAudio?.language,
            subtitleDisabled = subExplicitlyOff,
            subtitleTrackLabel = selectedSub?.label,
            subtitleTrackLanguage = selectedSub?.language,
            subtitleTrackIsExternal = selectedSub?.isExternal == true,
        )
    }

    fun positionWithinTolerance(
        expectedMs: Long,
        actualMs: Long,
        toleranceMs: Long = 2_000L,
    ): Boolean = abs(expectedMs - actualMs) <= toleranceMs
}
