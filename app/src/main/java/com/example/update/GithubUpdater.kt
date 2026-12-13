package com.example.update

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import org.w3c.dom.Element
import org.w3c.dom.Node

@JsonClass(generateAdapter = true)
data class GithubReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val assets: List<GithubAssetDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GithubAssetDto(
    val name: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null,
    val size: Long = 0L,
)

enum class UpdateSource {
    API,
    REDIRECT,
    ATOM,
}

data class GithubReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSize: Long,
    val tagName: String = "v$versionName",
    val source: UpdateSource = UpdateSource.API,
)

data class UpdateHttpResponse(
    val code: Int,
    val body: String = "",
    val locationHeader: String? = null,
)

interface UpdateHttpFetcher {
    suspend fun get(
        url: String,
        headers: Map<String, String>,
        followRedirects: Boolean,
    ): UpdateHttpResponse
}

class UpdateCheckException(
    val userMessage: String,
    val diagnosticSummary: String = userMessage,
    cause: Throwable? = null,
) : Exception(userMessage, cause)

object GithubUpdater {
    const val GITHUB_OWNER = "kawliyagang-ui"
    const val GITHUB_REPO = "Anik-s-Cinetra"
    const val MAIN_APK_ASSET_NAME = "cinetra-main-debug.apk"
    const val API_LATEST_RELEASE_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val WEB_LATEST_RELEASE_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val RELEASES_ATOM_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases.atom"
    const val RELEASES_PAGE_URL = WEB_LATEST_RELEASE_URL

    const val HEADER_USER_AGENT = "User-Agent"
    const val HEADER_ACCEPT = "Accept"
    const val HEADER_GITHUB_API_VERSION = "X-GitHub-Api-Version"
    const val GITHUB_API_ACCEPT_VALUE = "application/vnd.github+json"
    const val GITHUB_API_VERSION_VALUE = "2022-11-28"
    const val ATOM_ACCEPT_VALUE = "application/atom+xml, application/xml;q=0.9, */*;q=0.8"

    internal const val DEFAULT_RELEASE_NOTES =
        "A new version of Cinetra is available. Tap Update Now to download and install."
    private val VERSION_PATTERN = Regex("^\\d+(?:\\.\\d+)*$")
    private val SAFE_TAG_PATTERN = Regex("^[vV]?\\d+(?:\\.\\d+)*$")
    private val HTML_TAG_PATTERN = Regex("<[^>]+>")
    private val NUMERIC_ENTITY_PATTERN = Regex("&#(x?[0-9a-fA-F]+);")
    private val MULTI_NEWLINE_PATTERN = Regex("\\n{3,}")

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val releaseDtoAdapter by lazy {
        moshi.adapter(GithubReleaseDto::class.java)
    }

    private val baseClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private val noRedirectClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    val defaultFetcher: UpdateHttpFetcher = object : UpdateHttpFetcher {
        override suspend fun get(
            url: String,
            headers: Map<String, String>,
            followRedirects: Boolean,
        ): UpdateHttpResponse = withContext(Dispatchers.IO) {
            val requestBuilder = Request.Builder().url(url).get()
            headers.forEach { (key, value) ->
                requestBuilder.header(key, value)
            }
            val client = if (followRedirects) baseClient else noRedirectClient
            client.newCall(requestBuilder.build()).execute().use { response ->
                val isRedirect = response.code in 300..399
                val body = if (!followRedirects && isRedirect) {
                    ""
                } else {
                    response.body?.string().orEmpty()
                }
                UpdateHttpResponse(
                    code = response.code,
                    body = body,
                    locationHeader = response.header("Location"),
                )
            }
        }
    }

    fun buildUserAgent(appVersion: String): String {
        val cleaned = appVersion.trim().ifBlank { "1.0" }
        return "Cinetra Android/$cleaned"
    }

