package com.example.ui.tour

/**
 * Logical identifiers for real UI elements highlighted by the Home and Player spotlight tours.
 */
enum class TourAnchorKey {
    // Home Tour anchors
    HOME_SEARCH_BAR,
    HOME_CATEGORIES_ROW,
    HOME_POSTER_CARD,
    HOME_UPDATES_BELL,
    HOME_LIVE_SPORTS_CHIP,
    HOME_BOTTOM_SETTINGS,
    HOME_BOTTOM_DOWNLOADS_BAR,

    // Player Tour anchors
    PLAYER_PLAY_PAUSE,
    PLAYER_SEEK_BAR,
    PLAYER_CENTER_GESTURES,
    PLAYER_SPEED,
    PLAYER_SUBTITLES,
    PLAYER_AUDIO,
    PLAYER_ASPECT_MODE,
    PLAYER_LOCK_SCREEN,
    PLAYER_PIP_BUTTON,
    PLAYER_MORE_SETTINGS,
    PLAYER_NEXT_EPISODE,
}

/**
 * Pure Kotlin bounds representation (window/root pixel coordinates) so tour placement
 * and fallback logic remain fully unit-testable without Android dependencies.
 */
data class TourRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun isValid(): Boolean =
        left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
            width > 4f && height > 4f

    fun isVisibleWithin(screenWidth: Float, screenHeight: Float): Boolean {
        if (!isValid() || screenWidth <= 0f || screenHeight <= 0f) return false
        return right > 0f && bottom > 0f && left < screenWidth && top < screenHeight
    }

    fun inflate(paddingPx: Float): TourRect = TourRect(
        left = left - paddingPx,
        top = top - paddingPx,
        right = right + paddingPx,
        bottom = bottom + paddingPx,
    )
}

enum class TourCardPlacement {
    ABOVE,
    BELOW,
    CENTERED,
}

data class TourStepSpec(
    val id: String,
    val anchor: TourAnchorKey?,
    val fallbackAnchor: TourAnchorKey? = null,
    val titleBn: String,
    val bodyBn: String,
    val preferCentered: Boolean = false,
)

/**
 * Describes which controls/gestures are actually available for the current media and device,
 * so the Player Tour skips absent controls gracefully.
 */
data class PlayerTourAvailability(
    val hasSeekBar: Boolean = true,
    val doubleTapSkipEnabled: Boolean = true,
    val brightnessOrVolumeGestureEnabled: Boolean = true,
    val holdSpeedGestureEnabled: Boolean = true,
    val hasQualityOrServerPicker: Boolean = false,
    val hasWideAspectChip: Boolean = false,
    val canEnterPip: Boolean = false,
    val hasNextEpisode: Boolean = false,
)

/**
 * Immutable state for an active or completed tour session.
 * Replay resets the session index without mutating persisted seen flags.
 */
data class TourSessionState(
    val isActive: Boolean = false,
    val isReplay: Boolean = false,
    val steps: List<TourStepSpec> = emptyList(),
    val currentIndex: Int = 0,
) {
    val currentStep: TourStepSpec?
        get() = if (isActive) steps.getOrNull(currentIndex) else null

    val totalSteps: Int
        get() = steps.size

    val isLastStep: Boolean
        get() = steps.isNotEmpty() && currentIndex >= steps.lastIndex
}

data class TourTransitionResult(
    val nextState: TourSessionState,
    val shouldPersistSeen: Boolean = false,
    val finished: Boolean = false,
)

/**
 * Pure Kotlin engine for Cinetra's original Bengali spotlight tours (Home + Player).
 */
object CinetraTourEngine {

