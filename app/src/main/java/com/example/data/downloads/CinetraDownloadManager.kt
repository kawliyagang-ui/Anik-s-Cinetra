package com.example.data.downloads

import android.app.Notification
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.cinetra.shared.util.UrlValidator
import com.example.data.AppUiPreferencesStore
import com.example.data.DownloadLocationMode
import com.example.data.LocalLibraryStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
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

data class DownloadStorageStats(
    val usedBytes: Long,
    val availableBytes: Long,
    val locationLabel: String,
)

class CinetraDownloadManager(
    context: Context,
    private val repository: DownloadsRepository,
) {
    private val appContext = context.applicationContext
    private val uiPreferencesStore = AppUiPreferencesStore(appContext)
    private val localLibraryStore = LocalLibraryStore(appContext)
    val notificationHelper = DownloadNotificationHelper(appContext)

    private enum class StopReason {
        PAUSE,
        CANCEL,
    }

    companion object {
        private const val TAG = "CinetraDownloadMgr"
        private const val BUFFER_SIZE = 64 * 1024
        private const val MIN_VALID_VIDEO_BYTES = 10_000L
        private const val PROGRESS_UPDATE_INTERVAL_MS = 350L
        private const val NOTIF_UPDATE_MIN_INTERVAL_MS = 750L
        private const val NOTIF_HEARTBEAT_INTERVAL_MS = 1200L

        @Volatile
        private var instance: CinetraDownloadManager? = null

        fun getInstance(context: Context): CinetraDownloadManager =
            instance ?: synchronized(this) {
                instance ?: CinetraDownloadManager(
                    context.applicationContext,
                    DownloadsRepository(CinetraDatabase.getInstance(context.applicationContext).downloadsDao()),
                ).also { instance = it }
            }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueSignals = Channel<Unit>(Channel.CONFLATED)
    private val stopReasons = ConcurrentHashMap<String, StopReason>()

    @Volatile
    private var activeDownloadId: String? = null

    @Volatile
    private var activeTransferJob: Job? = null

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var onPromoteForeground: ((Notification) -> Unit)? = null

    @Volatile
    private var onStopService: (() -> Unit)? = null

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    init {
        scope.launch {
            kotlinx.coroutines.delay(com.example.ui.splash.StartupDeferralPolicy.FIRST_FRAME_IDLE_DELAY_MS)
            runCatching { notificationHelper.ensureChannel() }
            runCatching { applyConnectionsSetting() }
        }
        startQueueWorker()
    }

    fun applyConnectionsSetting() {
        val option = uiPreferencesStore.getConnectionsOptionSync()
        httpClient.dispatcher.maxRequestsPerHost = option.maxPerHost
        httpClient.dispatcher.maxRequests = (option.maxPerHost * 2).coerceAtLeast(16)
    }

    private fun isWifiBlockedByPreference(): Boolean {
        if (!localLibraryStore.isWifiOnlyDownloadsSync()) return false
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(active) ?: return true
        return !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun computeStorageStats(): DownloadStorageStats {
        val baseDir = resolveBaseDownloadDir()
        baseDir.mkdirs()
        val used = computeDirectorySizeBytes(baseDir)
        val available = runCatching { StatFs(baseDir.absolutePath).availableBytes }.getOrDefault(0L)
        return DownloadStorageStats(
            usedBytes = used,
            availableBytes = available,
            locationLabel = uiPreferencesStore.getDownloadLocationModeSync().label,
        )
    }

    private fun computeDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var sum = 0L
        dir.listFiles()?.forEach { child ->
            sum += computeDirectorySizeBytes(child)
        }
        return sum
    }

    fun attachServiceController(
        onPromoteForeground: (Notification) -> Unit,
        onStopService: () -> Unit,
    ) {
        this.onPromoteForeground = onPromoteForeground
        this.onStopService = onStopService
    }

    fun detachServiceController() {
        this.onPromoteForeground = null
        this.onStopService = null
    }

    /**
     * Checks Room on app start for any downloads interrupted by a process kill.
     * Any interrupted active/queued entries automatically restart in CinetraDownloadService.
     */
    fun recoverInterruptedIfAny() {
        scope.launch {
            runCatching {
                val runnable = repository.getRunnableDownloadsFifo()
                if (runnable.isNotEmpty() && activeDownloadId == null) {
                    CinetraDownloadService.startOrSync(appContext)
                    queueSignals.trySend(Unit)
                }
            }.onFailure { e ->
                Log.w(TAG, "Safe recovery of interrupted downloads encountered error", e)
            }
        }
    }

    fun syncQueueFromService(autoResumeInterrupted: Boolean = true) {
        scope.launch {
            if (autoResumeInterrupted) {
                val runnable = repository.getRunnableDownloadsFifo()
                val now = System.currentTimeMillis()
                runnable.forEach { stale ->
                    if (stale.id != activeDownloadId && stale.status != DownloadStatus.QUEUED) {
                        val partBytes = stale.tempFilePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                            ?: stale.downloadedBytes
                        if (UrlValidator.isValidHttpsUrl(stale.sourceUrl)) {
                            repository.upsert(
                                stale.copy(
                                    status = DownloadStatus.QUEUED,
                                    downloadedBytes = partBytes,
                                    queuedAtMs = if (stale.queuedAtMs > 0L) stale.queuedAtMs else stale.createdAtMs,
                                    updatedAtMs = now,
                                )
                            )
                        } else {
                            repository.upsert(
                                stale.copy(
                                    status = DownloadStatus.FAILED,
                                    errorMessage = "Missing direct HTTPS video URL.",
                                    updatedAtMs = now,
                                )
                            )
                        }
                    }
                }
            }
            queueSignals.trySend(Unit)
        }
    }

    /**
     * Probes candidate HTTPS URLs in order.
     * - If any URL responds with a direct downloadable video file (non-HTML, valid video MIME/bytes),
     *   enqueues the resumable in-app download in FIFO order inside CinetraDownloadService.
     * - If a candidate returns an interactive HTML webpage (such as streamrip.fun),
     *   never saves HTML as a video; returns RequiresInteractiveBrowser so the UI can show
     *   the in-app StreamRip resolver or explain the limitation transparently.
     */
    suspend fun initiateDownload(spec: DownloadRequestSpec): DownloadStartOutcome = withContext(Dispatchers.IO) {
        applyConnectionsSetting()
        if (isWifiBlockedByPreference()) {
            return@withContext DownloadStartOutcome.Failed("Wi-Fi only downloads is enabled. Connect to Wi-Fi or turn it off in Settings → Downloads.")
        }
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
                    enqueueTransfer(spec, probe)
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
        stopReasons[id] = StopReason.PAUSE
        if (id == activeDownloadId) {
            activeTransferJob?.cancel()
            try {
                activeCall?.cancel()
            } catch (_: Exception) {
            }
            return
        }
        scope.launch {
            val current = repository.getDownload(id) ?: return@launch
            if (current.status != DownloadStatus.COMPLETED && current.status != DownloadStatus.PAUSED) {
                val partBytes = current.tempFilePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                    ?: current.downloadedBytes
                val pausedEntity = current.copy(
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = partBytes,
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(pausedEntity)
                if (repository.getRunnableDownloadsFifo().isEmpty() && activeDownloadId == null) {
                    notificationHelper.notifyPaused(pausedEntity)
                    onStopService?.invoke()
                } else {
                    queueSignals.trySend(Unit)
                }
            }
            stopReasons.remove(id)
        }
    }

    fun resumeDownload(id: String) {
        stopReasons.remove(id)
        notificationHelper.cancelItemNotification(id)
        scope.launch {
            val current = repository.getDownload(id) ?: return@launch
            if (current.isCompletedPlayable && File(current.localFilePath).exists()) return@launch
            if (!UrlValidator.isValidHttpsUrl(current.sourceUrl)) {
                val failed = current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = "Missing direct HTTPS video URL.",
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(failed)
                notificationHelper.notifyFailed(failed, failed.errorMessage ?: "Missing direct HTTPS video URL.")
                return@launch
            }
            if (isWifiBlockedByPreference()) {
                val paused = current.copy(
                    status = DownloadStatus.PAUSED,
                    errorMessage = "Paused: waiting for Wi-Fi connection.",
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(paused)
                notificationHelper.notifyPaused(paused)
                return@launch
            }
            if (current.id == activeDownloadId && activeTransferJob?.isActive == true) {
                return@launch
            }
            val partBytes = current.tempFilePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                ?: current.downloadedBytes
            val now = System.currentTimeMillis()
            repository.upsert(
                current.copy(
                    status = DownloadStatus.QUEUED,
                    downloadedBytes = partBytes,
                    errorMessage = null,
                    queuedAtMs = now,
                    updatedAtMs = now,
                )
            )
            CinetraDownloadService.startOrSync(appContext)
            queueSignals.trySend(Unit)
        }
    }

    fun retryDownload(id: String) {
        resumeDownload(id)
    }

    fun cancelDownload(id: String) {
        stopReasons[id] = StopReason.CANCEL
        notificationHelper.cancelItemNotification(id)
        if (id == activeDownloadId) {
            activeTransferJob?.cancel()
            try {
                activeCall?.cancel()
            } catch (_: Exception) {
            }
            return
        }
        scope.launch {
            val current = repository.getDownload(id)
            if (current != null) {
                deleteFileQuietly(current.tempFilePath)
                if (!current.isCompletedPlayable) {
                    repository.deleteById(id)
                }
            }
            stopReasons.remove(id)
            if (repository.getRunnableDownloadsFifo().isEmpty() && activeDownloadId == null) {
                onStopService?.invoke()
            } else {
                queueSignals.trySend(Unit)
            }
        }
    }

    fun deleteCompletedOrAny(id: String) {
        stopReasons[id] = StopReason.CANCEL
        notificationHelper.cancelItemNotification(id)
        if (id == activeDownloadId) {
            activeTransferJob?.cancel()
            try {
                activeCall?.cancel()
            } catch (_: Exception) {
            }
        }
        scope.launch {
            val current = repository.getDownload(id)
            if (current != null) {
                deleteFileQuietly(current.localFilePath)
                deleteFileQuietly(current.tempFilePath)
                repository.deleteById(id)
            }
            stopReasons.remove(id)
            if (repository.getRunnableDownloadsFifo().isEmpty() && activeDownloadId == null) {
                onStopService?.invoke()
            }
        }
    }

    private fun startQueueWorker() {
        scope.launch {
            for (signal in queueSignals) {
                drainQueueFifo()
            }
        }
    }

    private suspend fun drainQueueFifo() {
        while (true) {
            val runnable = repository.getRunnableDownloadsFifo()
            if (runnable.isEmpty()) {
                activeDownloadId = null
                onStopService?.invoke()
                break
            }

            val next = runnable.first()
            if (stopReasons[next.id] == StopReason.CANCEL) {
                stopReasons.remove(next.id)
                deleteFileQuietly(next.tempFilePath)
                if (!next.isCompletedPlayable) {
                    repository.deleteById(next.id)
                }
                notificationHelper.cancelItemNotification(next.id)
                continue
            }
            if (stopReasons[next.id] == StopReason.PAUSE) {
                stopReasons.remove(next.id)
                val partBytes = next.tempFilePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                    ?: next.downloadedBytes
                val paused = next.copy(
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = partBytes,
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(paused)
                if (runnable.size == 1) {
                    notificationHelper.notifyPaused(paused)
                }
                continue
            }

            if (isWifiBlockedByPreference()) {
                val paused = next.copy(
                    status = DownloadStatus.PAUSED,
                    errorMessage = "Waiting for Wi-Fi connection (Wi-Fi only mode is ON).",
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(paused)
                notificationHelper.notifyPaused(paused)
                continue
            }
            applyConnectionsSetting()

            val queuedRemaining = (runnable.size - 1).coerceAtLeast(0)
            activeDownloadId = next.id
            val job = scope.launch {
                executeSingleTransfer(next, queuedRemaining)
            }
            activeTransferJob = job
            job.join()
            activeTransferJob = null
            activeCall = null
            activeDownloadId = null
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

                val ext = DownloadValidator.resolveExtension(contentType, disposition, finalUrl, headBytes)
                val mime = DownloadValidator.resolveMimeType(contentType, disposition, finalUrl, headBytes)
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

    private suspend fun enqueueTransfer(spec: DownloadRequestSpec, probe: ProbeOutcome.DirectMedia) {
        stopReasons.remove(spec.id)
        notificationHelper.cancelItemNotification(spec.id)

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
            finalFilePath = finalFile.absolutePath,
            userAgent = spec.userAgent,
            cookieHeader = spec.cookieHeader,
            referer = spec.referer,
            status = DownloadStatus.QUEUED,
            downloadedBytes = resumeBytes,
            totalBytes = probe.contentLength,
            supportsRange = probe.supportsRange,
            eTag = probe.eTag,
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            durationMs = existing?.durationMs ?: 0L,
            errorMessage = null,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now,
            queuedAtMs = now,
            lastWatchedAtMs = existing?.lastWatchedAtMs,
        )
        repository.upsert(entity)
        CinetraDownloadService.startOrSync(appContext)
        queueSignals.trySend(Unit)
    }

    private suspend fun executeSingleTransfer(
        initialEntity: DownloadedMediaEntity,
        initialQueuedCount: Int,
    ) {
        val partFile = File(initialEntity.tempFilePath.ifBlank { resolveDefaultPartPath(initialEntity) })
        partFile.parentFile?.mkdirs()
        val resolvedFinalFile = File(
            initialEntity.finalFilePath.ifBlank { partFile.absolutePath.removeSuffix(".part") }
        )

        var currentEntity = initialEntity
        var queuedRemaining = initialQueuedCount

        try {
            notificationHelper.cancelItemNotification(currentEntity.id)

            var offset = if (currentEntity.supportsRange && partFile.exists()) partFile.length() else 0L
            val reqBuilder = Request.Builder().url(currentEntity.sourceUrl).get()
            currentEntity.userAgent?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("User-Agent", it) }
            currentEntity.cookieHeader?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("Cookie", it) }
            currentEntity.referer?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("Referer", it) }
            if (offset > 0L) {
                reqBuilder.header("Range", "bytes=$offset-")
                currentEntity.eTag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Range", it) }
            }

            val startNotification = notificationHelper.buildActiveNotification(
                currentEntity.copy(status = DownloadStatus.DOWNLOADING, downloadedBytes = offset),
                queuedRemaining,
            )
            promoteOrNotifyProgress(currentEntity.copy(status = DownloadStatus.DOWNLOADING, downloadedBytes = offset), queuedRemaining, startNotification)

            val call = httpClient.newCall(reqBuilder.build())
            activeCall = call

            call.execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!UrlValidator.isValidHttpsUrl(finalUrl)) {
                    throw IllegalStateException("Redirected to insecure non-HTTPS URL.")
                }
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416 && offset > 0L) {
                        partFile.delete()
                        offset = 0L
                        throw IllegalStateException("Download range expired; tap Retry to restart cleanly.")
                    }
                    throw IllegalStateException("Download failed with HTTP ${response.code}.")
                }

                val body = response.body ?: throw IllegalStateException("Empty download response body.")
                val isPartial = response.code == 206
                if (!isPartial && offset > 0L) {
                    partFile.delete()
                    offset = 0L
                }

                val contentLengthHeader = body.contentLength()
                val expectedTotal = when {
                    isPartial && contentLengthHeader > 0L -> offset + contentLengthHeader
                    contentLengthHeader > 0L -> contentLengthHeader
                    else -> currentEntity.totalBytes
                }

                val supportsRange = isPartial ||
                    response.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val responseContentType = response.header("Content-Type")

                currentEntity = currentEntity.copy(
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = offset,
                    totalBytes = expectedTotal,
                    supportsRange = supportsRange,
                    tempFilePath = partFile.absolutePath,
                    finalFilePath = resolvedFinalFile.absolutePath,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis(),
                )
                repository.upsert(currentEntity)
                promoteOrNotifyProgress(currentEntity, queuedRemaining)

                val buffer = ByteArray(BUFFER_SIZE)
                var totalWritten = offset
                var lastProgressUpdate = System.currentTimeMillis()
                var lastNotifUpdate = System.currentTimeMillis()
                var lastNotifPercent = if (expectedTotal > 0L) ((offset * 100L) / expectedTotal).toInt() else -1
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
                                if (currentEntity.mimeType.isBlank() ||
                                    currentEntity.mimeType.equals("application/octet-stream", ignoreCase = true) ||
                                    currentEntity.mimeType.equals("binary/octet-stream", ignoreCase = true)
                                ) {
                                    val sniffedMime = DownloadValidator.resolveMimeType(
                                        contentType = responseContentType,
                                        contentDisposition = null,
                                        url = currentEntity.sourceUrl,
                                        headBytes = head,
                                    )
                                    if (sniffedMime.isNotBlank() && sniffedMime != currentEntity.mimeType) {
                                        currentEntity = currentEntity.copy(mimeType = sniffedMime)
                                        repository.upsert(currentEntity)
                                    }
                                }
                            }
                            raf.write(buffer, 0, read)
                            totalWritten += read

                            val now = System.currentTimeMillis()
                            if (now - lastProgressUpdate >= PROGRESS_UPDATE_INTERVAL_MS) {
                                lastProgressUpdate = now
                                repository.updateProgress(
                                    id = currentEntity.id,
                                    status = DownloadStatus.DOWNLOADING,
                                    downloadedBytes = totalWritten,
                                    totalBytes = expectedTotal,
                                )
                            }

                            val currentPct = if (expectedTotal > 0L) {
                                ((totalWritten * 100L) / expectedTotal).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            val shouldUpdateNotif = (currentPct != lastNotifPercent && now - lastNotifUpdate >= NOTIF_UPDATE_MIN_INTERVAL_MS) ||
                                (now - lastNotifUpdate >= NOTIF_HEARTBEAT_INTERVAL_MS)

                            if (shouldUpdateNotif) {
                                lastNotifUpdate = now
                                lastNotifPercent = currentPct
                                queuedRemaining = (repository.getRunnableDownloadsFifo().size - 1).coerceAtLeast(0)
                                val snapshot = currentEntity.copy(
                                    status = DownloadStatus.DOWNLOADING,
                                    downloadedBytes = totalWritten,
                                    totalBytes = expectedTotal,
                                )
                                promoteOrNotifyProgress(snapshot, queuedRemaining)
                            }
                        }
                    }
                }

                // Verification phase before marking COMPLETED
                val verifyingEntity = currentEntity.copy(
                    status = DownloadStatus.VERIFYING,
                    downloadedBytes = totalWritten,
                    totalBytes = expectedTotal,
                )
                repository.updateProgress(
                    id = currentEntity.id,
                    status = DownloadStatus.VERIFYING,
                    downloadedBytes = totalWritten,
                    totalBytes = expectedTotal,
                )
                promoteOrNotifyProgress(verifyingEntity, queuedRemaining)

                val verifiedDurationMs = verifyVideoFile(partFile, expectedTotal)
                if (resolvedFinalFile.exists()) resolvedFinalFile.delete()
                if (!partFile.renameTo(resolvedFinalFile)) {
                    partFile.copyTo(resolvedFinalFile, overwrite = true)
                    partFile.delete()
                }

                val completedNow = System.currentTimeMillis()
                val finalBytes = resolvedFinalFile.length()
                val completedEntity = currentEntity.copy(
                    status = DownloadStatus.COMPLETED,
                    localFilePath = resolvedFinalFile.absolutePath,
                    tempFilePath = "",
                    finalFilePath = resolvedFinalFile.absolutePath,
                    downloadedBytes = finalBytes,
                    totalBytes = finalBytes,
                    durationMs = verifiedDurationMs.coerceAtLeast(currentEntity.durationMs),
                    errorMessage = null,
                    updatedAtMs = completedNow,
                )
                repository.upsert(completedEntity)
                notificationHelper.notifyCompleted(completedEntity)
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                val reason = stopReasons.remove(currentEntity.id)
                val latestStatus = repository.getDownload(currentEntity.id)?.status
                if (latestStatus == DownloadStatus.COMPLETED) {
                    return@withContext
                }
                val currentBytes = if (partFile.exists()) partFile.length() else currentEntity.downloadedBytes
                when (reason) {
                    StopReason.PAUSE -> {
                        val pausedEntity = currentEntity.copy(
                            status = DownloadStatus.PAUSED,
                            downloadedBytes = currentBytes,
                            tempFilePath = partFile.absolutePath,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                        repository.upsert(pausedEntity)
                        if (repository.getRunnableDownloadsFifo().isEmpty()) {
                            notificationHelper.notifyPaused(pausedEntity)
                        }
                    }

                    StopReason.CANCEL -> {
                        deleteFileQuietly(partFile.absolutePath)
                        if (!currentEntity.isCompletedPlayable) {
                            repository.deleteById(currentEntity.id)
                        }
                        notificationHelper.cancelItemNotification(currentEntity.id)
                    }

                    null -> {
                        // Interrupted externally (e.g. service/process cancellation): keep byte offset queued for resume
                        repository.upsert(
                            currentEntity.copy(
                                status = DownloadStatus.QUEUED,
                                downloadedBytes = currentBytes,
                                tempFilePath = partFile.absolutePath,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                }
            }
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Download error for ${currentEntity.id}", e)
            val currentBytes = if (partFile.exists()) partFile.length() else 0L
            val reason = e.localizedMessage ?: "Download failed."
            val failedEntity = currentEntity.copy(
                status = DownloadStatus.FAILED,
                downloadedBytes = currentBytes,
                tempFilePath = partFile.absolutePath,
                errorMessage = reason,
                updatedAtMs = System.currentTimeMillis(),
            )
            repository.upsert(failedEntity)
            notificationHelper.notifyFailed(failedEntity, reason)
        } finally {
            activeCall = null
        }
    }

    private fun promoteOrNotifyProgress(
        entity: DownloadedMediaEntity,
        queuedCount: Int,
        preBuilt: Notification? = null,
    ) {
        val notification = preBuilt ?: notificationHelper.buildActiveNotification(entity, queuedCount)
        val promoter = onPromoteForeground
        if (promoter != null) {
            promoter(notification)
        } else {
            notificationHelper.postActiveProgress(entity, queuedCount)
        }
    }

    private fun verifyVideoFile(file: File, expectedTotalBytes: Long): Long {
        if (!file.exists() || file.length() < MIN_VALID_VIDEO_BYTES) {
            file.delete()
            throw IllegalStateException("Downloaded file is empty or too small to be a valid video.")
        }
        if (expectedTotalBytes > 0L && file.length() != expectedTotalBytes) {
            throw IllegalStateException("Transfer incomplete (${file.length()} / $expectedTotalBytes bytes). Tap Retry to resume.")
        }

        val head = ByteArray(1024)
        val readCount = FileInputStream(file).use { it.read(head).coerceAtLeast(0) }
        val slice = head.copyOf(readCount)
        if (DownloadValidator.isHtmlOrTextPayload(null, slice)) {
            file.delete()
            throw IllegalStateException("Downloaded file contains HTML/text rather than video data.")
        }

        val hasValidSignature = DownloadValidator.isPlayableVideoSignature(slice)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val isPlayable = hasVideo.equals("yes", ignoreCase = true) || hasValidSignature
            if (!isPlayable) {
                file.delete()
                throw IllegalStateException("Verification failed: downloaded file is not a playable video stream.")
            }
            durationMs
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            if (!hasValidSignature) {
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

    private fun resolveBaseDownloadDir(): File {
        return when (uiPreferencesStore.getDownloadLocationModeSync()) {
            DownloadLocationMode.APP_INTERNAL_PRIVATE -> File(appContext.filesDir, "downloads/Cinetra")
            DownloadLocationMode.APP_EXTERNAL_DOWNLOADS ->
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?.let { File(it, "Cinetra") }
                    ?: File(appContext.filesDir, "downloads/Cinetra")
        }
    }

    private fun resolveMediaDirectory(spec: DownloadRequestSpec): File {
        val baseDir = resolveBaseDownloadDir()
        return if (spec.mediaType == "episode" && !spec.seriesId.isNullOrBlank()) {
            val seasonFolder = "season_${spec.seasonNumber ?: 1}"
            File(baseDir, "series/${DownloadValidator.sanitizeFileName(spec.seriesId)}/$seasonFolder")
        } else {
            File(baseDir, "movies")
        }
    }

    private fun resolveDefaultPartPath(entity: DownloadedMediaEntity): String {
        val baseDir = resolveBaseDownloadDir()
        val ext = DownloadValidator.resolveExtension(entity.mimeType, null, entity.sourceUrl)
        val dir = if (entity.mediaType == "episode" && !entity.seriesId.isNullOrBlank()) {
            File(baseDir, "series/${DownloadValidator.sanitizeFileName(entity.seriesId)}/season_${entity.seasonNumber ?: 1}")
        } else {
            File(baseDir, "movies")
        }
        val fileStem = if (entity.mediaType == "episode" && entity.seasonNumber != null && entity.episodeNumber != null) {
            "s${entity.seasonNumber}e${entity.episodeNumber}_${DownloadValidator.sanitizeFileName(entity.title)}"
        } else {
            DownloadValidator.sanitizeFileName(entity.title)
        }
        return File(dir, "$fileStem.$ext.part").absolutePath
    }

    private fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            File(path).delete()
        } catch (_: Exception) {
        }
    }
}
