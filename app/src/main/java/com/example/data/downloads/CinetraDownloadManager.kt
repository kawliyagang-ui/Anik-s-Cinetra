package com.example.data.downloads

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.util.Log
import com.cinetra.shared.util.UrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DownloadRequestSpec(
    val id: String,
    val mediaType: String, // "movie" or "episode"
    val contentId: String,
    val tmdbId: Long? = null,
    val anilistId: Long? = null,
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val title: String,
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val providerName: String = "StreamRip",
    val candidateUrls: List<String>,
    val userAgent: String? = null,
    val cookieHeader: String? = null,
    val referer: String? = null,
)

sealed interface DownloadStartOutcome {
    data class Started(val downloadId: String, val resolvedUrl: String) : DownloadStartOutcome
    data class RequiresInteractiveBrowser(val pageUrl: String, val reason: String) : DownloadStartOutcome
    data class Failed(val reason: String) : DownloadStartOutcome
}

class CinetraDownloadManager(
    private val context: Context,
    private val repository: DownloadsRepository,
) {
    private companion object {
        const val TAG = "CinetraDownloadMgr"
        const val BUFFER_SIZE = 64 * 1024
        const val MIN_VALID_VIDEO_BYTES = 10_000L
        const val PROGRESS_UPDATE_INTERVAL_MS = 350L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    init {
        scope.launch {
            // If app process restarted while downloads were running, convert them cleanly to PAUSED
            repository.getInFlightDownloads().forEach { stale ->
                if (!activeJobs.containsKey(stale.id)) {
                    repository.upsert(
                        stale.copy(
                            status = DownloadStatus.PAUSED,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    )
                }
            }
        }
    }

    /**
     * Probes candidate HTTPS URLs in order.
     * - If any URL responds with a direct downloadable video file (non-HTML, valid video MIME/bytes),
     *   immediately starts the resumable in-app download into Cinetra's local storage.
     * - If a candidate returns an interactive HTML webpage (such as streamrip.fun),
     *   never saves HTML as a video; returns RequiresInteractiveBrowser so the UI can show
     *   the in-app StreamRip resolver or explain the limitation transparently.
     */
    suspend fun initiateDownload(spec: DownloadRequestSpec): DownloadStartOutcome = withContext(Dispatchers.IO) {
        val validUrls = spec.candidateUrls.map { it.trim() }.filter { UrlValidator.isValidHttpsUrl(it) }.distinct()
        if (validUrls.isEmpty()) {
            return@withContext DownloadStartOutcome.Failed("No valid HTTPS download source URL is available.")
        }

        var firstInteractiveUrl: String? = null
        var firstInteractiveReason: String? = null
        var lastError: String? = null

        for (candidateUrl in validUrls) {
            when (val probe = probeHttpsUrl(candidateUrl, spec.userAgent, spec.cookieHeader, spec.referer)) {
                is ProbeOutcome.DirectMedia -> {
                    startTransfer(spec, probe)
                    return@withContext DownloadStartOutcome.Started(spec.id, probe.finalUrl)
                }

                is ProbeOutcome.InteractiveHtml -> {
                    if (firstInteractiveUrl == null) {
                        firstInteractiveUrl = probe.finalUrl
                        firstInteractiveReason = probe.reason
                    }
                }

                is ProbeOutcome.Error -> {
                    lastError = probe.reason
                }
            }
        }

        if (firstInteractiveUrl != null) {
            return@withContext DownloadStartOutcome.RequiresInteractiveBrowser(
                pageUrl = firstInteractiveUrl,
                reason = firstInteractiveReason
                    ?: "StreamRip returned an interactive webpage instead of a direct video file.",
            )
        }

        DownloadStartOutcome.Failed(lastError ?: "Unable to resolve a downloadable video file from the provider.")
    }

    fun pauseDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val current = repository.getDownload(id) ?: return@launch
            if (current.status != DownloadStatus.COMPLETED) {
                val partBytes = current.tempFilePath.takeIf { it.isNotBlank() }?.let { File(it).length() } ?: current.downloadedBytes
                repository.upsert(
                    current.copy(
                        status = DownloadStatus.PAUSED,
                        downloadedBytes = partBytes,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    fun resumeDownload(id: String) {
        if (activeJobs[id]?.isActive == true) return
        scope.launch {
            val current = repository.getDownload(id) ?: return@launch
            if (current.isCompletedPlayable && File(current.localFilePath).exists()) return@launch
            if (!UrlValidator.isValidHttpsUrl(current.sourceUrl)) {
                repository.upsert(
                    current.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = "Missing direct HTTPS video URL.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                )
                return@launch
            }
            launchTransferJob(current, userAgent = null, cookieHeader = null, referer = null)
        }
    }

    fun retryDownload(id: String) {
        resumeDownload(id)
    }

    fun cancelDownload(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val current = repository.getDownload(id)
            if (current != null) {
                deleteFileQuietly(current.tempFilePath)
                if (!current.isCompletedPlayable) {
                    repository.deleteById(id)
                }
            }
        }
    }

    fun deleteCompletedOrAny(id: String) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            val current = repository.getDownload(id)
            if (current != null) {
                deleteFileQuietly(current.localFilePath)
                deleteFileQuietly(current.tempFilePath)
                repository.deleteById(id)
            }
        }
    }

    private sealed interface ProbeOutcome {
        data class DirectMedia(
            val finalUrl: String,
            val mimeType: String,
            val contentLength: Long,
            val supportsRange: Boolean,
            val eTag: String?,
            val extension: String,
        ) : ProbeOutcome

        data class InteractiveHtml(val finalUrl: String, val reason: String) : ProbeOutcome
        data class Error(val reason: String) : ProbeOutcome
    }

    private fun probeHttpsUrl(
        url: String,
        userAgent: String?,
        cookieHeader: String?,
        referer: String?,
    ): ProbeOutcome {
        return try {
            val builder = Request.Builder().url(url).get()
            if (!userAgent.isNullOrBlank()) builder.header("User-Agent", userAgent)
            if (!cookieHeader.isNullOrBlank()) builder.header("Cookie", cookieHeader)
            if (!referer.isNullOrBlank()) builder.header("Referer", referer)

            httpClient.newCall(builder.build()).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!UrlValidator.isValidHttpsUrl(finalUrl)) {
                    return ProbeOutcome.Error("Redirected to non-HTTPS URL; blocked for security.")
                }
                if (!response.isSuccessful) {
                    return ProbeOutcome.Error("Provider returned HTTP ${response.code}.")
                }

                val contentType = response.header("Content-Type")
                val disposition = response.header("Content-Disposition")
                val acceptRanges = response.header("Accept-Ranges")
                val contentLength = response.body?.contentLength() ?: -1L
                val eTag = response.header("ETag")

                val headBuffer = ByteArray(512)
                val source = response.body?.source()
                var headLen = 0
                if (source != null) {
                    val peek = source.peek()
                    headLen = peek.read(headBuffer, 0, headBuffer.size).coerceAtLeast(0)
                }
                val headBytes = headBuffer.copyOf(headLen)

                if (DownloadValidator.isHtmlOrTextPayload(contentType, headBytes)) {
                    return ProbeOutcome.InteractiveHtml(
                        finalUrl = finalUrl,
                        reason = "StreamRip returned an interactive HTML webpage rather than a direct video file.",
                    )
                }

                val supportedMimeOrExt = DownloadValidator.isSupportedDirectMediaType(contentType, disposition, finalUrl)
                val validVideoBytes = DownloadValidator.isPlayableVideoSignature(headBytes)
                if (!supportedMimeOrExt && !validVideoBytes) {
                    return ProbeOutcome.Error("Unsupported file type (${contentType ?: "unknown"}). Expected a video stream.")
                }

                val ext = DownloadValidator.resolveExtension(contentType, disposition, finalUrl)
                val mime = contentType?.substringBefore(';')?.trim()?.ifBlank { "video/$ext" } ?: "video/$ext"
                val supportsRange = acceptRanges?.contains("bytes", ignoreCase = true) == true || contentLength > 0L

                ProbeOutcome.DirectMedia(
                    finalUrl = finalUrl,
                    mimeType = mime,
                    contentLength = contentLength,
                    supportsRange = supportsRange,
                    eTag = eTag,
                    extension = ext,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Probe failed for $url", e)
            ProbeOutcome.Error(e.localizedMessage ?: "Network probe failed.")
        }
    }

    private suspend fun startTransfer(spec: DownloadRequestSpec, probe: ProbeOutcome.DirectMedia) {
        val targetDir = resolveMediaDirectory(spec)
        targetDir.mkdirs()

        val baseName = if (spec.mediaType == "episode" && spec.seasonNumber != null && spec.episodeNumber != null) {
            "s${spec.seasonNumber}e${spec.episodeNumber}_${DownloadValidator.sanitizeFileName(spec.title)}"
        } else {
            DownloadValidator.sanitizeFileName(spec.title)
        }
        val finalFile = File(targetDir, "${baseName}.${probe.extension}")
        val tempFile = File(targetDir, "${baseName}.${probe.extension}.part")

        val now = System.currentTimeMillis()
        val existing = repository.getDownload(spec.id)
        val resumeBytes = if (probe.supportsRange && tempFile.exists()) tempFile.length() else 0L
        if (!probe.supportsRange && tempFile.exists()) {
            tempFile.delete()
        }

        val entity = DownloadedMediaEntity(
            id = spec.id,
            mediaType = spec.mediaType,
            contentId = spec.contentId,
            tmdbId = spec.tmdbId,
            anilistId = spec.anilistId,
            seriesId = spec.seriesId,
            seriesTitle = spec.seriesTitle,
            seasonNumber = spec.seasonNumber,
            episodeNumber = spec.episodeNumber,
            title = spec.title,
            overview = spec.overview,
            posterUrl = spec.posterUrl,
            backdropUrl = spec.backdropUrl,
            providerName = spec.providerName,
            sourceUrl = probe.finalUrl,
            mimeType = probe.mimeType,
            localFilePath = existing?.localFilePath.orEmpty(),
            tempFilePath = tempFile.absolutePath,
            status = DownloadStatus.DOWNLOADING,
            downloadedBytes = resumeBytes,
            totalBytes = probe.contentLength,
            supportsRange = probe.supportsRange,
            eTag = probe.eTag,
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            durationMs = existing?.durationMs ?: 0L,
            errorMessage = null,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now,
            lastWatchedAtMs = existing?.lastWatchedAtMs,
        )
        repository.upsert(entity)
        launchTransferJob(
            entity = entity,
            finalPath = finalFile.absolutePath,
            userAgent = spec.userAgent,
            cookieHeader = spec.cookieHeader,
            referer = spec.referer,
        )
    }

    private fun launchTransferJob(
        entity: DownloadedMediaEntity,
        finalPath: String? = null,
        userAgent: String?,
        cookieHeader: String?,
        referer: String?,
    ) {
        activeJobs.remove(entity.id)?.cancel()
        val job = scope.launch {
            val partFile = File(entity.tempFilePath.ifBlank {
                resolveDefaultPartPath(entity)
            })
            partFile.parentFile?.mkdirs()

            val resolvedFinalFile = File(finalPath ?: partFile.absolutePath.removeSuffix(".part"))
            try {
                var offset = if (entity.supportsRange && partFile.exists()) partFile.length() else 0L
                val reqBuilder = Request.Builder().url(entity.sourceUrl).get()
                if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
                if (!cookieHeader.isNullOrBlank()) reqBuilder.header("Cookie", cookieHeader)
                if (!referer.isNullOrBlank()) reqBuilder.header("Referer", referer)
                if (offset > 0L) {
                    reqBuilder.header("Range", "bytes=$offset-")
                    entity.eTag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Range", it) }
                }

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    val finalUrl = response.request.url.toString()
                    if (!UrlValidator.isValidHttpsUrl(finalUrl)) {
                        throw IllegalStateException("Redirected to insecure non-HTTPS URL.")
                    }
                    if (!response.isSuccessful && response.code != 206) {
                        if (response.code == 416 && offset > 0L) {
                            // Partial file size mismatch; restart clean
                            partFile.delete()
                            offset = 0L
                            throw IllegalStateException("Download range expired; tap Retry to restart cleanly.")
                        }
                        throw IllegalStateException("Download failed with HTTP ${response.code}.")
                    }

                    val body = response.body ?: throw IllegalStateException("Empty download response body.")
                    val isPartial = response.code == 206
                    if (!isPartial && offset > 0L) {
                        // Server ignored Range header; start from byte 0
                        partFile.delete()
                        offset = 0L
                    }

                    val contentLengthHeader = body.contentLength()
                    val expectedTotal = when {
                        isPartial && contentLengthHeader > 0L -> offset + contentLengthHeader
                        contentLengthHeader > 0L -> contentLengthHeader
                        else -> entity.totalBytes
                    }

                    val supportsRange = isPartial ||
                        response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    val responseContentType = response.header("Content-Type")

                    repository.upsert(
                        entity.copy(
                            status = DownloadStatus.DOWNLOADING,
                            downloadedBytes = offset,
                            totalBytes = expectedTotal,
                            supportsRange = supportsRange,
                            tempFilePath = partFile.absolutePath,
                            errorMessage = null,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    )

                    val buffer = ByteArray(BUFFER_SIZE)
                    var totalWritten = offset
                    var lastProgressUpdate = System.currentTimeMillis()
                    var verifiedFirstChunk = offset > 0L

                    body.byteStream().use { input ->
                        RandomAccessFile(partFile, "rw").use { raf ->
                            raf.seek(offset)
                            if (offset == 0L) {
                                raf.setLength(0L)
                            }
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                if (!verifiedFirstChunk && read > 0) {
                                    verifiedFirstChunk = true
                                    val head = buffer.copyOf(read.coerceAtMost(512))
                                    if (DownloadValidator.isHtmlOrTextPayload(responseContentType, head)) {
                                        partFile.delete()
                                        throw IllegalStateException("Provider returned an HTML webpage instead of a playable video file.")
                                    }
                                }
                                raf.write(buffer, 0, read)
                                totalWritten += read
                                val now = System.currentTimeMillis()
                                if (now - lastProgressUpdate >= PROGRESS_UPDATE_INTERVAL_MS) {
                                    lastProgressUpdate = now
                                    repository.updateProgress(
                                        id = entity.id,
                                        status = DownloadStatus.DOWNLOADING,
                                        downloadedBytes = totalWritten,
                                        totalBytes = expectedTotal,
                                    )
                                }
                            }
                        }
                    }

                    // Verification phase before marking COMPLETED
                    repository.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.VERIFYING,
                        downloadedBytes = totalWritten,
                        totalBytes = expectedTotal,
                    )

                    val verifiedDurationMs = verifyVideoFile(partFile, expectedTotal)
                    if (resolvedFinalFile.exists()) resolvedFinalFile.delete()
                    if (!partFile.renameTo(resolvedFinalFile)) {
                        partFile.copyTo(resolvedFinalFile, overwrite = true)
                        partFile.delete()
                    }

                    val completedNow = System.currentTimeMillis()
                    repository.upsert(
                        entity.copy(
                            status = DownloadStatus.COMPLETED,
                            localFilePath = resolvedFinalFile.absolutePath,
                            tempFilePath = "",
                            downloadedBytes = resolvedFinalFile.length(),
                            totalBytes = resolvedFinalFile.length(),
                            durationMs = verifiedDurationMs.coerceAtLeast(entity.durationMs),
                            errorMessage = null,
                            updatedAtMs = completedNow,
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Download error for ${entity.id}", e)
                val currentBytes = if (partFile.exists()) partFile.length() else 0L
                repository.upsert(
                    entity.copy(
                        status = DownloadStatus.FAILED,
                        downloadedBytes = currentBytes,
                        tempFilePath = partFile.absolutePath,
                        errorMessage = e.localizedMessage ?: "Download failed.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                )
            } finally {
                activeJobs.remove(entity.id)
            }
        }
        activeJobs[entity.id] = job
    }

    private fun verifyVideoFile(file: File, expectedTotalBytes: Long): Long {
        if (!file.exists() || file.length() < MIN_VALID_VIDEO_BYTES) {
            file.delete()
            throw IllegalStateException("Downloaded file is empty or too small to be a valid video.")
        }
        if (expectedTotalBytes > 0L && file.length() != expectedTotalBytes) {
            throw IllegalStateException("Transfer incomplete (${file.length()} / $expectedTotalBytes bytes). Tap Retry to resume.")
        }

        val head = ByteArray(512)
        val readCount = FileInputStream(file).use { it.read(head).coerceAtLeast(0) }
        val slice = head.copyOf(readCount)
        if (DownloadValidator.isHtmlOrTextPayload(null, slice)) {
            file.delete()
            throw IllegalStateException("Downloaded file contains HTML/text rather than video data.")
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val isPlayable = hasVideo.equals("yes", ignoreCase = true) ||
                (durationMs > 0L && DownloadValidator.isPlayableVideoSignature(slice))
            if (!isPlayable) {
                file.delete()
                throw IllegalStateException("Verification failed: downloaded file is not a playable video stream.")
            }
            durationMs
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            if (!DownloadValidator.isPlayableVideoSignature(slice)) {
                file.delete()
                throw IllegalStateException("Verification failed: ${e.localizedMessage ?: "unreadable media file"}")
            }
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun resolveMediaDirectory(spec: DownloadRequestSpec): File {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, "Cinetra") }
            ?: File(context.filesDir, "downloads/Cinetra")
        return if (spec.mediaType == "episode" && !spec.seriesId.isNullOrBlank()) {
            val seasonFolder = "season_${spec.seasonNumber ?: 1}"
            File(baseDir, "series/${DownloadValidator.sanitizeFileName(spec.seriesId)}/$seasonFolder")
        } else {
            File(baseDir, "movies")
        }
    }

    private fun resolveDefaultPartPath(entity: DownloadedMediaEntity): String {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, "Cinetra") }
            ?: File(context.filesDir, "downloads/Cinetra")
        val ext = DownloadValidator.resolveExtension(entity.mimeType, null, entity.sourceUrl)
        val dir = if (entity.mediaType == "episode" && !entity.seriesId.isNullOrBlank()) {
            File(baseDir, "series/${DownloadValidator.sanitizeFileName(entity.seriesId)}/season_${entity.seasonNumber ?: 1}")
        } else {
            File(baseDir, "movies")
        }
        return File(dir, "${DownloadValidator.sanitizeFileName(entity.title)}.$ext.part").absolutePath
    }

    private fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            File(path).delete()
        } catch (_: Exception) {
        }
    }
}