    val HOME_TOUR_STEPS: List<TourStepSpec> = listOf(
        TourStepSpec(
            id = "home_welcome",
            anchor = null,
            titleBn = "Cinetra-তে স্বাগতম!",
            bodyBn = "নতুন মুভি, সিরিজ আর লাইভ স্পোর্টস—সব এক জায়গায়। চলুন এক মিনিটে মূল ফিচারগুলো দেখে নিই।",
            preferCentered = true,
        ),
        TourStepSpec(
            id = "home_search",
            anchor = TourAnchorKey.HOME_SEARCH_BAR,
            titleBn = "স্মার্ট সার্চ (বাংলা ও English)",
            bodyBn = "বাংলা বা ইংরেজি নাম, অভিনেতা কিংবা সাল লিখে মুহূর্তেই পছন্দের মুভি বা সিরিজ খুঁজে নিন।",
        ),
        TourStepSpec(
            id = "home_categories",
            anchor = TourAnchorKey.HOME_CATEGORIES_ROW,
            titleBn = "Categories & Genres",
            bodyBn = "অ্যাকশন, ড্রামা, থ্রিলার বা আপনার পছন্দের জনরা অনুযায়ী সহজেই কন্টেন্ট ব্রাউজ করুন।",
        ),
        TourStepSpec(
            id = "home_poster_card",
            anchor = TourAnchorKey.HOME_POSTER_CARD,
            titleBn = "পোস্টার কার্ড ও Quick Options",
            bodyBn = "ট্যাপ করে ডিটেইলস দেখুন, অথবা পোস্টার কার্ডে চেপে ধরে (long-press) দ্রুত Watchlist, Favorites বা Details বেছে নিন।",
        ),
        TourStepSpec(
            id = "home_updates",
            anchor = TourAnchorKey.HOME_UPDATES_BELL,
            titleBn = "বেল আইকন ও 24H Updates",
            bodyBn = "এখানে ট্যাপ করলে গত ২৪ ঘণ্টার নতুন রিলিজ ও গুরুত্বপূর্ণ সব আপডেট একসাথে দেখতে পাবেন।",
        ),
        TourStepSpec(
            id = "home_live_sports",
            anchor = TourAnchorKey.HOME_LIVE_SPORTS_CHIP,
            titleBn = "Live Sports সেকশন",
            bodyBn = "প্রকাশিত সব লাইভ স্পোর্টস চ্যানেল এক জায়গায় খুঁজে নিয়ে সরাসরি উপভোগ করুন।",
        ),
        TourStepSpec(
            id = "home_fan_card",
            anchor = TourAnchorKey.HOME_BOTTOM_SETTINGS,
            titleBn = "Fan Card ও Profile",
            bodyBn = "Settings-এর Profile ট্যাবে আপনার CT-ID Fan Card, টিয়ার প্রগ্রেস ও ক্লাউড সিঙ্ক পাবেন।",
        ),
        TourStepSpec(
            id = "home_downloads_settings",
            anchor = TourAnchorKey.HOME_BOTTOM_DOWNLOADS_BAR,
            titleBn = "Downloads ও Settings",
            bodyBn = "অফলাইন ডাউনলোড এখানেই থাকবে। চাইলে যেকোনো সময় Settings → App Tour থেকে এই গাইড আবার চালাতে পারবেন।",
        ),
    )

