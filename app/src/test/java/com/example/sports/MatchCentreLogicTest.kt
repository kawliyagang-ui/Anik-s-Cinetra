package com.example.sports

import com.cinetra.shared.model.LiveSportsChannel
import com.cinetra.shared.model.SportsMatchFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MatchCentreLogicTest {

    private fun epochDhaka(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun resolveFixtures_categorizesLiveTodayUpcomingAndChannelMatching() {
        val now = epochDhaka(2026, Calendar.DECEMBER, 20, 18, 0)
        val liveStart = epochDhaka(2026, Calendar.DECEMBER, 20, 17, 0)
        val liveEnd = epochDhaka(2026, Calendar.DECEMBER, 20, 20, 0)
        val todayLater = epochDhaka(2026, Calendar.DECEMBER, 20, 21, 30)
        val tomorrow = epochDhaka(2026, Calendar.DECEMBER, 21, 15, 0)

        val channels = listOf(
            LiveSportsChannel(id = "ch_t", name = "T Sports HD", groupTitle = "Cricket", streamUrl = "https://x/t.m3u8"),
        )
        val fixtures = listOf(
            SportsMatchFixture(
                id = "m_live",
                teamA = "Bangladesh",
                teamB = "Sri Lanka",
                competition = "Test Match",
                startTimeEpochMs = liveStart,
                endTimeEpochMs = liveEnd,
                channelHint = "T Sports",
                published = true,
            ),
            SportsMatchFixture(
                id = "m_today_unknown",
                title = "Mystery Derby",
                startTimeEpochMs = todayLater,
                channelHint = "Completely Unknown TV 777",
                published = true,
            ),
            SportsMatchFixture(
                id = "m_tomorrow",
                title = "Future Clash",
                startTimeEpochMs = tomorrow,
                channelHint = "",
                published = true,
            ),
            SportsMatchFixture(
                id = "m_hidden",
                title = "Draft Unpublished",
                startTimeEpochMs = liveStart,
                published = false,
            ),
        )

        val resolved = SportsMatchCentreLogic.resolveFixtures(fixtures, channels, now)
        assertEquals(3, resolved.size) // unpublished filtered out

        val liveTab = SportsMatchCentreLogic.filterForTab(resolved, MatchTab.LIVE_NOW)
        assertEquals(1, liveTab.size)
        assertEquals("m_live", liveTab.first().fixture.id)
        assertEquals("Bangladesh vs Sri Lanka", liveTab.first().displayTitle)
        assertNotNull(liveTab.first().matchedChannel)
        assertFalse(liveTab.first().canSetReminder)

        val todayTab = SportsMatchCentreLogic.filterForTab(resolved, MatchTab.TODAY)
        assertEquals(2, todayTab.size)
        val unknownMatch = todayTab.first { it.fixture.id == "m_today_unknown" }
        assertNull(unknownMatch.matchedChannel) // must NOT guess channel
        assertTrue(unknownMatch.canSetReminder)
        assertTrue(unknownMatch.dhakaStartLabel.contains("9:30 PM BST"))

        val upcomingTab = SportsMatchCentreLogic.filterForTab(resolved, MatchTab.UPCOMING)
        assertEquals(2, upcomingTab.size)
    }

    @Test
    fun reminderTrigger_schedulesBeforeStartOrReturnsNullIfPast() {
        val now = epochDhaka(2026, Calendar.DECEMBER, 20, 18, 0)
        val startFuture = epochDhaka(2026, Calendar.DECEMBER, 20, 20, 0)
        val trigger = SportsMatchCentreLogic.computeReminderTriggerMs(startFuture, now)
        assertNotNull(trigger)
        assertEquals(startFuture - SportsMatchCentreLogic.REMINDER_LEAD_TIME_MS, trigger)

        val startPast = epochDhaka(2026, Calendar.DECEMBER, 20, 17, 0)
        assertNull(SportsMatchCentreLogic.computeReminderTriggerMs(startPast, now))

        val startInTwoMin = now + 2 * 60 * 1000L
        val soonTrigger = SportsMatchCentreLogic.computeReminderTriggerMs(startInTwoMin, now)
        assertNotNull(soonTrigger)
        assertTrue(soonTrigger!! > now && soonTrigger < startInTwoMin)
    }
}
