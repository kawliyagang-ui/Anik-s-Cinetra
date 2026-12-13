package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progressPercent: Int, val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data class Verifying(val file: File) : UpdateDownloadState
    data class ReadyToInstall(val file: File) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

object AppInstaller {
    fun launchInstaller(context: Context, apkFile: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                } catch (ignored: Exception) {
                }
            }
        }
    }

    fun openReleasesPage(context: Context, url: String = GithubUpdater.RELEASES_PAGE_URL) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        expectedSize: Long,
        onProgress: (progressPercent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        var fos: FileOutputStream? = null
        val file = File(context.cacheDir, "cinetra_update.apk")
        try {
            if (file.exists()) file.delete()

            val url = URL(downloadUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty(
                    GithubUpdater.HEADER_USER_AGENT,
                    GithubUpdater.buildUserAgent(com.example.BuildConfig.VERSION_NAME),
                )
                connect()
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download server returned HTTP $responseCode"))
            }

            val contentLength = connection.contentLengthLong.let { if (it > 0L) it else expectedSize }
            val inputStream = connection.inputStream
            val out = FileOutputStream(file)
            fos = out

            val buffer = ByteArray(8_192)
            var downloadedBytes = 0L
            var bytesRead: Int
            var lastReportedPercent = -1

            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                if (!coroutineContext.isActive) {
                    out.close()
                    fos = null
                    file.delete()
                    return@withContext Result.failure(Exception("Download cancelled"))
                }
                out.write(buffer, 0, bytesRead)
                downloadedBytes += bytesRead

                val percent = if (contentLength > 0L) {
                    ((downloadedBytes * 100L) / contentLength).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                if (percent != lastReportedPercent || downloadedBytes == contentLength) {
                    lastReportedPercent = percent
                    onProgress(percent, downloadedBytes, contentLength)
                }
            }
            out.flush()
            out.close()
            fos = null

            val actualSize = file.length()
            // Verify size if expected size is known and > 0
            if (expectedSize > 0L && actualSize != expectedSize) {
                file.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK size mismatch ($actualSize vs expected $expectedSize)"))
            }
            if (actualSize <= 0L) {
                file.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK is empty"))
            }

            Result.success(file)
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { fos?.close() }
            runCatching { if (file.exists()) file.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { fos?.close() }
            runCatching { if (file.exists()) file.delete() }
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
