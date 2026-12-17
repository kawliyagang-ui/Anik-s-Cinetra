package com.example.ui.screens

import com.cinetra.shared.model.WatchLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackServerOptionsTest {

    @Test
    fun `isLikelyDirectStreamUrl classifies stream extensions vs embed URLs accurately`() {
        assertTrue(isLikelyDirectStreamUrl("https://cdn.example.com/movie.mkv?token=123", embedMode = true))
        assertTrue(isLikelyDirectStreamUrl("https://cdn.example.com/stream/index.m3u8#master", embedMode = true))
        assertTrue(isLikelyDirectStreamUrl("https://cdn.example.com/player/custom", embedMode = false))
        assertFalse(isLikelyDirectStreamUrl("https://embed.example.com/v/12345", embedMode = true))
    }

    @Test
    fun `buildPlaybackServerOptions filters invalid URLs, puts direct streams first, and appends VidRift fallback`() {
        val links = listOf(
            WatchLink(id = "bad", label = "Insecure", url = "http://insecure.example.com/v.mp4", embedMode = false),
            WatchLink(id = "emb1", label = "Alpha Embed", provider = "Mirror A", url = "https://embed.example.com/e/1", embedMode = true, quality = "1080p"),
            WatchLink(id = "dir1", label = "Direct MKV", provider = "CDN 1", url = "https://cdn.example.com/video.mkv", embedMode = true, quality = "1080p"),
        )
        val options = buildPlaybackServerOptions(
            watchLinks = links,
            fallbackVidRiftUrl = "https://vidrift.example.com/embed/movie/550",
        )

        assertEquals(3, options.size)
        assertEquals("dir1", options[0].id)
        assertFalse(options[0].embedMode)
        assertEquals("emb1", options[1].id)
        assertTrue(options[1].embedMode)
        assertEquals("vidrift_default", options[2].id)
        assertEquals("VidRift", options[2].provider)
    }
}