    fun buildPlayerTourSteps(availability: PlayerTourAvailability): List<TourStepSpec> = buildList {
        add(
            TourStepSpec(
                id = "player_play_pause",
                anchor = TourAnchorKey.PLAYER_PLAY_PAUSE,
                titleBn = "Play / Pause কন্ট্রোল",
                bodyBn = "মাঝের বাটনে ট্যাপ করে সহজেই ভিডিও চালু বা বিরতি দিতে পারবেন।",
            )
        )
        if (availability.hasSeekBar) {
            add(
                TourStepSpec(
                    id = "player_seek_bar",
                    anchor = TourAnchorKey.PLAYER_SEEK_BAR,
                    titleBn = "Seek Bar স্ক্রাবিং",
                    bodyBn = "টাইমলাইন ধরে ডানে-বামে টেনে ভিডিওর যেকোনো মুহূর্তে দ্রুত পৌঁছে যান।",
                )
            )
        }
        if (availability.doubleTapSkipEnabled) {
            add(
                TourStepSpec(
                    id = "player_double_tap",
                    anchor = TourAnchorKey.PLAYER_CENTER_GESTURES,
                    titleBn = "Double-Tap ±10s",
                    bodyBn = "স্ক্রিনের বাম বা ডান পাশে ডাবল-ট্যাপ করে দ্রুত ১০ সেকেন্ড পিছিয়ে বা এগিয়ে যান।",
                )
            )
        }
        if (availability.brightnessOrVolumeGestureEnabled) {
            add(
                TourStepSpec(
                    id = "player_swipes",
                    anchor = TourAnchorKey.PLAYER_CENTER_GESTURES,
                    titleBn = "Brightness ও Volume সোয়াইপ",
                    bodyBn = "বাম পাশে উপরে-নিচে টেনে আলো এবং ডান পাশে টেনে সাউন্ড সহজেই নিয়ন্ত্রণ করুন।",
                )
            )
        }
        if (availability.holdSpeedGestureEnabled) {
            add(
                TourStepSpec(
                    id = "player_hold_2x",
                    anchor = TourAnchorKey.PLAYER_CENTER_GESTURES,
                    titleBn = "প্রেস-অ্যান্ড-হোল্ড 2x",
                    bodyBn = "স্ক্রিন চেপে ধরে রাখলে ভিডিও সাময়িকভাবে দ্রুত গতিতে চলবে, ছেড়ে দিলেই স্বাভাবিক হবে।",
                )
            )
        }
        add(
            TourStepSpec(
                id = "player_speed",
                anchor = TourAnchorKey.PLAYER_SPEED,
                titleBn = "Speed কন্ট্রোল",
                bodyBn = "এখান থেকে প্লেব্যাক গতি আপনার পছন্দমতো কমানো বা বাড়ানো যাবে।",
            )
        )
        add(
            TourStepSpec(
                id = "player_subtitles",
                anchor = TourAnchorKey.PLAYER_SUBTITLES,
                titleBn = "Subtitle সেটিংস",
                bodyBn = "সাবটাইটেল ট্র্যাক নির্বাচন, বাংলা সিঙ্ক অ্যাডজাস্ট ও ফন্ট স্টাইল এখান থেকে সাজিয়ে নিন।",
            )
        )
        add(
            TourStepSpec(
                id = "player_audio",
                anchor = TourAnchorKey.PLAYER_AUDIO,
                titleBn = "Audio ট্র্যাক",
                bodyBn = "একাধিক ভাষা থাকলে Audio ট্র্যাক বদলান এবং অডিও ডিলে বা বুস্ট নিয়ন্ত্রণ করুন।",
            )
        )
        if (availability.hasQualityOrServerPicker) {
            add(
                TourStepSpec(
                    id = "player_quality_server",
                    anchor = TourAnchorKey.PLAYER_MORE_SETTINGS,
                    titleBn = "Quality ও Server বাছাই",
                    bodyBn = "মেনু থেকে ভিডিও কোয়ালিটি, Data Saver বা বিকল্প সার্ভার বেছে নিতে পারবেন।",
                )
            )
        }
        add(
            TourStepSpec(
                id = "player_aspect_mode",
                anchor = if (availability.hasWideAspectChip) {
                    TourAnchorKey.PLAYER_ASPECT_MODE
                } else {
                    TourAnchorKey.PLAYER_MORE_SETTINGS
                },
                fallbackAnchor = TourAnchorKey.PLAYER_MORE_SETTINGS,
                titleBn = "Fit / Fill / Stretch",
                bodyBn = "আপনার স্ক্রিনের সাথে মিলিয়ে ভিডিওর আকার Fit, Fill বা Stretch মোডে বদলে নিন।",
            )
        )
        add(
            TourStepSpec(
                id = "player_lock",
                anchor = TourAnchorKey.PLAYER_LOCK_SCREEN,
                titleBn = "Screen Lock",
                bodyBn = "ভুল স্পর্শ এড়াতে কন্ট্রোল লক করে রাখুন; স্ক্রিনে ট্যাপ করলেই আনলক অপশন দেখাবে।",
            )
        )
        if (availability.canEnterPip) {
            add(
                TourStepSpec(
                    id = "player_pip",
                    anchor = TourAnchorKey.PLAYER_PIP_BUTTON,
                    fallbackAnchor = TourAnchorKey.PLAYER_MORE_SETTINGS,
                    titleBn = "PiP ও Background Play",
                    bodyBn = "অন্য অ্যাপ ব্যবহারের সময় ছোট ভাসমান উইন্ডোতে (PiP) ভিডিও চালু রাখুন।",
                )
            )
        }
        if (availability.hasNextEpisode) {
            add(
                TourStepSpec(
                    id = "player_next_episode",
                    anchor = TourAnchorKey.PLAYER_NEXT_EPISODE,
                    titleBn = "Next Episode",
                    bodyBn = "সিরিজ বা প্লেলিস্টের পরবর্তী পর্বে যেতে এক ট্যাপেই Next বাটন ব্যবহার করুন।",
                )
            )
        }
    }

