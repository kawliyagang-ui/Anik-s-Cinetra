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
    ) {
        val now = System.currentTimeMillis()
        dao.updatePlaybackPosition(
            id = downloadId,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            watchedAtMs = now,
        )
        if (!seriesId.isNullOrBlank() && !episodeId.isNullOrBlank() && seasonNumber != null && episodeNumber != null) {
            dao.upsertSeriesHistory(
                SeriesWatchHistoryEntity(
                    seriesId = seriesId,
                    seriesTitle = seriesTitle.orEmpty(),
                    lastEpisodeId = episodeId,
                    lastSeasonNumber = seasonNumber,
                    lastEpisodeNumber = episodeNumber,
                    lastEpisodeTitle = episodeTitle.orEmpty(),
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    updatedAtMs = now,
                )
            )
        }
    }

    suspend fun deleteById(id: String) = dao.deleteById(id)
}
