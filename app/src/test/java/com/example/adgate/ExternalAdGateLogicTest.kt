package com.example.adgate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAdGateLogicTest {

    private val validHttps = "https://asiafilm.org/4/fe7707bd3faaa9e35189072213d68c79"

    @Test
    fun `isValidHttpUrl accepts only well-formed http and https URLs`() {
        assertTrue(ExternalAdGateLogic.isValidHttpUrl(validHttps))
        assertTrue(ExternalAdGateLogic.isValidHttpUrl("http://example.com/ad?x=1"))
        assertTrue(ExternalAdGateLogic.isValidHttpUrl("  https://example.com  "))

        assertFalse(ExternalAdGateLogic.isValidHttpUrl(""))
        assertFalse(ExternalAdGateLogic.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(ExternalAdGateLogic.isValidHttpUrl("intent://scan/#Intent;end"))
        assertFalse(ExternalAdGateLogic.isValidHttpUrl("file:///etc/passwd"))
        assertFalse(ExternalAdGateLogic.isValidHttpUrl("https://"))
        assertFalse(ExternalAdGateLogic.isValidHttpUrl("https://exa mple.com"))
    }

    @Test
    fun `resolveLaunchPlan prefers Chrome then default browser then none`() {
        assertEquals(BrowserLaunchPlan.CHROME, ExternalAdGateLogic.resolveLaunchPlan(true, true))
        assertEquals(BrowserLaunchPlan.CHROME, ExternalAdGateLogic.resolveLaunchPlan(true, false))
        assertEquals(BrowserLaunchPlan.DEFAULT_BROWSER, ExternalAdGateLogic.resolveLaunchPlan(false, true))
        assertEquals(BrowserLaunchPlan.NONE, ExternalAdGateLogic.resolveLaunchPlan(false, false))
    }

    @Test
    fun `10 second wait timing, countdown, progress, and canContinue transitions behave fail-closed`() {
        val base = PendingAdGateState(
            smartLinkUrl = validHttps,
            stage = AdGateStage.NOTICE,
            launchedAtMs = 0L,
            actionType = AdGateActionType.PLAY,
            actionLabel = "Test Movie",
        )
        assertFalse(ExternalAdGateLogic.canContinue(base, nowMs = 99_999L))
        assertEquals(10_000L, ExternalAdGateLogic.remainingWaitMs(0L, 99_999L))

        val launched = ExternalAdGateLogic.onBrowserLaunched(base, nowMs = 1_000_000L)
        assertEquals(AdGateStage.WAITING, launched.stage)
        assertEquals(1_000_000L, launched.launchedAtMs)

        // Returning early at 4.2s shows 6s remaining and blocks Continue
        assertEquals(5_800L, ExternalAdGateLogic.remainingWaitMs(launched.launchedAtMs, 1_004_200L))
        assertEquals(6, ExternalAdGateLogic.remainingWaitSeconds(launched.launchedAtMs, 1_004_200L))
        assertFalse(ExternalAdGateLogic.canContinue(launched, 1_004_200L))

        // Clock jumping backward stays fail-closed
        assertEquals(10_000L, ExternalAdGateLogic.remainingWaitMs(launched.launchedAtMs, 999_000L))
        assertFalse(ExternalAdGateLogic.canContinue(launched, 999_000L))

        // Exactly 10s elapsed enables Continue
        assertEquals(0L, ExternalAdGateLogic.remainingWaitMs(launched.launchedAtMs, 1_010_000L))
        assertEquals(0, ExternalAdGateLogic.remainingWaitSeconds(launched.launchedAtMs, 1_010_000L))
        assertEquals(1f, ExternalAdGateLogic.progressFraction(launched.launchedAtMs, 1_010_000L), 0.001f)
        assertTrue(ExternalAdGateLogic.canContinue(launched, 1_010_000L))

        // Reopening resets timer sensibly
        val reopened = ExternalAdGateLogic.onBrowserLaunched(launched, nowMs = 1_012_000L)
        assertEquals(1_012_000L, reopened.launchedAtMs)
        assertFalse(ExternalAdGateLogic.canContinue(reopened, 1_015_000L))
        assertTrue(ExternalAdGateLogic.canContinue(reopened, 1_022_000L))

        // Launch failure keeps notice/unchanged state and never starts timer
        val failed = ExternalAdGateLogic.onLaunchFailed(base)
        assertEquals(AdGateStage.NOTICE, failed.stage)
        assertEquals(0L, failed.launchedAtMs)

        // Cancel clears pending state
        assertNull(ExternalAdGateLogic.onCancelled())
    }

    @Test
    fun `unlock expiry uses exact 6 hour window`() {
        val now = 1_700_000_000_000L
        assertEquals(6 * 60 * 60 * 1000L, ExternalAdGateLogic.UNLOCK_WINDOW_MS)
        val unlockUntil = ExternalAdGateLogic.computeUnlockUntil(now)
        assertTrue(ExternalAdGateLogic.isUnlockActive(unlockUntil, now + 1000L))
        assertTrue(ExternalAdGateLogic.isUnlockActive(unlockUntil, unlockUntil - 1L))
        assertFalse(ExternalAdGateLogic.isUnlockActive(unlockUntil, unlockUntil))
        assertFalse(ExternalAdGateLogic.isUnlockActive(unlockUntil, unlockUntil + 1L))
    }
}
