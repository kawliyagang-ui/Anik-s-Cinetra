package com.cinetra.shared.util

import java.time.LocalDate

/**
 * Enforces Home catalog cache freshness:
 * - Maximum lifetime is 6 hours from fetch time.
 * - Any calendar date change (fetchedDate != todayDate) expires the cache immediately
 *   so stale previous-day content is never served.
 */
object HomeCacheFreshnessPolicy {

    const val MAX_CACHE_AGE_MS: Long = 6L * 60L * 60L * 1000L

    fun isCacheExpired(
        fetchedAtMs: Long,
        fetchedDate: String?,
        nowMs: Long = System.currentTimeMillis(),
        todayDate: String = LocalDate.now().toString(),
    ): Boolean {
        if (fetchedAtMs <= 0L) return true
        val savedDate = fetchedDate?.trim().orEmpty()
        if (savedDate.isEmpty() || savedDate != todayDate) return true
        if (nowMs < fetchedAtMs) return true
        return (nowMs - fetchedAtMs) >= MAX_CACHE_AGE_MS
    }
}
