package com.cinetra.shared.util

import com.cinetra.shared.model.LiveSportsChannel
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Pure Kotlin M3U playlist parser and Firestore chunking/mapping helpers for Live Sports.
 * Contains no bundled channels, playlists, or stream URLs.
 */
object M3uParser {

    const val DEFAULT_GROUP = "General"
    const val DEFAULT_CHUNK_SIZE = 100
    const val MAX_CHUNK_BYTES = 700_000 // safely below Firestore 1 MiB document limit
    const val MAX_NAME_LENGTH = 160
    const val MAX_GROUP_LENGTH = 80
    const val MAX_URL_LENGTH = 1500

    private val ALLOWED_SCHEMES = listOf("https://", "http://", "rtmp://", "rtmps://", "rtsp://", "mms://")
    private val LOGO_DOUBLE_QUOTE = Regex("""tvg-logo\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val LOGO_SINGLE_QUOTE = Regex("""tvg-logo\s*=\s*'([^']*)'""", RegexOption.IGNORE_CASE)
    private val GROUP_DOUBLE_QUOTE = Regex("""group-title\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val GROUP_SINGLE_QUOTE = Regex("""group-title\s*=\s*'([^']*)'""", RegexOption.IGNORE_CASE)
    private val TVG_NAME_DOUBLE_QUOTE = Regex("""tvg-name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val TVG_NAME_SINGLE_QUOTE = Regex("""tvg-name\s*=\s*'([^']*)'""", RegexOption.IGNORE_CASE)

    data class ParseResult(
        val channels: List<LiveSportsChannel>,
        val skippedEntries: Int,
    )

    fun parse(m3uContent: String): List<LiveSportsChannel> = parseWithStats(m3uContent).channels

    fun parseWithStats(m3uContent: String): ParseResult {
        if (m3uContent.isBlank()) return ParseResult(emptyList(), 0)

        val channels = mutableListOf<LiveSportsChannel>()
        val seenIds = mutableSetOf<String>()
        var skipped = 0

        var pendingName: String? = null
        var pendingLogo = ""
        var pendingGroup = DEFAULT_GROUP

        for (rawLine in m3uContent.lines()) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    // Previous #EXTINF had no usable stream URL line
                    if (pendingName != null) {
                        skipped++
                    }
                    val commaIdx = findHeaderSeparatorComma(line)
                    val metaPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                    val trailingName = if (commaIdx >= 0 && commaIdx < line.length - 1) {
                        line.substring(commaIdx + 1).trim()
                    } else {
                        ""
                    }
                    val attrName = extractAttribute(metaPart, TVG_NAME_DOUBLE_QUOTE, TVG_NAME_SINGLE_QUOTE)
                    pendingName = trailingName.ifBlank { attrName }.take(MAX_NAME_LENGTH)
                    pendingLogo = sanitizeLogoUrl(
                        extractAttribute(metaPart, LOGO_DOUBLE_QUOTE, LOGO_SINGLE_QUOTE)
                    )
                    pendingGroup = extractAttribute(metaPart, GROUP_DOUBLE_QUOTE, GROUP_SINGLE_QUOTE)
                        .ifBlank { DEFAULT_GROUP }
                        .take(MAX_GROUP_LENGTH)
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) ||
                    line.startsWith("#KODIPROP:", ignoreCase = true) ||
                    line.startsWith("#EXTGRP:", ignoreCase = true) ||
                    line.startsWith("#EXTM3U", ignoreCase = true) ||
                    line.startsWith("#") -> {
                    if (line.startsWith("#EXTGRP:", ignoreCase = true) && pendingName != null) {
                        val grp = line.substringAfter(':').trim()
                        if (grp.isNotBlank() && pendingGroup == DEFAULT_GROUP) {
                            pendingGroup = grp.take(MAX_GROUP_LENGTH)
                        }
                    }
                    // Safely ignore metadata/option lines while preserving pending #EXTINF
                    continue
                }

                else -> {
                    val hasPending = pendingName != null
                    if (isValidStreamUrl(line)) {
                        val resolvedName = pendingName?.takeIf { it.isNotBlank() }
                        if (resolvedName != null) {
                            val baseId = buildChannelId(resolvedName, line)
                            var uniqueId = baseId
                            var suffix = 2
                            while (!seenIds.add(uniqueId)) {
                                uniqueId = "${baseId}_$suffix"
                                suffix++
                            }
                            channels.add(
                                LiveSportsChannel(
                                    id = uniqueId,
                                    name = resolvedName,
                                    logoUrl = pendingLogo,
                                    groupTitle = pendingGroup.ifBlank { DEFAULT_GROUP },
                                    streamUrl = line.take(MAX_URL_LENGTH),
                                )
                            )
                        } else {
                            // Stream URL without #EXTINF header
                            skipped++
                        }
                    } else if (hasPending) {
                        skipped++
                    }
                    pendingName = null
                    pendingLogo = ""
                    pendingGroup = DEFAULT_GROUP
                }
            }
        }

        if (pendingName != null) {
            skipped++
        }

        return ParseResult(channels = channels, skippedEntries = skipped)
    }

    fun isValidStreamUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.length < 10 || trimmed.length > MAX_URL_LENGTH) return false
        if (trimmed.any { it.isWhitespace() }) return false
        val lower = trimmed.lowercase()
        val scheme = ALLOWED_SCHEMES.firstOrNull { lower.startsWith(it) } ?: return false
        val remainder = trimmed.substring(scheme.length)
        return remainder.isNotBlank() && !remainder.startsWith("/")
    }

    private fun sanitizeLogoUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000 || trimmed.any { it.isWhitespace() }) return ""
        return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            trimmed
        } else {
            ""
        }
    }

    private fun extractAttribute(meta: String, doublePattern: Regex, singlePattern: Regex): String {
        val d = doublePattern.find(meta)?.groupValues?.getOrNull(1)?.trim()
        if (!d.isNullOrBlank()) return d
        return singlePattern.find(meta)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun findHeaderSeparatorComma(line: String): Int {
        var inDoubleQuotes = false
        var inSingleQuotes = false
        for (i in line.indices) {
            val ch = line[i]
            when {
                ch == '"' && !inSingleQuotes -> inDoubleQuotes = !inDoubleQuotes
                ch == '\'' && !inDoubleQuotes -> inSingleQuotes = !inSingleQuotes
                ch == ',' && !inDoubleQuotes && !inSingleQuotes -> return i
            }
        }
        return -1
    }

    private fun buildChannelId(name: String, streamUrl: String): String {
        val seed = "$name|$streamUrl".toByteArray(StandardCharsets.UTF_8)
        return "ch_" + UUID.nameUUIDFromBytes(seed).toString().replace("-", "").take(12)
    }

    /**
     * Splits channels into Firestore-safe chunks bounded by both channel count and estimated byte size.
     */
    fun chunkChannels(
        channels: List<LiveSportsChannel>,
        maxChannelsPerChunk: Int = DEFAULT_CHUNK_SIZE,
        maxChunkBytes: Int = MAX_CHUNK_BYTES,
    ): List<List<LiveSportsChannel>> {
        if (channels.isEmpty()) return emptyList()
        val safeMaxCount = maxChannelsPerChunk.coerceAtLeast(1)
        val result = mutableListOf<List<LiveSportsChannel>>()
        var current = mutableListOf<LiveSportsChannel>()
        var currentBytes = 64

        for (channel in channels) {
            val estBytes = estimateChannelBytes(channel)
            if (current.isNotEmpty() && (current.size >= safeMaxCount || currentBytes + estBytes > maxChunkBytes)) {
                result.add(current)
                current = mutableListOf()
                currentBytes = 64
            }
            current.add(channel)
            currentBytes += estBytes
        }
        if (current.isNotEmpty()) {
            result.add(current)
        }
        return result
    }

    private fun estimateChannelBytes(ch: LiveSportsChannel): Int {
        val textBytes = (ch.id.length + ch.name.length + ch.logoUrl.length + ch.groupTitle.length + ch.streamUrl.length) * 3
        return textBytes + 128 // field keys + Firestore framing overhead
    }

    /**
     * Builds serializable Firestore maps for `live_sports/config` and `live_sports/config/chunks/chunk_N`.
     * Intentionally omits any source playlist URL to avoid leaking credentials.
     */
    data class PublishPlan(
        val configFields: Map<String, Any>,
        val chunks: List<Pair<String, Map<String, Any>>>,
    )

    fun buildPublishPlan(
        channels: List<LiveSportsChannel>,
        sourceType: String,
        maxChannelsPerChunk: Int = DEFAULT_CHUNK_SIZE,
        maxChunkBytes: Int = MAX_CHUNK_BYTES,
    ): PublishPlan {
        val normalizedSource = if (sourceType.equals("url", ignoreCase = true)) "url" else "file"
        val chunked = chunkChannels(channels, maxChannelsPerChunk, maxChunkBytes)
        val configFields = mapOf(
            "channelCount" to channels.size,
            "sourceType" to normalizedSource,
            "chunksCount" to chunked.size,
        )
        val chunkDocs = chunked.mapIndexed { index, chunk ->
            val docId = "chunk_$index"
            val mappedChannels = chunk.map { ch ->
                mapOf(
                    "id" to ch.id,
                    "name" to ch.name,
                    "logoUrl" to ch.logoUrl,
                    "groupTitle" to ch.groupTitle.ifBlank { DEFAULT_GROUP },
                    "streamUrl" to ch.streamUrl,
                )
            }
            docId to mapOf<String, Any>(
                "chunkIndex" to index,
                "channels" to mappedChannels,
            )
        }
        return PublishPlan(configFields = configFields, chunks = chunkDocs)
    }

    /**
     * Reads channel entries safely from a raw Firestore chunk document map.
     * Supports Admin's primary schema (`channels`, `streamUrl`, `name`, `id`, `logoUrl`, `groupTitle`)
     * as well as defensive fallback keys (`url`/`stream_url`, `logo`/`tvgLogo`, `group`/`category`).
     */
    fun mapChannelsFromRawChunk(raw: Map<String, Any?>): List<LiveSportsChannel> {
        val rawChannels = raw["channels"]
        val items: List<*> = when (rawChannels) {
            is List<*> -> rawChannels
            is String -> parseJsonArrayToMapList(rawChannels)
            else -> emptyList<Any?>()
        }
        if (items.isEmpty()) return emptyList()
        return items.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val streamUrl = firstNonBlankString(map, "streamUrl", "url", "stream_url")
            val name = firstNonBlankString(map, "name", "title", "channelName")
            if (name.isBlank() || !isValidStreamUrl(streamUrl)) return@mapNotNull null
            val id = firstNonBlankString(map, "id").ifBlank { buildChannelId(name, streamUrl) }
            val logoUrl = sanitizeLogoUrl(firstNonBlankString(map, "logoUrl", "logo", "tvgLogo"))
            val groupTitle = firstNonBlankString(map, "groupTitle", "group", "category")
                .ifBlank { DEFAULT_GROUP }
                .take(MAX_GROUP_LENGTH)
            LiveSportsChannel(
                id = id,
                name = name.take(MAX_NAME_LENGTH),
                logoUrl = logoUrl,
                groupTitle = groupTitle,
                streamUrl = streamUrl.take(MAX_URL_LENGTH),
            )
        }
    }

    private fun firstNonBlankString(map: Map<*, *>, vararg keys: String): String {
        for (key in keys) {
            val value = (map[key] as? String)?.trim()
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }

    private fun parseJsonArrayToMapList(json: String): List<Map<String, Any?>> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        return runCatching {
            val moshi = com.squareup.moshi.Moshi.Builder().build()
            val mapType = com.squareup.moshi.Types.newParameterizedType(
                Map::class.java,
                String::class.java,
                Any::class.java,
            )
            val listType = com.squareup.moshi.Types.newParameterizedType(
                List::class.java,
                mapType,
            )
            val adapter = moshi.adapter<List<Map<String, Any?>>>(listType)
            adapter.fromJson(trimmed).orEmpty()
        }.getOrDefault(emptyList())
    }

    /**
     * Splits a raw M3U `group-title` string on `;`, trims segments, drops empties,
     * and deduplicates case-insensitively while keeping the first seen casing form.
     * Returns [DEFAULT_GROUP] if no non-empty segments remain.
     */
    fun splitChannelGroups(groupTitle: String): List<String> {
        val parts = groupTitle.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return listOf(DEFAULT_GROUP)
        val deduped = LinkedHashMap<String, String>(parts.size)
        for (part in parts) {
            val key = part.lowercase(java.util.Locale.US)
            if (!deduped.containsKey(key)) {
                deduped[key] = part
            }
        }
        return deduped.values.toList()
    }

    /**
     * Extracts unique group chips across all channels: splits each `groupTitle` on `;`,
     * trims, drops empties, deduplicates case-insensitively keeping the first form encountered,
     * sorts alphabetically, and places `"All"` strictly first.
     */
    fun extractGroupChips(channels: List<LiveSportsChannel>): List<String> {
        val seen = LinkedHashMap<String, String>()
        for (channel in channels) {
            for (group in splitChannelGroups(channel.groupTitle)) {
                if (group.equals("All", ignoreCase = true)) continue
                val key = group.lowercase(java.util.Locale.US)
                if (!seen.containsKey(key)) {
                    seen[key] = group
                }
            }
        }
        val sorted = seen.values.sortedBy { it.lowercase(java.util.Locale.US) }
        return listOf("All") + sorted
    }

    /**
     * Pure filter helper shared across Admin preview and Main app read-only view.
     * Matches `selectedGroup` if ANY split group segment of the channel matches case-insensitively.
     */
    fun filterChannels(
        channels: List<LiveSportsChannel>,
        query: String,
        selectedGroup: String = "All",
        favoritesOnly: Boolean = false,
        favoriteIds: Set<String> = emptySet(),
    ): List<LiveSportsChannel> {
        val needle = query.trim().lowercase(java.util.Locale.US)
        val filterGroup = selectedGroup.trim()
        return channels.filter { ch ->
            val splitGroups = splitChannelGroups(ch.groupTitle)
            val matchesQuery = needle.isEmpty() ||
                ch.name.lowercase(java.util.Locale.US).contains(needle) ||
                ch.groupTitle.lowercase(java.util.Locale.US).contains(needle) ||
                splitGroups.any { it.lowercase(java.util.Locale.US).contains(needle) }
            val matchesGroup = filterGroup.isEmpty() ||
                filterGroup.equals("All", ignoreCase = true) ||
                splitGroups.any { it.equals(filterGroup, ignoreCase = true) }
            val matchesFav = !favoritesOnly || ch.id in favoriteIds
            matchesQuery && matchesGroup && matchesFav
        }
    }
}
