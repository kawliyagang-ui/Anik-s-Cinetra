package com.example.data.downloads

import kotlinx.coroutines.flow.Flow

class DownloadsRepository(private val dao: DownloadsDao) {

    val allDownloads: Flow<List<DownloadedMediaEntity>> = dao.observeAllDownloads()
    val completedDownloads: Flow<List<DownloadedMediaEntity>> = dao.observeCompletedDownloads()
    val allSeriesHistory: Flow<List<SeriesWatchHistoryEntity>> = dao.observeAllSeriesHistory()

    fun observeDownload(id: String): Flow<DownloadedMediaEntity?> = dao.observeDownloadById(id)

    fun observeSeriesHistory(seriesId: String): Flow<SeriesWatchHistoryEntity?> = dao.observeSeriesHistory(seriesId)

    suspend fun getDownload(id: String): DownloadedMediaEntity? = dao.getDownloadById(id)

    suspend fun getInFlightDownloads(): List<DownloadedMediaEntity> = dao.getInFlightDownloads()

    suspend fun getRunnableDownloadsFifo(): List<DownloadedMediaEntity> = dao.getRunnableDownloadsFifo()

    suspend fun upsert(entity: DownloadedMediaEntity) = dao.upsertDownload(entity)

    suspend fun updateProgress(
        id: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
    ) {
        dao.updateProgress(
            id = id,
            status = status,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun savePlaybackPosition(
        downloadId: String,
        positionMs: Long,
        durationMs: Long,
        seriesId: String? = null,
        seriesTitle: String? = null,
        episodeId: String? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        episodeTitle: String? = null,
        explicitSeekToStart: Boolean = false,
        completed: Boolean = false,
        allowNaturalCompletion: Boolean = true,
    ) {
        val existing = dao.getDownloadById(downloadId)
        val decision = com.example.player.PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = existing?.lastPositionMs ?: 0L,
            existingDurationMs = existing?.durationMs ?: 0L,
            newPositionMs = positionMs,
            newDurationMs = durationMs,
            explicitSeekToStart = explicitSeekToStart,
            completedEvent = completed,
            allowNaturalCompletion = allowNaturalCompletion,
        )
        if (!decision.shouldWrite) return

        val now = System.currentTimeMillis()
        dao.updatePlaybackPosition(
            id = downloadId,
            positionMs = decision.positionToSaveMs,
            durationMs = decision.durationToSaveMs,
            watchedAtMs = now,
        )
        val effectiveSeriesId = seriesId?.takeIf { it.isNotBlank() } ?: existing?.seriesId
        val effectiveEpisodeId = episodeId?.takeIf { it.isNotBlank() } ?: existing?.contentId
        val effectiveSeason = seasonNumber ?: existing?.seasonNumber
        val effectiveEpisodeNum = episodeNumber ?: existing?.episodeNumber
        val effectiveSeriesTitle = seriesTitle?.takeIf { it.isNotBlank() } ?: existing?.seriesTitle
        val effectiveEpisodeTitle = episodeTitle?.takeIf { it.isNotBlank() } ?: existing?.title

        if (!effectiveSeriesId.isNullOrBlank() &&
            !effectiveEpisodeId.isNullOrBlank() &&
            effectiveSeason != null &&
            effectiveEpisodeNum != null
        ) {
            dao.upsertSeriesHistory(
                SeriesWatchHistoryEntity(
                    seriesId = effectiveSeriesId,
                    seriesTitle = effectiveSeriesTitle.orEmpty(),
                    lastEpisodeId = effectiveEpisodeId,
                    lastSeasonNumber = effectiveSeason,
                    lastEpisodeNumber = effectiveEpisodeNum,
                    lastEpisodeTitle = effectiveEpisodeTitle.orEmpty(),
                    lastPositionMs = decision.positionToSaveMs,
                    updatedAtMs = now,
                )
            )
        }
    }

    suspend fun deleteById(id: String) = dao.deleteById(id)

    suspend fun clearAllSeriesHistory() = dao.clearAllSeriesHistory()
}
