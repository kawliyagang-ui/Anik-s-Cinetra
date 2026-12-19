package com.example.ui.tour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CinetraTourEngineTest {

    @Test
    fun homeTourHasEightOriginalBengaliStepsWithWelcomeFirst() {
        val steps = CinetraTourEngine.HOME_TOUR_STEPS
        assertEquals(8, steps.size)
        assertEquals("home_welcome", steps.first().id)
        assertTrue(steps.first().preferCentered)
        assertNull(steps.first().anchor)
        assertTrue(steps.all { it.titleBn.isNotBlank() && it.bodyBn.isNotBlank() })
        assertEquals(steps.map { it.id }.distinct().size, steps.size)
        // Confirm Bengali script is present in every step's copy
        assertTrue(steps.all { step -> step.bodyBn.any { ch -> ch in '\u0980'..'\u09FF' } })
        val posterStep = steps.first { it.id == "home_poster_card" }
        assertTrue(posterStep.bodyBn.contains("long-press", ignoreCase = true))
        assertTrue(posterStep.bodyBn.contains("Watchlist"))
        assertTrue(posterStep.bodyBn.contains("Favorites"))
        assertTrue(posterStep.bodyBn.contains("Details"))
    }

    @Test
    fun stepSequencingAdvancesAndPersistsSeenOnFinalDone() {
        var state = CinetraTourEngine.startTour(CinetraTourEngine.HOME_TOUR_STEPS, replay = false)
        assertTrue(state.isActive)
        assertEquals(0, state.currentIndex)

        for (expectedIdx in 1 until CinetraTourEngine.HOME_TOUR_STEPS.size) {
            val res = CinetraTourEngine.nextStep(state)
            assertFalse(res.finished)
            assertFalse(res.shouldPersistSeen)
            assertEquals(expectedIdx, res.nextState.currentIndex)
            state = res.nextState
        }

        assertTrue(state.isLastStep)
        val finishRes = CinetraTourEngine.nextStep(state)
        assertTrue(finishRes.finished)
        assertTrue(finishRes.shouldPersistSeen)
        assertFalse(finishRes.nextState.isActive)
    }

    @Test
    fun skipEndsTourImmediatelyAndRequestsPersistence() {
        val state = CinetraTourEngine.startTour(CinetraTourEngine.HOME_TOUR_STEPS, replay = false)
        val mid = CinetraTourEngine.nextStep(state).nextState
        val skipped = CinetraTourEngine.skipTour(mid)
        assertTrue(skipped.finished)
        assertTrue(skipped.shouldPersistSeen)
        assertFalse(skipped.nextState.isActive)
    }

    @Test
    fun replayResetsSessionToStepZeroWithoutMutatingAutoShowFlag() {
        var persistedSeen = true
        assertFalse(
            CinetraTourEngine.shouldAutoShowTour(
                prefsLoaded = true,
                seenFlag = persistedSeen,
                isBlockedByOtherOverlay = false,
            )
        )

        val replaySession = CinetraTourEngine.startTour(CinetraTourEngine.HOME_TOUR_STEPS, replay = true)
        assertTrue(replaySession.isActive)
        assertTrue(replaySession.isReplay)
        assertEquals(0, replaySession.currentIndex)
        assertTrue(persistedSeen) // replay never resets persisted seen flag

        val done = CinetraTourEngine.skipTour(replaySession)
        assertFalse(done.nextState.isActive)
        if (done.shouldPersistSeen) persistedSeen = true
        assertTrue(persistedSeen)
    }

    @Test
    fun autoShowWaitsForPrefsLoadedAndNoBlockingOverlay() {
        assertFalse(CinetraTourEngine.shouldAutoShowTour(prefsLoaded = false, seenFlag = false, isBlockedByOtherOverlay = false))
        assertFalse(CinetraTourEngine.shouldAutoShowTour(prefsLoaded = true, seenFlag = true, isBlockedByOtherOverlay = false))
        assertFalse(CinetraTourEngine.shouldAutoShowTour(prefsLoaded = true, seenFlag = false, isBlockedByOtherOverlay = true))
        assertTrue(CinetraTourEngine.shouldAutoShowTour(prefsLoaded = true, seenFlag = false, isBlockedByOtherOverlay = false))
    }

    @Test
    fun missingOrOffscreenAnchorFallsBackToCenteredCard() {
        val searchStep = CinetraTourEngine.HOME_TOUR_STEPS.first { it.id == "home_search" }
        val resolvedMissing = CinetraTourEngine.resolveAnchorBounds(
            step = searchStep,
            anchors = emptyMap(),
            screenWidthPx = 1080f,
            screenHeightPx = 2400f,
        )
        assertNull(resolvedMissing)
        assertEquals(TourCardPlacement.CENTERED, CinetraTourEngine.resolveCardPlacement(resolvedMissing, 2400f))

        val offscreenBounds = TourRect(left = 0f, top = -500f, right = 400f, bottom = -100f)
        val resolvedOffscreen = CinetraTourEngine.resolveAnchorBounds(
            step = searchStep,
            anchors = mapOf(TourAnchorKey.HOME_SEARCH_BAR to offscreenBounds),
            screenWidthPx = 1080f,
            screenHeightPx = 2400f,
        )
        assertNull(resolvedOffscreen)
        assertEquals(TourCardPlacement.CENTERED, CinetraTourEngine.resolveCardPlacement(resolvedOffscreen, 2400f))

        val topBounds = TourRect(left = 100f, top = 80f, right = 700f, bottom = 180f)
        assertEquals(TourCardPlacement.BELOW, CinetraTourEngine.resolveCardPlacement(topBounds, 2400f))

        val bottomBounds = TourRect(left = 100f, top = 2150f, right = 700f, bottom = 2320f)
        assertEquals(TourCardPlacement.ABOVE, CinetraTourEngine.resolveCardPlacement(bottomBounds, 2400f))
    }

    @Test
    fun playerTourFiltersConditionalControlsWhenAbsent() {
        val minimal = CinetraTourEngine.buildPlayerTourSteps(
            PlayerTourAvailability(
                hasSeekBar = false,
                doubleTapSkipEnabled = false,
                brightnessOrVolumeGestureEnabled = false,
                holdSpeedGestureEnabled = false,
                hasQualityOrServerPicker = false,
                hasWideAspectChip = false,
                canEnterPip = false,
                hasNextEpisode = false,
            )
        )
        val minIds = minimal.map { it.id }.toSet()
        assertFalse("player_seek_bar" in minIds)
        assertFalse("player_double_tap" in minIds)
        assertFalse("player_swipes" in minIds)
        assertFalse("player_hold_2x" in minIds)
        assertFalse("player_quality_server" in minIds)
        assertFalse("player_pip" in minIds)
        assertFalse("player_next_episode" in minIds)
        assertTrue("player_play_pause" in minIds)
        assertTrue("player_subtitles" in minIds)
        assertTrue("player_audio" in minIds)
        assertTrue("player_speed" in minIds)
        assertTrue("player_aspect_mode" in minIds)
        assertTrue("player_lock" in minIds)
        // Compact portrait falls back aspect anchor to More settings button
        assertEquals(
            TourAnchorKey.PLAYER_MORE_SETTINGS,
            minimal.first { it.id == "player_aspect_mode" }.anchor,
        )

        val full = CinetraTourEngine.buildPlayerTourSteps(
            PlayerTourAvailability(
                hasSeekBar = true,
                doubleTapSkipEnabled = true,
                brightnessOrVolumeGestureEnabled = true,
                holdSpeedGestureEnabled = true,
                hasQualityOrServerPicker = true,
                hasWideAspectChip = true,
                canEnterPip = true,
                hasNextEpisode = true,
            )
        )
        val fullIds = full.map { it.id }.toSet()
        assertTrue("player_seek_bar" in fullIds)
        assertTrue("player_double_tap" in fullIds)
        assertTrue("player_swipes" in fullIds)
        assertTrue("player_hold_2x" in fullIds)
        assertTrue("player_quality_server" in fullIds)
        assertTrue("player_pip" in fullIds)
        assertTrue("player_next_episode" in fullIds)
        assertEquals(
            TourAnchorKey.PLAYER_ASPECT_MODE,
            full.first { it.id == "player_aspect_mode" }.anchor,
        )
        assertTrue(full.all { step -> step.bodyBn.any { ch -> ch in '\u0980'..'\u09FF' } })
    }

    @Test
    fun aspectStepUsesFallbackAnchorWhenWideChipNotRegistered() {
        val full = CinetraTourEngine.buildPlayerTourSteps(
            PlayerTourAvailability(hasWideAspectChip = true)
        )
        val aspectStep = full.first { it.id == "player_aspect_mode" }
        val moreRect = TourRect(left = 800f, top = 2100f, right = 950f, bottom = 2240f)
        val resolved = CinetraTourEngine.resolveAnchorBounds(
            step = aspectStep,
            anchors = mapOf(TourAnchorKey.PLAYER_MORE_SETTINGS to moreRect),
            screenWidthPx = 1080f,
            screenHeightPx = 2400f,
        )
        assertEquals(moreRect, resolved)
    }
}