    fun buildApiHeaders(appVersion: String): Map<String, String> = mapOf(
        HEADER_USER_AGENT to buildUserAgent(appVersion),
        HEADER_ACCEPT to GITHUB_API_ACCEPT_VALUE,
        HEADER_GITHUB_API_VERSION to GITHUB_API_VERSION_VALUE,
    )

    fun buildRedirectHeaders(appVersion: String): Map<String, String> = mapOf(
        HEADER_USER_AGENT to buildUserAgent(appVersion),
    )

    fun buildAtomHeaders(appVersion: String): Map<String, String> = mapOf(
        HEADER_USER_AGENT to buildUserAgent(appVersion),
        HEADER_ACCEPT to ATOM_ACCEPT_VALUE,
    )

    /**
     * Checks for the latest Cinetra main release using a resilient unauthenticated chain:
     * 1. GitHub REST API (gives release notes, exact asset URL, and APK size for verification).
     * 2. `releases/latest` HTTP redirect Location header (immune to API 60 req/hr limit).
     * 3. `releases.atom` Atom feed (secondary non-API fallback with release notes if available).
     *
     * On API HTTP 403/429 (or any source failure/malformed response), automatically falls back
     * to the next source instead of aborting the check.
     */
    suspend fun fetchLatestRelease(
        appVersion: String = BuildConfig.VERSION_NAME,
        fetcher: UpdateHttpFetcher = defaultFetcher,
    ): Result<GithubReleaseInfo> = withContext(Dispatchers.IO) {
        val failures = mutableListOf<String>()
        var sawRateLimitOrBlock = false
        var sawNetworkFailure = false
        var sawMalformed = false

        // 1. Primary: GitHub REST API
        try {
            val response = fetcher.get(
                url = API_LATEST_RELEASE_URL,
                headers = buildApiHeaders(appVersion),
                followRedirects = true,
            )
            when {
                response.code in 200..299 -> {
                    val parsed = parseReleaseJson(response.body)
                    if (parsed.isSuccess) return@withContext parsed
                    sawMalformed = true
                    failures += "api:parse_error(${parsed.exceptionOrNull()?.message})"
                }
                response.code == 403 || response.code == 429 -> {
                    sawRateLimitOrBlock = true
                    failures += "api:http_${response.code}"
                }
                else -> {
                    failures += "api:http_${response.code}"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            sawNetworkFailure = true
            failures += "api:io_error"
        } catch (e: Exception) {
            sawMalformed = true
            failures += "api:error"
        }

        // 2. Fallback 1: GitHub Releases /latest redirect Location header
        try {
            val response = fetcher.get(
                url = WEB_LATEST_RELEASE_URL,
                headers = buildRedirectHeaders(appVersion),
                followRedirects = false,
            )
            val tagFromLocation = parseTagFromLocationHeader(response.locationHeader)
            when {
                tagFromLocation != null -> {
                    val info = buildFallbackReleaseInfo(
                        rawTag = tagFromLocation,
                        releaseNotes = DEFAULT_RELEASE_NOTES,
                        source = UpdateSource.REDIRECT,
                    )
                    if (info != null) return@withContext Result.success(info)
                    sawMalformed = true
                    failures += "redirect:invalid_url"
                }
                response.code == 403 || response.code == 429 -> {
                    sawRateLimitOrBlock = true
                    failures += "redirect:http_${response.code}"
                }
                response.code in 300..399 -> {
                    sawMalformed = true
                    failures += "redirect:invalid_location"
                }
                else -> {
                    failures += "redirect:http_${response.code}"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            sawNetworkFailure = true
            failures += "redirect:io_error"
        } catch (e: Exception) {
            sawMalformed = true
            failures += "redirect:error"
        }

        // 3. Fallback 2: GitHub Releases Atom feed
        try {
            val response = fetcher.get(
                url = RELEASES_ATOM_URL,
                headers = buildAtomHeaders(appVersion),
                followRedirects = true,
            )
            when {
                response.code in 200..299 -> {
                    val parsed = parseLatestReleaseFromAtom(response.body)
                    if (parsed.isSuccess) return@withContext parsed
                    sawMalformed = true
                    failures += "atom:parse_error(${parsed.exceptionOrNull()?.message})"
                }
                response.code == 403 || response.code == 429 -> {
                    sawRateLimitOrBlock = true
                    failures += "atom:http_${response.code}"
                }
                else -> {
                    failures += "atom:http_${response.code}"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            sawNetworkFailure = true
            failures += "atom:io_error"
        } catch (e: Exception) {
            sawMalformed = true
            failures += "atom:error"
        }

        val userMessage = when {
            sawNetworkFailure && !sawRateLimitOrBlock && !sawMalformed ->
                "Unable to check for updates right now. Please check your internet connection or open the download page directly."
            sawRateLimitOrBlock ->
                "Update server is temporarily busy or blocked. Please try again in a few minutes or open the download page directly."
            sawMalformed ->
                "Couldn't read release information right now. Please try again later or open the download page directly."
            else ->
                "Unable to check for updates right now. Please try again or open the download page directly."
        }
        Result.failure(
            UpdateCheckException(
                userMessage = userMessage,
                diagnosticSummary = failures.joinToString(", "),
            )
        )
    }

    fun parseReleaseJson(json: String): Result<GithubReleaseInfo> {
        if (json.isBlank()) {
            return Result.failure(IllegalStateException("Empty API response"))
        }
        return try {
            val dto = releaseDtoAdapter.fromJson(json)
                ?: return Result.failure(IllegalStateException("Malformed release JSON"))
            val rawTag = dto.tagName.orEmpty().trim()
            if (!isValidVersion(rawTag)) {
                return Result.failure(IllegalStateException("Invalid release tag: '$rawTag'"))
            }
            val cleanVersion = normalizeVersion(rawTag)
            val apkAsset = selectMainApkAsset(dto.assets)
                ?: return Result.failure(IllegalStateException("No main APK asset found in release $rawTag"))
            val downloadUrl = apkAsset.browserDownloadUrl.orEmpty().trim()
            if (!isSafeMainApkUrl(downloadUrl)) {
                return Result.failure(IllegalStateException("Invalid main APK download URL"))
            }
            val notes = dto.body?.trim()?.ifBlank { DEFAULT_RELEASE_NOTES } ?: DEFAULT_RELEASE_NOTES
            Result.success(
                GithubReleaseInfo(
                    versionName = cleanVersion,
                    releaseNotes = notes,
                    apkDownloadUrl = downloadUrl,
                    apkSize = apkAsset.size.coerceAtLeast(0L),
                    tagName = rawTag,
                    source = UpdateSource.API,
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to parse release JSON", e))
        }
    }

    /**
     * Parses a release tag (e.g. `v1.6.4` or `1.6.4`) from a GitHub `/releases/latest`
     * HTTP redirect `Location` header. Returns null if missing, malformed, or not a valid version.
     */
    fun parseTagFromLocationHeader(location: String?): String? {
        val raw = location?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val withoutQuery = raw.substringBefore('?').substringBefore('#')
        val marker = "/releases/tag/"
        val markerIdx = withoutQuery.indexOf(marker, ignoreCase = true)
        if (markerIdx < 0) return null

        val afterMarker = withoutQuery.substring(markerIdx + marker.length).trimEnd('/')
        if (afterMarker.isEmpty() || afterMarker.contains('/') || afterMarker.contains('\\') || afterMarker.contains("..")) {
            return null
        }

        // Verify the host if an absolute URL is provided
        if (withoutQuery.startsWith("http://", ignoreCase = true) || withoutQuery.startsWith("https://", ignoreCase = true)) {
            if (!withoutQuery.startsWith("https://github.com/$GITHUB_OWNER/$GITHUB_REPO/", ignoreCase = true)) {
                return null
            }
        } else if (!withoutQuery.startsWith("/$GITHUB_OWNER/$GITHUB_REPO/", ignoreCase = true)) {
            return null
        }

        val decoded = runCatching {
            URLDecoder.decode(afterMarker, StandardCharsets.UTF_8.name())
        }.getOrNull()?.trim().orEmpty()

        return if (SAFE_TAG_PATTERN.matches(decoded) && isValidVersion(decoded)) {
            decoded
        } else {
            null
        }
    }

    /**
     * Builds the standard public download URL for the main APK asset given a verified release tag.
     * Never returns an Admin APK URL.
     */
    fun buildMainApkDownloadUrl(rawTag: String): String? {
        val cleanTag = rawTag.trim()
        if (!SAFE_TAG_PATTERN.matches(cleanTag) || !isValidVersion(cleanTag)) return null
        return "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/$cleanTag/$MAIN_APK_ASSET_NAME"
    }

    private fun buildFallbackReleaseInfo(
        rawTag: String,
        releaseNotes: String,
        source: UpdateSource,
    ): GithubReleaseInfo? {
        val downloadUrl = buildMainApkDownloadUrl(rawTag) ?: return null
        val cleanVersion = normalizeVersion(rawTag)
        if (!isValidVersion(cleanVersion)) return null
        return GithubReleaseInfo(
            versionName = cleanVersion,
            releaseNotes = releaseNotes.trim().ifBlank { DEFAULT_RELEASE_NOTES },
            apkDownloadUrl = downloadUrl,
            apkSize = 0L,
            tagName = rawTag.trim(),
            source = source,
        )
    }

    /**
     * Parses the public GitHub `releases.atom` XML feed and returns the highest valid
     * semantic version release. Malformed entries are ignored safely.
     */
    fun parseLatestReleaseFromAtom(xml: String): Result<GithubReleaseInfo> {
        if (xml.isBlank()) {
            return Result.failure(IllegalStateException("Empty Atom feed"))
        }
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            }
            val builder = factory.newDocumentBuilder()
            val document = builder.parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
            val entries = document.getElementsByTagName("entry")
            if (entries.length == 0) {
                return Result.failure(IllegalStateException("No entries in Atom feed"))
            }

            var bestCandidate: GithubReleaseInfo? = null
            for (i in 0 until entries.length) {
                val entry = entries.item(i) as? Element ?: continue
                val tag = extractTagFromAtomEntry(entry) ?: continue
                val notes = extractNotesFromAtomEntry(entry)
                val candidate = buildFallbackReleaseInfo(
                    rawTag = tag,
                    releaseNotes = notes,
                    source = UpdateSource.ATOM,
                ) ?: continue

                if (bestCandidate == null || compareVersions(candidate.versionName, bestCandidate.versionName) > 0) {
                    bestCandidate = candidate
                }
            }

            if (bestCandidate != null) {
                Result.success(bestCandidate)
            } else {
                Result.failure(IllegalStateException("No valid release tags found in Atom feed"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to parse Atom feed", e))
        }
    }

    private fun extractTagFromAtomEntry(entry: Element): String? {
        val links = entry.getElementsByTagName("link")
        for (j in 0 until links.length) {
            val linkEl = links.item(j) as? Element ?: continue
            val href = linkEl.getAttribute("href")
            val fromHref = parseTagFromLocationHeader(href)
            if (fromHref != null) return fromHref
        }
        val idText = firstChildText(entry, "id")
        if (idText.isNotBlank()) {
            val fromSlash = idText.substringAfterLast('/').trim()
            if (SAFE_TAG_PATTERN.matches(fromSlash) && isValidVersion(fromSlash)) {
                return fromSlash
            }
        }
        return null
    }

    private fun extractNotesFromAtomEntry(entry: Element): String {
        val rawContent = firstChildText(entry, "content")
        val cleaned = cleanHtmlToPlainText(rawContent)
        if (cleaned.isNotBlank()) return cleaned
        return DEFAULT_RELEASE_NOTES
    }

    private fun firstChildText(parent: Element, tagName: String): String {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && node.nodeName.equals(tagName, ignoreCase = true)) {
                return node.textContent.orEmpty()
            }
        }
        return ""
    }

    internal fun cleanHtmlToPlainText(html: String): String {
        if (html.isBlank()) return ""
        val withLineBreaks = html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "• ")
            .replace(Regex("</li>", RegexOption.IGNORE_CASE), "\n")
            .replace(HTML_TAG_PATTERN, "")
        return decodeHtmlEntities(withLineBreaks)
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(MULTI_NEWLINE_PATTERN, "\n\n")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        var result = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
        result = NUMERIC_ENTITY_PATTERN.replace(result) { match ->
            val codeStr = match.groupValues[1]
            val codePoint = if (codeStr.startsWith("x", ignoreCase = true)) {
                codeStr.drop(1).toIntOrNull(16)
            } else {
                codeStr.toIntOrNull(10)
            }
            if (codePoint != null && codePoint in 1..0x10FFFF) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        return result
    }

    /**
     * Selects the public main app APK asset from a GitHub release.
     * Prefers `cinetra-main-debug.apk` (case-insensitive) and strictly excludes
     * any APK whose filename or URL contains "admin".
     */
    fun selectMainApkAsset(assets: List<GithubAssetDto>): GithubAssetDto? {
        val exactMain = assets.find { asset ->
            val name = asset.name.orEmpty()
            val url = asset.browserDownloadUrl.orEmpty()
            name.equals(MAIN_APK_ASSET_NAME, ignoreCase = true) &&
                !name.contains("admin", ignoreCase = true) &&
                !url.substringAfterLast('/').contains("admin", ignoreCase = true)
        }
        if (exactMain != null) return exactMain
        return assets.find { asset ->
            val name = asset.name.orEmpty()
            val url = asset.browserDownloadUrl.orEmpty()
            name.endsWith(".apk", ignoreCase = true) &&
                !name.contains("admin", ignoreCase = true) &&
                !url.substringAfterLast('/').contains("admin", ignoreCase = true)
        }
    }

    internal fun isSafeMainApkUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val lastSegment = trimmed.substringBefore('?').substringBefore('#').substringAfterLast('/')
        return lastSegment.endsWith(".apk", ignoreCase = true) &&
            !lastSegment.contains("admin", ignoreCase = true)
    }

    fun normalizeVersion(raw: String): String {
        var v = raw.trim()
        if (v.startsWith("v", ignoreCase = true)) {
            v = v.drop(1)
        }
        return v.trim()
    }

    internal fun parseVersionParts(raw: String): List<Int>? {
        val clean = normalizeVersion(raw)
        if (!VERSION_PATTERN.matches(clean)) return null
        val parts = clean.split('.').map { segment ->
            segment.toIntOrNull() ?: return null
        }
        return parts.ifEmpty { null }
    }

    fun isValidVersion(raw: String): Boolean = parseVersionParts(raw) != null

    /**
     * Compares two semantic version strings (e.g. "1.6.4" vs "1.6.3", "v1.7" vs "1.6").
     * Returns positive if remote > installed, zero if equal or either is malformed,
     * negative if remote < installed.
     */
    fun compareVersions(remote: String, installed: String): Int {
        val rParts = parseVersionParts(remote) ?: return 0
        val iParts = parseVersionParts(installed) ?: return 0
        val maxLen = maxOf(rParts.size, iParts.size)

        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val inf = iParts.getOrElse(i) { 0 }
            if (r != inf) {
                return r.compareTo(inf)
            }
        }
        return 0
    }

    fun isNewerVersion(remote: String, installed: String): Boolean {
        if (!isValidVersion(remote) || !isValidVersion(installed)) return false
        return compareVersions(remote, installed) > 0
    }

    fun isNewerUpdate(
        remoteVersion: String,
        installedVersion: String,
        remoteVersionCode: Int? = null,
        installedVersionCode: Int? = null,
    ): Boolean {
        if (!isValidVersion(remoteVersion)) return false
        if (remoteVersionCode != null && installedVersionCode != null && remoteVersionCode != installedVersionCode) {
            return remoteVersionCode > installedVersionCode
        }
        return isNewerVersion(remoteVersion, installedVersion)
    }
}
