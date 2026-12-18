package com.example.data.downloads

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadsDao {

    @Query("SELECT * FROM downloaded_media ORDER BY updatedAtMs DESC")
    fun observeAllDownloads(): Flow<List<DownloadedMediaEntity>>

    @Query("SELECT * FROM downloaded_media WHERE status = 'COMPLETED' ORDER BY updatedAtMs DESC")
    fun observeCompletedDownloads(): Flow<List<DownloadedMediaEntity>>

    @Query("SELECT * FROM downloaded_media WHERE id = :id LIMIT 1")
    fun observeDownloadById(id: String): Flow<DownloadedMediaEntity?>

    @Query("SELECT * FROM downloaded_media WHERE id = :id LIMIT 1")
    suspend fun getDownloadById(id: String): DownloadedMediaEntity?

    @Query("SELECT * FROM downloaded_media WHERE status IN ('PROBING', 'DOWNLOADING', 'VERIFYING')")
    suspend fun getInFlightDownloads(): List<DownloadedMediaEntity>

    @Query(
        "SELECT * FROM downloaded_media WHERE status IN ('QUEUED', 'PROBING', 'DOWNLOADING', 'VERIFYING') ORDER BY CASE WHEN queuedAtMs > 0 THEN queuedAtMs ELSE createdAtMs END ASC, createdAtMs ASC"
    )
    suspend fun getRunnableDownloadsFifo(): List<DownloadedMediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadedMediaEntity)

    @Query(
        "UPDATE downloaded_media SET status = :status, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, updatedAtMs = :updatedAtMs WHERE id = :id"
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        updatedAtMs: Long,
    )

    @Query(
        "UPDATE downloaded_media SET lastPositionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, lastWatchedAtMs = :watchedAtMs, updatedAtMs = :watchedAtMs WHERE id = :id"
    )
    suspend fun updatePlaybackPosition(
        id: String,
        positionMs: Long,
        durationMs: Long,
        watchedAtMs: Long,
    )

    @Query("DELETE FROM downloaded_media WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM series_watch_history ORDER BY updatedAtMs DESC")
    fun observeAllSeriesHistory(): Flow<List<SeriesWatchHistoryEntity>>

    @Query("SELECT * FROM series_watch_history WHERE seriesId = :seriesId LIMIT 1")
    fun observeSeriesHistory(seriesId: String): Flow<SeriesWatchHistoryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeriesHistory(history: SeriesWatchHistoryEntity)

    @Query("DELETE FROM series_watch_history")
    suspend fun clearAllSeriesHistory()
}
