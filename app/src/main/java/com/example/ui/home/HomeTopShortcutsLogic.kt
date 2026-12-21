package com.example.ui.home

import com.example.security.ContentSafetyFilter

enum class HomePrimaryShortcutAction {
    LIVE_SPORTS,
    MATCH_CENTRE,
    CINETRA_AI,
    UPDATES_24H,
}

enum class HomeSecondaryShortcutAction {
    CUSTOMIZE_HOME,
    WEBSITE,
    PRIVATE_ZONE,
}

enum class HomeSafetyBadgeKind {
    KIDS_PROFILE,
    ADULT_RESTRICTED,
}

data class HomeSafetyBadgeSpec(
    val kind: HomeSafetyBadgeKind,
    val label: String,
    val testTag: String,
)

data class HomePrimaryShortcutSpec(
    val action: HomePrimaryShortcutAction,
    val label: String,
    val badgeText: String?,
    val hasLiveDot: Boolean,
    val testTag: String,
    val contentDescription: String,
)

data class HomeSecondaryShortcutSpec(
    val action: HomeSecondaryShortcutAction,
    val label: String,
    val testTag: String,
)

data class HomeShortcutCallbacks(
    val onOpenLiveSports: () -> Unit,
    val onOpenMatchCentre: () -> Unit,
    val onOpenAiChat: () -> Unit,
    val onOpenNew24Hours: () -> Unit,
    val onOpenHomeLayoutCustomize: () -> Unit,
    val onVisitWebsite: () -> Unit,
    val onOpenPrivateZone: () -> Unit,
)

object HomeTopShortcutsLogic {

    fun format24hBadge(unseen24hCount: Int): String {
        val safeCount = unseen24hCount.coerceAtLeast(0)
        return if (safeCount > 0) {
            "${safeCount.coerceAtMost(99)} NEW"
        } else {
            "NEW"
        }
    }

    fun primaryShortcuts(unseen24hCount: Int): List<HomePrimaryShortcutSpec> {
        val badge24h = format24hBadge(unseen24hCount)
        return listOf(
            HomePrimaryShortcutSpec(
                action = HomePrimaryShortcutAction.LIVE_SPORTS,
                label = "Live Sports",
                badgeText = "LIVE",
                hasLiveDot = true,
                testTag = "home_live_sports_chip",
                contentDescription = "Live Sports",
            ),
            HomePrimaryShortcutSpec(
                action = HomePrimaryShortcutAction.MATCH_CENTRE,
                label = "Match Centre",
                badgeText = null,
                hasLiveDot = false,
                testTag = "home_match_centre_chip",
                contentDescription = "Match Centre",
            ),
            HomePrimaryShortcutSpec(
                action = HomePrimaryShortcutAction.CINETRA_AI,
                label = "Cinetra AI",
                badgeText = null,
                hasLiveDot = false,
                testTag = "home_ai_assistant_chip",
                contentDescription = "Cinetra AI",
            ),
            HomePrimaryShortcutSpec(
                action = HomePrimaryShortcutAction.UPDATES_24H,
                label = "24H Updates",
                badgeText = badge24h,
                hasLiveDot = false,
                testTag = "home_24h_chip",
                contentDescription = if (unseen24hCount > 0) {
                    "24H Updates (${unseen24hCount.coerceAtMost(99)} new)"
                } else {
                    "24H Updates"
                },
            ),
        )
    }

    fun safetyBadge(
        kidsProfileEnabled: Boolean,
        restrictAdultEnabled: Boolean,
    ): HomeSafetyBadgeSpec? = when {
        kidsProfileEnabled -> HomeSafetyBadgeSpec(
            kind = HomeSafetyBadgeKind.KIDS_PROFILE,
            label = "KIDS PROFILE ON",
            testTag = "home_kids_status_pill",
        )
        restrictAdultEnabled -> HomeSafetyBadgeSpec(
            kind = HomeSafetyBadgeKind.ADULT_RESTRICTED,
            label = "18+ HIDDEN",
            testTag = "home_adult_restricted_pill",
        )
        else -> null
    }

    fun secondaryShortcuts(
        showPrivateZone: Boolean,
        kidsProfileEnabled: Boolean,
    ): List<HomeSecondaryShortcutSpec> = buildList {
        add(
            HomeSecondaryShortcutSpec(
                action = HomeSecondaryShortcutAction.CUSTOMIZE_HOME,
                label = "Customize Home",
                testTag = "home_customize_layout_button",
            )
        )
        add(
            HomeSecondaryShortcutSpec(
                action = HomeSecondaryShortcutAction.WEBSITE,
                label = "cinetra.site",
                testTag = "home_visit_website_button",
            )
        )
        if (ContentSafetyFilter.isPrivateZoneAvailable(
                showPrivateZone = showPrivateZone,
                kidsProfileEnabled = kidsProfileEnabled,
            )
        ) {
            add(
                HomeSecondaryShortcutSpec(
                    action = HomeSecondaryShortcutAction.PRIVATE_ZONE,
                    label = "Private Zone",
                    testTag = "home_private_zone_chip",
                )
            )
        }
    }

    fun dispatchPrimary(
        action: HomePrimaryShortcutAction,
        callbacks: HomeShortcutCallbacks,
    ) {
        when (action) {
            HomePrimaryShortcutAction.LIVE_SPORTS -> callbacks.onOpenLiveSports()
            HomePrimaryShortcutAction.MATCH_CENTRE -> callbacks.onOpenMatchCentre()
            HomePrimaryShortcutAction.CINETRA_AI -> callbacks.onOpenAiChat()
            HomePrimaryShortcutAction.UPDATES_24H -> callbacks.onOpenNew24Hours()
        }
    }

    fun dispatchSecondary(
        action: HomeSecondaryShortcutAction,
        callbacks: HomeShortcutCallbacks,
    ) {
        when (action) {
            HomeSecondaryShortcutAction.CUSTOMIZE_HOME -> callbacks.onOpenHomeLayoutCustomize()
            HomeSecondaryShortcutAction.WEBSITE -> callbacks.onVisitWebsite()
            HomeSecondaryShortcutAction.PRIVATE_ZONE -> callbacks.onOpenPrivateZone()
        }
    }
}
