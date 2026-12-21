package com.example.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTopShortcutsLogicTest {

    @Test
    fun `primary shortcuts preserve exact 4-tile order, labels, tags, and badges`() {
        val zeroCount = HomeTopShortcutsLogic.primaryShortcuts(unseen24hCount = 0)
        assertEquals(
            listOf(
                HomePrimaryShortcutAction.LIVE_SPORTS,
                HomePrimaryShortcutAction.MATCH_CENTRE,
                HomePrimaryShortcutAction.CINETRA_AI,
                HomePrimaryShortcutAction.UPDATES_24H,
            ),
            zeroCount.map { it.action },
        )
        assertEquals(
            listOf("Live Sports", "Match Centre", "Cinetra AI", "24H Updates"),
            zeroCount.map { it.label },
        )
        assertEquals(
            listOf("home_live_sports_chip", "home_match_centre_chip", "home_ai_assistant_chip", "home_24h_chip"),
            zeroCount.map { it.testTag },
        )
        assertEquals("LIVE", zeroCount[0].badgeText)
        assertTrue(zeroCount[0].hasLiveDot)
        assertNull(zeroCount[1].badgeText)
        assertNull(zeroCount[2].badgeText)
        assertEquals("NEW", zeroCount[3].badgeText)
        assertFalse(zeroCount[3].hasLiveDot)

        val fiveUpdates = HomeTopShortcutsLogic.primaryShortcuts(unseen24hCount = 5)
        assertEquals("5 NEW", fiveUpdates[3].badgeText)

        val cappedUpdates = HomeTopShortcutsLogic.primaryShortcuts(unseen24hCount = 150)
        assertEquals("99 NEW", cappedUpdates[3].badgeText)
    }

    @Test
    fun `safety badge keeps exact Kids Profile and 18+ Hidden label logic`() {
        val kids = HomeTopShortcutsLogic.safetyBadge(kidsProfileEnabled = true, restrictAdultEnabled = true)
        assertEquals(HomeSafetyBadgeKind.KIDS_PROFILE, kids?.kind)
        assertEquals("KIDS PROFILE ON", kids?.label)

        val adultHidden = HomeTopShortcutsLogic.safetyBadge(kidsProfileEnabled = false, restrictAdultEnabled = true)
        assertEquals(HomeSafetyBadgeKind.ADULT_RESTRICTED, adultHidden?.kind)
        assertEquals("18+ HIDDEN", adultHidden?.label)

        val none = HomeTopShortcutsLogic.safetyBadge(kidsProfileEnabled = false, restrictAdultEnabled = false)
        assertNull(none)
    }

    @Test
    fun `secondary shortcuts preserve Customize Home, cinetra_site, and conditional Private Zone`() {
        val withoutPrivate = HomeTopShortcutsLogic.secondaryShortcuts(
            showPrivateZone = false,
            kidsProfileEnabled = false,
        )
        assertEquals(
            listOf("Customize Home", "cinetra.site"),
            withoutPrivate.map { it.label },
        )

        val blockedByKids = HomeTopShortcutsLogic.secondaryShortcuts(
            showPrivateZone = true,
            kidsProfileEnabled = true,
        )
        assertEquals(listOf("Customize Home", "cinetra.site"), blockedByKids.map { it.label })

        val withPrivate = HomeTopShortcutsLogic.secondaryShortcuts(
            showPrivateZone = true,
            kidsProfileEnabled = false,
        )
        assertEquals(
            listOf("Customize Home", "cinetra.site", "Private Zone"),
            withPrivate.map { it.label },
        )
        assertEquals(
            listOf("home_customize_layout_button", "home_visit_website_button", "home_private_zone_chip"),
            withPrivate.map { it.testTag },
        )
    }

    @Test
    fun `primary and secondary dispatchers invoke the exact matching callback once`() {
        val invoked = mutableListOf<String>()
        val callbacks = HomeShortcutCallbacks(
            onOpenLiveSports = { invoked += "live_sports" },
            onOpenMatchCentre = { invoked += "match_centre" },
            onOpenAiChat = { invoked += "ai_chat" },
            onOpenNew24Hours = { invoked += "updates_24h" },
            onOpenHomeLayoutCustomize = { invoked += "customize_home" },
            onVisitWebsite = { invoked += "website" },
            onOpenPrivateZone = { invoked += "private_zone" },
        )

        HomePrimaryShortcutAction.entries.forEach {
            HomeTopShortcutsLogic.dispatchPrimary(it, callbacks)
        }
        HomeSecondaryShortcutAction.entries.forEach {
            HomeTopShortcutsLogic.dispatchSecondary(it, callbacks)
        }

        assertEquals(
            listOf(
                "live_sports",
                "match_centre",
                "ai_chat",
                "updates_24h",
                "customize_home",
                "website",
                "private_zone",
            ),
            invoked,
        )
    }
}
