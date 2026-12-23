package com.example.ui.home

import com.example.security.ContentSafetyFilter

enum class HomePrimaryShortcutAction {
    MOVIE,
    TV,
    ANIME,
    LIVE_SPORTS,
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
    val onOpenMoviesBrowse: () -> Unit,
    val onOpenTvBrowse: () -> Unit,
    val onOpenAnimeBrowse: () -> Unit,
    val onOpenLiveSports: () -> Unit,
    val onOpenHomeLayoutCustomize: () -> Unit,
    val onVisitWebsite: () -> Unit,
    val onOpenPrivateZone: () -> Unit,
)

object HomeTopShortcutsLogic {

    fun primaryShortcuts(): List<HomePrimaryShortcutSpec> = listOf(
        HomePrimaryShortcutSpec(
            action = HomePrimaryShortcutAction.MOVIE,
            label = "Movie",
            badgeText = null,
            hasLiveDot = false,
            testTag = "home_movie_chip",
            contentDescription = "Movie",
        ),
        HomePrimaryShortcutSpec(
            action = HomePrimaryShortcutAction.TV,
            label = "TV",
            badgeText = null,
            hasLiveDot = false,
            testTag = "home_tv_chip",
            contentDescription = "TV",
        ),
        HomePrimaryShortcutSpec(
            action = HomePrimaryShortcutAction.ANIME,
            label = "Anime",
            badgeText = null,
            hasLiveDot = false,
            testTag = "home_anime_chip",
            contentDescription = "Anime",
        ),
        HomePrimaryShortcutSpec(
            action = HomePrimaryShortcutAction.LIVE_SPORTS,
            label = "Live Sports",
            badgeText = "LIVE",
            hasLiveDot = true,
            testTag = "home_live_sports_chip",
            contentDescription = "Live Sports",
        ),
    )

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
            HomePrimaryShortcutAction.MOVIE -> callbacks.onOpenMoviesBrowse()
            HomePrimaryShortcutAction.TV -> callbacks.onOpenTvBrowse()
            HomePrimaryShortcutAction.ANIME -> callbacks.onOpenAnimeBrowse()
            HomePrimaryShortcutAction.LIVE_SPORTS -> callbacks.onOpenLiveSports()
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
