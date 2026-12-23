package com.example.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTopShortcutsLogicTest {

    @Test
    fun `primary shortcuts preserve exact 4-tile order, labels, tags, and badges`() {
        val items = HomeTopShortcutsLogic.primaryShortcuts()
        assertEquals(
            listOf(
                HomePrimaryShortcutAction.MOVIE,
                HomePrimaryShortcutAction.TV,
                HomePrimaryShortcutAction.ANIME,
                HomePrimaryShortcutAction.LIVE_SPORTS,
            ),
            items.map { it.action },
        )
        assertEquals(
            listOf("Movie", "TV", "Anime", "Live Sports"),
            items.map { it.label },
        )
        assertEquals(
            listOf("home_movie_chip", "home_tv_chip", "home_anime_chip", "home_live_sports_chip"),
            items.map { it.testTag },
        )
        assertNull(items[0].badgeText)
        assertFalse(items[0].hasLiveDot)
        assertNull(items[1].badgeText)
        assertFalse(items[1].hasLiveDot)
        assertNull(items[2].badgeText)
        assertFalse(items[2].hasLiveDot)
        assertEquals("LIVE", items[3].badgeText)
        assertTrue(items[3].hasLiveDot)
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
            onOpenMoviesBrowse = { invoked += "movies_browse" },
            onOpenTvBrowse = { invoked += "tv_browse" },
            onOpenAnimeBrowse = { invoked += "anime_browse" },
            onOpenLiveSports = { invoked += "live_sports" },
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
                "movies_browse",
                "tv_browse",
                "anime_browse",
                "live_sports",
                "customize_home",
                "website",
                "private_zone",
            ),
            invoked,
        )
    }
}
