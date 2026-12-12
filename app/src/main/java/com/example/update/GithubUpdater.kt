package com.example.update

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET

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

data class GithubReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSize: Long,
)

interface GithubReleasesApi {
    @GET("repos/kawliyagang-ui/Anik-s-Cinetra/releases/latest")
    suspend fun getLatestRelease(): GithubReleaseDto
}

object GithubUpdater {
    private val api: GithubReleasesApi by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GithubReleasesApi::class.java)
    }

    suspend fun fetchLatestRelease(): Result<GithubReleaseInfo> = withContext(Dispatchers.IO) {
        try {
            val dto = api.getLatestRelease()
            val rawTag = dto.tagName.orEmpty().trim()
            val cleanVersion = normalizeVersion(rawTag)
            if (cleanVersion.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Invalid release tag name: '$rawTag'"))
            }
            val apkAsset = dto.assets.find { it.name.orEmpty().equals("cinetra-main-debug.apk", ignoreCase = true) }
                ?: dto.assets.find { it.name.orEmpty().endsWith(".apk", ignoreCase = true) }
                ?: return@withContext Result.failure(IllegalStateException("No debug APK asset found in release ${dto.tagName}"))

            val downloadUrl = apkAsset.browserDownloadUrl.orEmpty()
            if (downloadUrl.isBlank()) {
                return@withContext Result.failure(IllegalStateException("APK download URL is blank"))
            }

            Result.success(
                GithubReleaseInfo(
                    versionName = cleanVersion,
                    releaseNotes = dto.body?.trim()?.ifBlank { "Performance improvements and bug fixes." }
                        ?: "Performance improvements and bug fixes.",
                    apkDownloadUrl = downloadUrl,
                    apkSize = apkAsset.size,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun normalizeVersion(raw: String): String {
        var v = raw.trim()
        if (v.startsWith("v", ignoreCase = true)) {
            v = v.drop(1)
        }
        return v.trim()
    }

    /**
     * Compares two version strings (e.g. "1.6" vs "1.7", "1.6.0" vs "1.6.1").
     * Returns positive if remote > installed, zero if equal, negative if remote < installed.
     */
    fun compareVersions(remote: String, installed: String): Int {
        val cleanRemote = normalizeVersion(remote)
        val cleanInstalled = normalizeVersion(installed)
        if (cleanRemote == cleanInstalled) return 0

        val rParts = cleanRemote.split('.').map { it.toIntOrNull() ?: 0 }
        val iParts = cleanInstalled.split('.').map { it.toIntOrNull() ?: 0 }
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
        return compareVersions(remote, installed) > 0
    }
}
