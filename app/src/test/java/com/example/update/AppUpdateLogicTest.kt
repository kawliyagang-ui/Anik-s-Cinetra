package com.example.update

import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateLogicTest {

    @Test
    fun `normalizeVersion strips leading v correctly`() {
        assertEquals("1.7", GithubUpdater.normalizeVersion("v1.7"))
        assertEquals("1.7.2", GithubUpdater.normalizeVersion("V1.7.2"))
        assertEquals("1.6.4", GithubUpdater.normalizeVersion("1.6.4"))
        assertEquals("", GithubUpdater.normalizeVersion("   "))
    }

    @Test
    fun `compareVersions evaluates semantic versions including 1_6_2 to 1_6_4`() {
        assertTrue(GithubUpdater.compareVersions("1.6.3", "1.6.2") > 0)
        assertTrue(GithubUpdater.compareVersions("1.6.4", "1.6.3") > 0)
        assertTrue(GithubUpdater.compareVersions("1.6.4", "1.6.2") > 0)
        assertTrue(GithubUpdater.compareVersions("v1.6.4", "1.6.3") > 0)
        assertTrue(GithubUpdater.compareVersions("v1.7", "1.6") > 0)
        assertTrue(GithubUpdater.compareVersions("1.7.1", "1.7.0") > 0)
        assertTrue(GithubUpdater.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, GithubUpdater.compareVersions("v1.6.4", "1.6.4"))
        assertEquals(0, GithubUpdater.compareVersions("1.6.0", "1.6"))
        assertTrue(GithubUpdater.compareVersions("1.5", "1.6") < 0)
        assertTrue(GithubUpdater.compareVersions("1.6.2", "1.6.3") < 0)
    }

    @Test
    fun `malformed versions are rejected and never offered as updates`() {
        val malformed = listOf("", "   ", "v", "abc", "latest", "1.x.2", "2.bad", "1..6", "1.6.", "-1.6.4", "1.6.4-beta", "v1.6.4/evil")
        for (bad in malformed) {
            assertFalse("Expected invalid version for '$bad'", GithubUpdater.isValidVersion(bad))
            assertFalse("Expected not newer for '$bad'", GithubUpdater.isNewerVersion(bad, "1.6.3"))
            assertFalse("Expected not newer update for '$bad'", GithubUpdater.isNewerUpdate(bad, "1.6.3", 99, 7))
            assertEquals("Expected neutral compare for '$bad'", 0, GithubUpdater.compareVersions(bad, "1.6.3"))
        }
    }

    @Test
    fun `isNewerUpdate treats 1_6_4 code 8 as newer than 1_6_3 code 7 and 1_6_2 code 6`() {
        assertTrue(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "1.6.3",
                installedVersion = "1.6.2",
                remoteVersionCode = 7,
                installedVersionCode = 6,
            )
        )
        assertTrue(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "1.6.4",
                installedVersion = "1.6.3",
                remoteVersionCode = 8,
                installedVersionCode = 7,
            )
        )
        assertTrue(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "v1.6.4",
                installedVersion = "1.6.2",
                remoteVersionCode = 8,
                installedVersionCode = 6,
            )
        )
        assertFalse(
            GithubUpdater.isNewerUpdate(
                remoteVersion = "1.6.4",
                installedVersion = "1.6.4",
                remoteVersionCode = 8,
                installedVersionCode = 8,
            )
        )
    }

    @Test
    fun `parseTagFromLocationHeader handles valid absolute and relative redirects and rejects malformed ones`() {
        assertEquals(
            "v1.6.4",
            GithubUpdater.parseTagFromLocationHeader("https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.4"),
        )
        assertEquals(
            "1.6.4",
            GithubUpdater.parseTagFromLocationHeader("https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/1.6.4?foo=bar#top"),
        )
        assertEquals(
            "v1.6.3",
            GithubUpdater.parseTagFromLocationHeader("/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.3/"),
        )
        assertNull(GithubUpdater.parseTagFromLocationHeader(null))
        assertNull(GithubUpdater.parseTagFromLocationHeader(""))
        assertNull(GithubUpdater.parseTagFromLocationHeader("https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases"))
        assertNull(GithubUpdater.parseTagFromLocationHeader("https://github.com/other-org/other-repo/releases/tag/v1.6.4"))
        assertNull(GithubUpdater.parseTagFromLocationHeader("https://evil.example/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.4"))
        assertNull(GithubUpdater.parseTagFromLocationHeader("https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/not-a-version"))
        assertNull(GithubUpdater.parseTagFromLocationHeader("https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.4/../admin"))
    }

    @Test
    fun `parseLatestReleaseFromAtom parses highest valid release and builds main APK URL`() {
        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/123/nightly</id>
                <link rel="alternate" type="text/html" href="https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/nightly"/>
                <title>Nightly</title>
                <content type="html">&lt;p&gt;Ignore me&lt;/p&gt;</content>
              </entry>
              <entry>
                <id>tag:github.com,2008:Repository/123/v1.6.3</id>
                <link rel="alternate" type="text/html" href="https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.3"/>
                <title>Cinetra v1.6.3</title>
                <content type="html">&lt;p&gt;Older release&lt;/p&gt;</content>
              </entry>
              <entry>
                <id>tag:github.com,2008:Repository/123/v1.6.4</id>
                <link rel="alternate" type="text/html" href="https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.4"/>
                <title>Cinetra v1.6.4</title>
                <content type="html">&lt;p&gt;Update fix:&lt;/p&gt;&lt;ul&gt;&lt;li&gt;Fallback on HTTP 403 &amp;amp; 429&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val result = GithubUpdater.parseLatestReleaseFromAtom(atomXml)
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("1.6.4", info.versionName)
        assertEquals("v1.6.4", info.tagName)
        assertEquals(UpdateSource.ATOM, info.source)
        assertEquals(
            "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-main-debug.apk",
            info.apkDownloadUrl,
        )
        assertEquals(0L, info.apkSize)
        assertTrue(info.releaseNotes.contains("Fallback on HTTP 403 & 429"))
    }

    @Test
    fun `parseLatestReleaseFromAtom handles empty and malformed XML safely`() {
        assertTrue(GithubUpdater.parseLatestReleaseFromAtom("").isFailure)
        assertTrue(GithubUpdater.parseLatestReleaseFromAtom("<feed><broken").isFailure)
        assertTrue(GithubUpdater.parseLatestReleaseFromAtom("<feed></feed>").isFailure)
    }

    @Test
    fun `fetchLatestRelease sends required API headers and parses valid API response`() = runTest {
        val recordedCalls = mutableListOf<Triple<String, Map<String, String>, Boolean>>()
        val fetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse {
                recordedCalls += Triple(url, headers, followRedirects)
                return UpdateHttpResponse(
                    code = 200,
                    body = """
                        {
                          "tag_name": "v1.6.4",
                          "body": "Bug fixes and improvements",
                          "assets": [
                            {"name": "cinetra-admin-debug.apk", "browser_download_url": "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-admin-debug.apk", "size": 1000},
                            {"name": "cinetra-main-debug.apk", "browser_download_url": "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-main-debug.apk", "size": 52428800}
                          ]
                        }
                    """.trimIndent(),
                )
            }
        }

        val result = GithubUpdater.fetchLatestRelease(appVersion = "1.6.3", fetcher = fetcher)
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("1.6.4", info.versionName)
        assertEquals(UpdateSource.API, info.source)
        assertEquals(52428800L, info.apkSize)
        assertTrue(info.apkDownloadUrl.endsWith("/cinetra-main-debug.apk"))
        assertEquals(1, recordedCalls.size)
        val (url, headers, followRedirects) = recordedCalls.first()
        assertEquals(GithubUpdater.API_LATEST_RELEASE_URL, url)
        assertEquals("Cinetra Android/1.6.3", headers[GithubUpdater.HEADER_USER_AGENT])
        assertEquals("application/vnd.github+json", headers[GithubUpdater.HEADER_ACCEPT])
        assertTrue(followRedirects)
    }

    @Test
    fun `API 403 falls back to releases latest redirect and finds main APK update`() = runTest {
        val calls = mutableListOf<Pair<String, Boolean>>()
        val fetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse {
                calls += url to followRedirects
                return when (url) {
                    GithubUpdater.API_LATEST_RELEASE_URL -> UpdateHttpResponse(code = 403, body = "{\"message\":\"rate limit exceeded\"}")
                    GithubUpdater.WEB_LATEST_RELEASE_URL -> UpdateHttpResponse(
                        code = 302,
                        locationHeader = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/v1.6.4",
                    )
                    else -> UpdateHttpResponse(code = 404)
                }
            }
        }

        val result = GithubUpdater.fetchLatestRelease(appVersion = "1.6.2", fetcher = fetcher)
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("1.6.4", info.versionName)
        assertEquals(UpdateSource.REDIRECT, info.source)
        assertEquals(
            "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-main-debug.apk",
            info.apkDownloadUrl,
        )
        assertEquals(0L, info.apkSize)
        assertTrue(info.releaseNotes.isNotBlank())
        assertEquals(GithubUpdater.API_LATEST_RELEASE_URL to true, calls[0])
        assertEquals(GithubUpdater.WEB_LATEST_RELEASE_URL to false, calls[1])
    }

    @Test
    fun `API 429 and bad redirect fall back to releases atom feed`() = runTest {
        val atomXml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <link href="https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/tag/1.6.4"/>
                <content type="html">&lt;p&gt;Atom fallback notes&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        val fetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse = when (url) {
                GithubUpdater.API_LATEST_RELEASE_URL -> UpdateHttpResponse(code = 429)
                GithubUpdater.WEB_LATEST_RELEASE_URL -> UpdateHttpResponse(code = 302, locationHeader = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases")
                GithubUpdater.RELEASES_ATOM_URL -> UpdateHttpResponse(code = 200, body = atomXml)
                else -> UpdateHttpResponse(code = 404)
            }
        }

        val result = GithubUpdater.fetchLatestRelease(appVersion = "1.6.3", fetcher = fetcher)
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("1.6.4", info.versionName)
        assertEquals(UpdateSource.ATOM, info.source)
        assertEquals("Atom fallback notes", info.releaseNotes)
        assertEquals(
            "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/1.6.4/cinetra-main-debug.apk",
            info.apkDownloadUrl,
        )
    }

    @Test
    fun `all sources failing returns user-friendly error without raw HTTP 403`() = runTest {
        val rateLimitedFetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse = UpdateHttpResponse(code = 403)
        }
        val rateLimitErr = GithubUpdater.fetchLatestRelease("1.6.3", rateLimitedFetcher).exceptionOrNull()
        assertNotNull(rateLimitErr)
        assertTrue(rateLimitErr is UpdateCheckException)
        assertFalse(rateLimitErr!!.message.orEmpty().contains("HTTP 403"))
        assertFalse(rateLimitErr.message.orEmpty().contains("403"))

        val offlineFetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse = throw IOException("No internet")
        }
        val offlineErr = GithubUpdater.fetchLatestRelease("1.6.3", offlineFetcher).exceptionOrNull()
        assertNotNull(offlineErr)
        assertTrue(offlineErr is UpdateCheckException)
        assertTrue(offlineErr!!.message.orEmpty().contains("internet connection", ignoreCase = true))

        val malformedFetcher = object : UpdateHttpFetcher {
            override suspend fun get(
                url: String,
                headers: Map<String, String>,
                followRedirects: Boolean,
            ): UpdateHttpResponse = UpdateHttpResponse(code = 200, body = "{not valid json/xml")
        }
        val malformedErr = GithubUpdater.fetchLatestRelease("1.6.3", malformedFetcher).exceptionOrNull()
        assertNotNull(malformedErr)
        assertTrue(malformedErr is UpdateCheckException)
    }

    @Test
    fun `later dismissal for 1_6_3 does not suppress 1_6_4 and manual check bypasses dismissal`() {
        assertTrue(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.4",
                installedVersion = "1.6.2",
                dismissedVersion = "v1.6.3",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = false,
            )
        )
        assertFalse(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.3",
                installedVersion = "1.6.2",
                dismissedVersion = "1.6.3",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = false,
            )
        )
        assertTrue(
            AppUpdatePolicy.shouldOfferUpdate(
                remoteVersion = "1.6.3",
                installedVersion = "1.6.2",
                dismissedVersion = "1.6.3",
                dismissedDate = "2026-12-13",
                todayDate = "2026-12-13",
                manualCheck = true,
            )
        )
    }

    @Test
    fun `shouldAutoCheck respects 6-hour throttle and recovers after interval`() {
        val base = 1_000_000L
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = 0L, nowMs = base))
        assertFalse(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base, nowMs = base + 5 * 60 * 60 * 1000L))
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base, nowMs = base + 6 * 60 * 60 * 1000L))
        assertTrue(AppUpdatePolicy.shouldAutoCheck(lastCheckMs = base + 10_000L, nowMs = base))
    }

    @Test
    fun `selectMainApkAsset selects main APK and strictly rejects admin APK`() {
        val adminOnly = listOf(
            GithubAssetDto(
                name = "cinetra-admin-debug.apk",
                browserDownloadUrl = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-admin-debug.apk",
                size = 10_000_000L,
            )
        )
        assertEquals(null, GithubUpdater.selectMainApkAsset(adminOnly))

        val disguisedAdmin = listOf(
            GithubAssetDto(
                name = "cinetra-main-debug.apk",
                browserDownloadUrl = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-admin-debug.apk",
                size = 10_000_000L,
            )
        )
        assertEquals(null, GithubUpdater.selectMainApkAsset(disguisedAdmin))

        val both = listOf(
            GithubAssetDto(
                name = "cinetra-admin-debug.apk",
                browserDownloadUrl = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-admin-debug.apk",
                size = 10_000_000L,
            ),
            GithubAssetDto(
                name = "cinetra-main-debug.apk",
                browserDownloadUrl = "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-main-debug.apk",
                size = 45_000_000L,
            ),
        )
        assertEquals("cinetra-main-debug.apk", GithubUpdater.selectMainApkAsset(both)?.name)
        assertEquals(
            "https://github.com/kawliyagang-ui/Anik-s-Cinetra/releases/download/v1.6.4/cinetra-main-debug.apk",
            GithubUpdater.buildMainApkDownloadUrl("v1.6.4"),
        )
    }
}
