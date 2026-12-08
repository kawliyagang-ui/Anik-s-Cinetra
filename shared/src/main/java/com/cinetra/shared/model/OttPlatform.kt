package com.cinetra.shared.model

enum class OttPlatform(
    val key: String,
    val displayName: String,
    val badgeLabel: String,
    val tmdbProviderId: String,
) {
    NETFLIX("netflix", "Netflix", "NETFLIX", "8"),
    PRIME("prime", "Prime Video", "PRIME", "9"),
    DISNEY("disney", "Disney+", "DISNEY+", "337"),
    MAX("max", "Max (HBO Max)", "MAX", "1899|384"),
    APPLE_TV("apple_tv", "Apple TV+", "APPLE TV+", "350"),
    HULU("hulu", "Hulu", "HULU", "15"),
    PARAMOUNT("paramount", "Paramount+", "PARAMOUNT+", "531"),
    PEACOCK("peacock", "Peacock", "PEACOCK", "386|387"),
    CRUNCHYROLL("crunchyroll", "Crunchyroll", "CRUNCHYROLL", "283"),
    ;

    companion object {
        val all: List<OttPlatform> = entries

        fun fromKey(key: String?): OttPlatform? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
        }
    }
}
