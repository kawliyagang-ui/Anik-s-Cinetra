package com.example.sports

import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.SportsMatchFixture
import com.example.ai.AiChannelMatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class MatchTab(val label: String) {
    LIVE_NOW("Live Now"),
    TODAY("Today"),
    UPCOMING("Upcoming"),
    CHANNEL("Channel"),
}

enum class MatchPhase {
    LIVE,
    UPCOMING,
    FINISHED,
}

data class ResolvedMatchItem(
    val fixture: SportsMatchFixture,
    val phase: MatchPhase,
    val dhakaStartLabel: String,
    val dhakaDateLabel: String,
    val matchedChannel: LiveSportsChannel?,
    val isTodayInDhaka: Boolean,
) {
    val displayTitle: String
        get() = fixture.title.trim().ifBlank {
            listOf(fixture.teamA.trim(), fixture.teamB.trim())
                .filter { it.isNotBlank() }
                .joinToString(" vs ")
                .ifBlank { "Match" }
        }

    val statusLabel: String
        get() = when (phase) {
            MatchPhase.LIVE -> "LIVE"
            MatchPhase.UPCOMING -> "Upcoming"
            MatchPhase.FINISHED -> "Finished"
        }

    val canSetReminder: Boolean
        get() = phase == MatchPhase.UPCOMING && fixture.startTimeEpochMs > 0L
}

/**
 * Pure, JVM-testable logic for Live Sports Match Centre (all times strictly in Asia/Dhaka).
 */
object SportsMatchCentreLogic {
    const val DHAKA_TIMEZONE_ID = "Asia/Dhaka"
    const val DEFAULT_DURATION_MS = 3 * 60 * 60 * 1000L // 3h fallback if endTimeEpochMs omitted
    const val REMINDER_LEAD_TIME_MS = 15 * 60 * 1000L   // 15 minutes before start

    private fun dhakaTz(): TimeZone = TimeZone.getTimeZone(DHAKA_TIMEZONE_ID)

    fun dhakaDateKey(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = dhakaTz() }
        return fmt.format(Date(epochMs))
    }

    fun formatDhakaTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Time TBA"
        val fmt = SimpleDateFormat("h:mm a", Locale.US).apply { timeZone = dhakaTz() }
        return "${fmt.format(Date(epochMs))} BST"
    }

    fun formatDhakaDate(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        val fmt = SimpleDateFormat("EEE, d MMM", Locale.US).apply { timeZone = dhakaTz() }
        return fmt.format(Date(epochMs))
    }

    fun resolvePhase(fixture: SportsMatchFixture, nowMs: Long): MatchPhase {
        val statusHint = fixture.status.trim().lowercase(Locale.ROOT)
        if (statusHint in setOf("live", "in_progress", "ongoing")) return MatchPhase.LIVE
        if (statusHint in setOf("finished", "completed", "ended", "ft")) return MatchPhase.FINISHED
        if (fixture.startTimeEpochMs <= 0L) return MatchPhase.UPCOMING
        val effectiveEnd = if (fixture.endTimeEpochMs > fixture.startTimeEpochMs) {
            fixture.endTimeEpochMs
        } else {
            fixture.startTimeEpochMs + DEFAULT_DURATION_MS
        }
        return when {
            nowMs in fixture.startTimeEpochMs..effectiveEnd -> MatchPhase.LIVE
            nowMs < fixture.startTimeEpochMs -> MatchPhase.UPCOMING
            else -> MatchPhase.FINISHED
        }
    }

    fun resolveFixtures(
        fixtures: List<SportsMatchFixture>,
        publishedChannels: List<LiveSportsChannel>,
        nowMs: Long,
    ): List<ResolvedMatchItem> {
        val todayKey = dhakaDateKey(nowMs)
        return fixtures
            .filter { it.published }
            .map { fixture ->
                val phase = resolvePhase(fixture, nowMs)
                val channel = if (fixture.channelHint.isNotBlank()) {
                    AiChannelMatcher.matchConfident(fixture.channelHint, publishedChannels)
                } else {
                    null
                }
                ResolvedMatchItem(
                    fixture = fixture,
                    phase = phase,
                    dhakaStartLabel = formatDhakaTime(fixture.startTimeEpochMs),
                    dhakaDateLabel = formatDhakaDate(fixture.startTimeEpochMs),
                    matchedChannel = channel,
                    isTodayInDhaka = fixture.startTimeEpochMs > 0L && dhakaDateKey(fixture.startTimeEpochMs) == todayKey,
                )
            }
            .sortedBy { it.fixture.startTimeEpochMs.takeIf { ts -> ts > 0L } ?: Long.MAX_VALUE }
    }

    fun filterForTab(items: List<ResolvedMatchItem>, tab: MatchTab): List<ResolvedMatchItem> = when (tab) {
        MatchTab.LIVE_NOW -> items.filter { it.phase == MatchPhase.LIVE }
        MatchTab.TODAY -> items.filter { it.isTodayInDhaka || it.phase == MatchPhase.LIVE }
        MatchTab.UPCOMING -> items.filter { it.phase == MatchPhase.UPCOMING }
        MatchTab.CHANNEL -> items
    }

    /**
     * Returns trigger epoch millis for a local match reminder, or null if the match already started/passed.
     */
    fun computeReminderTriggerMs(
        startTimeEpochMs: Long,
        nowMs: Long,
        leadTimeMs: Long = REMINDER_LEAD_TIME_MS,
    ): Long? {
        if (startTimeEpochMs <= nowMs) return null
        val trigger = startTimeEpochMs - leadTimeMs
        return when {
            trigger > nowMs + 5_000L -> trigger
            startTimeEpochMs > nowMs + 5_000L -> nowMs + 5_000L
            else -> null
        }
    }
}
