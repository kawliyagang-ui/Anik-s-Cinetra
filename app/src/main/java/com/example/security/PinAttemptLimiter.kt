package com.example.security

/**
 * Tracks wrong PIN attempts and computes temporary cooldown locks without ever locking out permanently.
 */
data class PinAttemptState(
    val failedAttempts: Int = 0,
    val lockedUntilEpochMs: Long = 0L,
) {
    fun isLockedOut(nowMs: Long = System.currentTimeMillis()): Boolean =
        lockedUntilEpochMs > nowMs

    fun remainingCooldownSeconds(nowMs: Long = System.currentTimeMillis()): Int {
        val diff = lockedUntilEpochMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1000L).toInt()
    }
}

object PinAttemptLimiter {
    const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
    const val INITIAL_COOLDOWN_MS = 30_000L
    const val MAX_COOLDOWN_MS = 5 * 60_000L

    fun recordFailure(current: PinAttemptState, nowMs: Long = System.currentTimeMillis()): PinAttemptState {
        val nextFailures = current.failedAttempts + 1
        if (nextFailures < MAX_ATTEMPTS_BEFORE_COOLDOWN) {
            return current.copy(failedAttempts = nextFailures, lockedUntilEpochMs = 0L)
        }
        val overflowSteps = (nextFailures - MAX_ATTEMPTS_BEFORE_COOLDOWN).coerceIn(0, 4)
        val cooldown = (INITIAL_COOLDOWN_MS shl overflowSteps).coerceAtMost(MAX_COOLDOWN_MS)
        return PinAttemptState(
            failedAttempts = nextFailures,
            lockedUntilEpochMs = nowMs + cooldown,
        )
    }

    fun reset(): PinAttemptState = PinAttemptState(failedAttempts = 0, lockedUntilEpochMs = 0L)
}
