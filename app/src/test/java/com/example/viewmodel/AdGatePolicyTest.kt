package com.example.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdGatePolicyTest {

    private val smartLink = "https://asiafilm.org/4/fe7707bd3faaa9e35189072213d68c79"

    @Test
    fun `fresh install with zero unlock timestamp triggers gate only when online on details entry`() {
        val result = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = true,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertTrue(result.requiresGate)
        assertEquals(smartLink, result.smartLinkUrl)
    }

    @Test
    fun `watch now and download never trigger ad gate even when online enabled and locked`() {
        val watchNowResult = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = true,
            surface = AdGateSurface.WATCH_NOW,
        )
        assertFalse(watchNowResult.requiresGate)
        assertEquals("", watchNowResult.smartLinkUrl)

        val downloadResult = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = true,
            surface = AdGateSurface.DOWNLOAD,
        )
        assertFalse(downloadResult.requiresGate)
        assertEquals("", downloadResult.smartLinkUrl)
    }

    @Test
    fun `offline device never triggers ad gate on details entry`() {
        val offlineResult = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = false,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertFalse(offlineResult.requiresGate)
        assertEquals("", offlineResult.smartLinkUrl)
    }

    @Test
    fun `active 6 hour unlock window bypasses details gate until expiry`() {
        val now = 1_700_000_000_000L
        val unlockUntil = now + AdGatePolicy.UNLOCK_WINDOW_MS
        val lockedBeforeExpiry = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = unlockUntil,
            nowMs = now + 60_000L,
            isOnline = true,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertFalse(lockedBeforeExpiry.requiresGate)
        assertEquals("", lockedBeforeExpiry.smartLinkUrl)

        val lockedAfterExpiry = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = true,
            unlockUntilMs = unlockUntil,
            nowMs = unlockUntil + 1L,
            isOnline = true,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertTrue(lockedAfterExpiry.requiresGate)
        assertEquals(smartLink, lockedAfterExpiry.smartLinkUrl)
    }

    @Test
    fun `disabled gate or blank link does not trigger details gate`() {
        val disabled = AdGatePolicy.evaluate(
            adSmartLink = smartLink,
            adGateEnabled = false,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = true,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertFalse(disabled.requiresGate)

        val blankLink = AdGatePolicy.evaluate(
            adSmartLink = "   ",
            adGateEnabled = true,
            unlockUntilMs = 0L,
            nowMs = 1_700_000_000_000L,
            isOnline = true,
            surface = AdGateSurface.DETAILS_ENTRY,
        )
        assertFalse(blankLink.requiresGate)
    }
}
