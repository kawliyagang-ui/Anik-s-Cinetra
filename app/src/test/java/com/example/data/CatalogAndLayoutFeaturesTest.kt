package com.example.data

import com.cinetra.shared.model.AppSettings
import com.cinetra.shared.model.Movie
import com.cinetra.shared.model.PosterSizePreference
import com.cinetra.shared.model.TvSeries
import com.google.firebase.Timestamp
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.time.LocalDate
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CatalogAndLayoutFeaturesTest {

    @Test
    fun `Last24HoursPolicy filters recent Firestore and today TMDB items while deduplicating and sorting newest first`() {
        val nowMs = 1_750_000_000_000L
        val today = LocalDate.of(2026, 6, 15)

        val recentMovie = Movie(
            id = "m_recent",
            tmdbId = 101L,
            title = "Recent Firestore Movie",
            releaseDate = "2026-06-10",
            createdAt = Timestamp(Date(nowMs - 2 * 3_600_000L)),
        )
        val staleMovie = Movie(
            id = "m_stale",
            tmdbId = 102L,
            title = "Old Movie",
            releaseDate = "2025-11-01",
            createdAt = Timestamp(Date(nowMs - 48 * 3_600_000L)),
        )
        val duplicateTodayMovie = Movie(
            id = "tmdb_101",
            tmdbId = 101L,
            title = "Recent Firestore Movie",
            releaseDate = "2026-06-15",
        )
        val tmdbTodayMovie = Movie(
            id = "tmdb_202",
            tmdbId = 202L,
            title = "Today Release Movie",
            releaseDate = "2026-06-15",
        )
        val unreleasedTodayTmdb = Movie(
            id = "tmdb_future",
            tmdbId = 203L,
            title = "Future Movie",
            releaseDate = "2026-08-01",
        )
        val recentTv = TvSeries(
            id = "tv_1",
            tmdbId = 301L,
            title = "Fresh Series",
            firstAirDate = "2026-06-14",
            createdAt = Timestamp(Date(nowMs - 30 * 60_000L)),
        )

        val entries = Last24HoursPolicy.collectRecentEntries(
            firestoreMovies = listOf(recentMovie, staleMovie),
            firestoreTv = listOf(recentTv),
            tmdbTodayMovies = listOf(duplicateTodayMovie, tmdbTodayMovie, unreleasedTodayTmdb),
            tmdbTodayTv = emptyList(),
            nowMs = nowMs,
            today = today,
        )

        assertEquals(listOf("movie_202", "tv_301", "movie_101"), entries.map { it.uniqueKey })
    }

    @Test
    fun `HomeLayoutPreferences normalizes custom order, tracks hidden sections, and exposes S M L poster sizes`() {
        val prefs = HomeLayoutPreferences(
            sectionOrder = listOf("top_10_movies", "hero", "unknown_garbage", "hero"),
            hiddenSections = setOf("upcoming", "categories"),
            posterSize = PosterSizePreference.LARGE,
        )

        val configs = prefs.orderedConfigs()
        assertEquals("top_10_movies", configs[0].key)
        assertEquals("hero", configs[1].key)
        assertEquals(AppSettings.CANONICAL_SECTION_ORDER.size, configs.size)
        assertFalse(configs.first { it.key == "upcoming" }.visible)
        assertTrue(configs.first { it.key == "last_24h" }.visible)

        assertEquals("S", PosterSizePreference.SMALL.label)
        assertEquals("M", PosterSizePreference.MEDIUM.label)
        assertEquals("L", PosterSizePreference.LARGE.label)
        assertTrue(PosterSizePreference.SMALL.widthDp < PosterSizePreference.MEDIUM.widthDp)
        assertTrue(PosterSizePreference.MEDIUM.widthDp < PosterSizePreference.LARGE.widthDp)
    }

    @Test
    fun `ZipArchiveBrowser blocks zip-slip paths, filters video entries, and safely extracts video`() {
        assertNull(ZipArchiveBrowser.sanitizeZipEntryPath("../etc/passwd.mp4"))
        assertNull(ZipArchiveBrowser.sanitizeZipEntryPath("movies/../../evil.mkv"))
        assertNull(ZipArchiveBrowser.sanitizeZipEntryPath("..\\windows\\system32.mp4"))
        assertEquals("Season 1/Episode 01.mkv", ZipArchiveBrowser.sanitizeZipEntryPath("/Season 1/Episode 01.mkv"))

        val tempDir = Files.createTempDirectory("cinetra_zip_test").toFile()
        try {
            try {
                ZipArchiveBrowser.resolveSafeExtractionTarget(tempDir, "../escape.mp4")
                fail("Expected SecurityException for traversal path")
            } catch (_: SecurityException) {
                // Expected
            }

            val baos = ByteArrayOutputStream()
            val expectedBytes = "FAKE_MKV_HEADER_DATA".toByteArray()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("readme.txt"))
                zos.write("ignore".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("../evil.mp4"))
                zos.write("bad".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("Pack/Episode_02.mkv"))
                zos.write(expectedBytes)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("Pack/Episode_01.mp4"))
                zos.write("ep1".toByteArray())
                zos.closeEntry()
            }

            val zipBytes = baos.toByteArray()
            val entries = ZipArchiveBrowser.listVideoEntries(ByteArrayInputStream(zipBytes))
            assertEquals(listOf("Episode_01.mp4", "Episode_02.mkv"), entries.map { it.displayName })

            val extracted = ZipArchiveBrowser.extractSingleVideoEntry(
                zipStream = ByteArrayInputStream(zipBytes),
                entryName = "Pack/Episode_02.mkv",
                targetRootDir = tempDir,
            )
            assertTrue(extracted.exists())
            assertEquals("FAKE_MKV_HEADER_DATA", extracted.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
