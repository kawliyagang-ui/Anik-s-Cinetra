package com.cinetra.shared.util

import com.cinetra.shared.model.LiveSportsChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    @Test
    fun parseEmptyOrBlankPlaylistReturnsEmptyWithZeroSkipped() {
        val empty = M3uParser.parseWithStats("")
        val blank = M3uParser.parseWithStats("   \n\t\n#EXTM3U\n  ")
        assertTrue(empty.channels.isEmpty())
        assertEquals(0, empty.skippedEntries)
        assertTrue(blank.channels.isEmpty())
        assertEquals(0, blank.skippedEntries)
    }

    @Test
    fun parseValidPlaylistHandlesOptionsQuotesAndBom() {
        val playlist = "\uFEFF#EXTM3U\n" +
            "#EXTINF:-1 tvg-logo=\"https://example.invalid/logo1.png\" group-title=\"Cricket, Live\",Sample Channel One\n" +
            "#EXTVLCOPT:http-user-agent=CinetraTest\n" +
            "#KODIPROP:inputstream.adaptive.license_type=test\n" +
            "https://example.invalid/streams/one.m3u8\n" +
            "#EXTINF:-1 tvg-logo='https://example.invalid/logo2.png' tvg-name='Fallback Name'\n" +
            "#EXTGRP:Football\n" +
            "https://example.invalid/streams/two.m3u8\n"

        val result = M3uParser.parseWithStats(playlist)
        assertEquals(0, result.skippedEntries)
        assertEquals(2, result.channels.size)

        val ch1 = result.channels[0]
        assertEquals("Sample Channel One", ch1.name)
        assertEquals("https://example.invalid/logo1.png", ch1.logoUrl)
        assertEquals("Cricket, Live", ch1.groupTitle)
        assertEquals("https://example.invalid/streams/one.m3u8", ch1.streamUrl)

        val ch2 = result.channels[1]
        assertEquals("Fallback Name", ch2.name)
        assertEquals("https://example.invalid/logo2.png", ch2.logoUrl)
        assertEquals("Football", ch2.groupTitle)
        assertEquals("https://example.invalid/streams/two.m3u8", ch2.streamUrl)
    }

    @Test
    fun parseSkipsMalformedAndOrphanEntriesSafely() {
        val playlist = """
            #EXTM3U
            https://example.invalid/orphan-no-extinf.m3u8
            #EXTINF:-1,No Url Before Next
            #EXTINF:-1,Invalid Url Entry
            not-a-valid-url
            #EXTINF:-1,Valid Entry
            https://example.invalid/valid.m3u8
            #EXTINF:-1,Trailing Orphan
        """.trimIndent()

        val result = M3uParser.parseWithStats(playlist)
        assertEquals(1, result.channels.size)
        assertEquals("Valid Entry", result.channels[0].name)
        assertEquals(4, result.skippedEntries)
    }

    @Test
    fun parseAssignsUniqueSuffixOnDuplicateEntries() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1,Dup Channel
            https://example.invalid/dup.m3u8
            #EXTINF:-1,Dup Channel
            https://example.invalid/dup.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(playlist)
        assertEquals(2, channels.size)
        assertFalse(channels[0].id == channels[1].id)
        assertEquals("${channels[0].id}_2", channels[1].id)
    }

    @Test
    fun chunkChannelsSplits348ItemsIntoBoundedChunks() {
        val channels = (1..348).map { i ->
            LiveSportsChannel(
                id = "ch_$i",
                name = "Test Sports $i",
                logoUrl = "https://example.invalid/logo/$i.png",
                groupTitle = if (i % 2 == 0) "Cricket" else "Football",
                streamUrl = "https://example.invalid/live/$i.m3u8",
            )
        }
        val chunks = M3uParser.chunkChannels(channels)
        assertEquals(4, chunks.size)
        assertEquals(100, chunks[0].size)
        assertEquals(100, chunks[1].size)
        assertEquals(100, chunks[2].size)
        assertEquals(48, chunks[3].size)
    }

    @Test
    fun chunkChannelsSplits531ItemsIntoSixFirestoreSafeChunks() {
        val channels = (1..531).map { i ->
            LiveSportsChannel(
                id = "ch_${i.toString().padStart(4, '0')}",
                name = "Sports Live Channel HD $i",
                logoUrl = "https://example.invalid/logos/channel_$i.png",
                groupTitle = if (i % 3 == 0) "Cricket" else if (i % 3 == 1) "Football" else "Tennis",
                streamUrl = "https://example.invalid/streams/sports/$i/index.m3u8",
            )
        }
        val plan = M3uParser.buildPublishPlan(channels = channels, sourceType = "url")
        assertEquals(531, plan.configFields["channelCount"])
        assertEquals(6, plan.configFields["chunksCount"])
        assertEquals("url", plan.configFields["sourceType"])
        assertEquals(listOf("chunk_0", "chunk_1", "chunk_2", "chunk_3", "chunk_4", "chunk_5"), plan.chunks.map { it.first })

        val sizes = plan.chunks.map { (_, data) -> (data["channels"] as List<*>).size }
        assertEquals(listOf(100, 100, 100, 100, 100, 31), sizes)

        // Ensure every serialized chunk stays comfortably below Firestore's 1 MiB doc limit
        plan.chunks.forEach { (_, data) ->
            val estBytes = (data["channels"] as List<*>).sumOf { entry ->
                val map = entry as Map<*, *>
                map.values.sumOf { (it?.toString()?.length ?: 0) * 3 } + 128
            } + 64
            assertTrue("Expected chunk bytes < ${M3uParser.MAX_CHUNK_BYTES} but got $estBytes", estBytes < M3uParser.MAX_CHUNK_BYTES)
        }
    }

    @Test
    fun buildPublishPlanOmitsSourceUrlAndRoundTripsThroughRawChunkMapper() {
        val channels = listOf(
            LiveSportsChannel(
                id = "ch_a",
                name = "Arena Test",
                logoUrl = "https://example.invalid/arena.png",
                groupTitle = "Cricket",
                streamUrl = "https://example.invalid/arena.m3u8",
            ),
            LiveSportsChannel(
                id = "ch_b",
                name = "Court Test",
                logoUrl = "javascript:alert(1)",
                groupTitle = "Tennis",
                streamUrl = "https://example.invalid/court.m3u8",
            ),
        )
        val plan = M3uParser.buildPublishPlan(channels = channels, sourceType = "url")
        assertEquals(2, plan.configFields["channelCount"])
        assertEquals("url", plan.configFields["sourceType"])
        assertEquals(1, plan.configFields["chunksCount"])
        assertFalse(plan.configFields.containsKey("sourceUrl"))
        assertFalse(plan.configFields.containsKey("url"))

        val (docId, rawChunk) = plan.chunks.single()
        assertEquals("chunk_0", docId)
        val decoded = M3uParser.mapChannelsFromRawChunk(rawChunk)
        assertEquals(2, decoded.size)
        assertEquals("Arena Test", decoded[0].name)
        assertEquals("", decoded[1].logoUrl) // javascript: scheme sanitized out
    }

    @Test
    fun filterChannelsSupportsSearchGroupAndFavorites() {
        val list = listOf(
            LiveSportsChannel("1", "Premier Test HD", "", "Football", "https://example.invalid/1.m3u8"),
            LiveSportsChannel("2", "T20 Test Live", "", "Cricket", "https://example.invalid/2.m3u8"),
            LiveSportsChannel("3", "Derby Test SD", "", "Football", "https://example.invalid/3.m3u8"),
        )
        assertEquals(2, M3uParser.filterChannels(list, query = "", selectedGroup = "Football").size)
        assertEquals(1, M3uParser.filterChannels(list, query = "t20", selectedGroup = "All").size)
        assertEquals(
            listOf("3"),
            M3uParser.filterChannels(list, query = "", selectedGroup = "Football", favoritesOnly = true, favoriteIds = setOf("3"))
                .map { it.id },
        )
    }

    @Test
    fun mapChannelsFromRawChunkHandlesFallbackKeysAndJsonString() {
        val rawFallback = mapOf(
            "channels" to listOf(
                mapOf(
                    "title" to "Alt Live",
                    "url" to "https://example.invalid/alt.m3u8",
                    "logo" to "https://example.invalid/alt.png",
                    "group" to "Rugby",
                )
            )
        )
        val parsedFallback = M3uParser.mapChannelsFromRawChunk(rawFallback)
        assertEquals(1, parsedFallback.size)
        assertEquals("Alt Live", parsedFallback[0].name)
        assertEquals("Rugby", parsedFallback[0].groupTitle)
        assertEquals("https://example.invalid/alt.m3u8", parsedFallback[0].streamUrl)

        val rawJson = mapOf(
            "channels" to """[{"name":"Json Stream","streamUrl":"https://example.invalid/json.m3u8","groupTitle":"Cricket"}]"""
        )
        val parsedJson = M3uParser.mapChannelsFromRawChunk(rawJson)
        assertEquals(1, parsedJson.size)
        assertEquals("Json Stream", parsedJson[0].name)
        assertEquals("Cricket", parsedJson[0].groupTitle)
    }

    @Test
    fun splitChannelGroupsSplitsSemicolonsTrimsDropsEmptiesAndDedupesKeepingFirst() {
        assertEquals(
            listOf("Sports", "Cricket", "HD"),
            M3uParser.splitChannelGroups("  Sports ; ; Cricket ; sports ;  ; HD ; cricket "),
        )
        assertEquals(
            listOf(M3uParser.DEFAULT_GROUP),
            M3uParser.splitChannelGroups("  ;  ; "),
        )
        assertEquals(
            listOf(M3uParser.DEFAULT_GROUP),
            M3uParser.splitChannelGroups(""),
        )
    }

    @Test
    fun extractGroupChipsPutsAllFirstSplitsDedupesCaseInsensitiveKeepingFirstForm() {
        val channels = listOf(
            LiveSportsChannel("1", "Star Sports 1", "", "Cricket; Sports ; ", "https://example.invalid/1.m3u8"),
            LiveSportsChannel("2", "Sony Ten 2", "", "  football ; sports ;All", "https://example.invalid/2.m3u8"),
            LiveSportsChannel("3", "PTV Sports", "", "CRICKET; ;", "https://example.invalid/3.m3u8"),
            LiveSportsChannel("4", "Live News", "", "  ", "https://example.invalid/4.m3u8"),
        )

        val chips = M3uParser.extractGroupChips(channels)
        assertEquals("All", chips.first())
        assertEquals(listOf("All", "Cricket", "football", "General", "Sports"), chips)
    }

    @Test
    fun filterChannelsMatchesAnySplitGroupAndCombinesSearchAndFavorites() {
        val channels = listOf(
            LiveSportsChannel("ch1", "Willow Cricket HD", "", "Live;Cricket;HD", "https://example.invalid/1.m3u8"),
            LiveSportsChannel("ch2", "T Sports Football", "", "Football ; Cricket ", "https://example.invalid/2.m3u8"),
            LiveSportsChannel("ch3", "BeIN Sports 1", "", "Football;4K", "https://example.invalid/3.m3u8"),
            LiveSportsChannel("ch4", "Euro Tennis", "", "Tennis", "https://example.invalid/4.m3u8"),
        )

        assertEquals(
            listOf("ch1", "ch2"),
            M3uParser.filterChannels(channels, query = "", selectedGroup = "Cricket").map { it.id },
        )
        assertEquals(
            listOf("ch1"),
            M3uParser.filterChannels(channels, query = "", selectedGroup = "hd").map { it.id },
        )
        val combined = M3uParser.filterChannels(
            channels = channels,
            query = "sports",
            selectedGroup = "football",
            favoritesOnly = true,
            favoriteIds = setOf("ch1", "ch2"),
        )
        assertEquals(listOf("ch2"), combined.map { it.id })
    }
}
