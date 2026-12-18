package com.example.settings

import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.TvSeries
import com.example.data.DetailsLayoutPreferences
import com.example.data.DetailsSectionKey
import com.example.data.TvDefaultTab
import com.example.security.ContentSafetyFilter
import com.example.security.PinSecurityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndPrivateZonePolicyTest {

    @Test
    fun `SettingsMainTab exposes exactly 4 tabs in expected order`() {
        assertEquals(
            listOf(
                SettingsMainTab.PROFILE,
                SettingsMainTab.PLAYER,
                SettingsMainTab.DOWNLOADS,
                SettingsMainTab.APP,
            ),
            SettingsMainTab.entries,
        )
    }

    @Test
    fun `SettingsInventory covers all 4 tabs with unique keys and non-empty groups`() {
        val grouped = SettingsInventory.tabMapping.entries.groupBy { it.value }
        SettingsMainTab.entries.forEach { tab ->
            assertTrue("Tab ${tab.title} must contain settings entries", (grouped[tab]?.size ?: 0) >= 5)
        }
        assertTrue(SettingsInventory.tabMapping.containsKey("fan_card_export_png"))
        assertTrue(SettingsInventory.tabMapping.containsKey("player_gestures_pinch_zoom"))
        assertTrue(SettingsInventory.tabMapping.containsKey("downloads_connections_per_file"))
        assertTrue(SettingsInventory.tabMapping.containsKey("app_private_zone_toggle"))
        assertTrue(SettingsInventory.tabMapping.containsKey("app_details_layout"))
        assertTrue(SettingsInventory.tabMapping.containsKey("app_compact_chips"))
        assertTrue(SettingsInventory.tabMapping.containsKey("app_tour"))
    }

    @Test
    fun `DetailsLayoutPreferences normalizes section order and omits hidden sections`() {
        val normalized = DetailsLayoutPreferences.normalizeOrder(
            listOf("similar", "overview", "similar", "non_existent"),
        )
        assertEquals(DetailsSectionKey.CANONICAL_ORDER.size, normalized.size)
        assertEquals("similar", normalized[0])
        assertEquals("overview", normalized[1])
        assertTrue(normalized.containsAll(DetailsSectionKey.CANONICAL_ORDER))

        val prefs = DetailsLayoutPreferences(
            sectionOrder = listOf("actions", "overview", "content", "reviews", "similar"),
            hiddenSections = setOf("reviews", "similar"),
            defaultTvFirstTab = TvDefaultTab.EPISODES,
        )
        assertEquals(listOf("actions", "overview", "content"), prefs.orderedVisibleKeys())
        assertEquals(TvDefaultTab.EPISODES, prefs.defaultTvFirstTab)
    }

    @Test
    fun `Private Zone availability is strictly hidden when Kids Profile is active`() {
        assertFalse(ContentSafetyFilter.isPrivateZoneAvailable(showPrivateZone = false, kidsProfileEnabled = false))
        assertTrue(ContentSafetyFilter.isPrivateZoneAvailable(showPrivateZone = true, kidsProfileEnabled = false))
        assertFalse(ContentSafetyFilter.isPrivateZoneAvailable(showPrivateZone = true, kidsProfileEnabled = true))

        val adultMovie = Movie(id = "a1", title = "After Dark", adult = true)
        val familyMovie = Movie(id = "f1", title = "Sunny Park", adult = false)
        assertTrue(ContentSafetyFilter.shouldShowInPrivateZoneMovie(adultMovie, showPrivateZone = true, kidsProfileEnabled = false))
        assertFalse(ContentSafetyFilter.shouldShowInPrivateZoneMovie(familyMovie, showPrivateZone = true, kidsProfileEnabled = false))
        assertFalse(ContentSafetyFilter.shouldShowInPrivateZoneMovie(adultMovie, showPrivateZone = true, kidsProfileEnabled = true))

        val adultTv = TvSeries(id = "t1", title = "Midnight Stories", genres = listOf("18+"), adult = false)
        assertTrue(ContentSafetyFilter.shouldShowInPrivateZoneTv(adultTv, showPrivateZone = true, kidsProfileEnabled = false))
        assertFalse(ContentSafetyFilter.shouldShowInPrivateZoneTv(adultTv, showPrivateZone = false, kidsProfileEnabled = false))
    }

    @Test
    fun `PinSecurityHelper validates Private Zone 4-digit PINs properly`() {
        assertTrue(PinSecurityHelper.isValidFourDigitPin("1357"))
        assertFalse(PinSecurityHelper.isValidFourDigitPin("135"))
        assertFalse(PinSecurityHelper.isValidFourDigitPin("13579"))
        assertFalse(PinSecurityHelper.isValidFourDigitPin("13a7"))
    }
}