    fun shouldAutoShowTour(
        prefsLoaded: Boolean,
        seenFlag: Boolean,
        isBlockedByOtherOverlay: Boolean,
    ): Boolean = prefsLoaded && !seenFlag && !isBlockedByOtherOverlay

    fun startTour(
        steps: List<TourStepSpec>,
        replay: Boolean,
    ): TourSessionState {
        if (steps.isEmpty()) return TourSessionState(isActive = false)
        return TourSessionState(
            isActive = true,
            isReplay = replay,
            steps = steps,
            currentIndex = 0,
        )
    }

    fun nextStep(state: TourSessionState): TourTransitionResult {
        if (!state.isActive || state.steps.isEmpty()) {
            return TourTransitionResult(nextState = TourSessionState(isActive = false))
        }
        return if (state.isLastStep) {
            TourTransitionResult(
                nextState = TourSessionState(isActive = false),
                shouldPersistSeen = true,
                finished = true,
            )
        } else {
            TourTransitionResult(
                nextState = state.copy(currentIndex = state.currentIndex + 1),
                shouldPersistSeen = false,
                finished = false,
            )
        }
    }

    fun skipTour(state: TourSessionState): TourTransitionResult {
        if (!state.isActive) {
            return TourTransitionResult(nextState = TourSessionState(isActive = false))
        }
        return TourTransitionResult(
            nextState = TourSessionState(isActive = false),
            shouldPersistSeen = true,
            finished = true,
        )
    }

    fun resolveAnchorBounds(
        step: TourStepSpec,
        anchors: Map<TourAnchorKey, TourRect>,
        screenWidthPx: Float,
        screenHeightPx: Float,
    ): TourRect? {
        if (step.preferCentered) return null
        val primary = step.anchor?.let { anchors[it] }
        if (primary != null && primary.isVisibleWithin(screenWidthPx, screenHeightPx)) {
            return primary
        }
        val fallback = step.fallbackAnchor?.let { anchors[it] }
        if (fallback != null && fallback.isVisibleWithin(screenWidthPx, screenHeightPx)) {
            return fallback
        }
        return null
    }

    fun resolveCardPlacement(
        anchorBounds: TourRect?,
        screenHeightPx: Float,
    ): TourCardPlacement {
        if (anchorBounds == null || !anchorBounds.isValid() || screenHeightPx <= 0f) {
            return TourCardPlacement.CENTERED
        }
        val spaceBelow = (screenHeightPx - anchorBounds.bottom).coerceAtLeast(0f)
        val spaceAbove = anchorBounds.top.coerceAtLeast(0f)
        return when {
            spaceBelow >= screenHeightPx * 0.34f -> TourCardPlacement.BELOW
            spaceAbove >= screenHeightPx * 0.30f -> TourCardPlacement.ABOVE
            spaceBelow >= spaceAbove -> TourCardPlacement.BELOW
            else -> TourCardPlacement.ABOVE
        }
    }
}
