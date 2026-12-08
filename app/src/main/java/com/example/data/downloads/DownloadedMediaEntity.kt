package com.example.data.downloads

import androidx.room.Entity
import androidx.room.PrimaryKey

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val PROBING = "PROBING"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val VERIFYING = "VERIFYING"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

@Entity(tableName = "downloaded_media")
data class DownloadedMediaEntity(
    @PrimaryKey val id: String,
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
    val sourceUrl: String,
    val mimeType: String = "video/mp4",
    val localFilePath: String = "",
    val tempFilePath: String = "",
    val finalFilePath: String = "",
    val userAgent: String? = null,
    val cookieHeader: String? = null,
    val referer: String? = null,
    val status: String = DownloadStatus.PROBING,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val supportsRange: Boolean = false,
    val eTag: String? = null,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val queuedAtMs: Long = 0L,
    val lastWatchedAtMs: Long? = null,
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val isCompletedPlayable: Boolean
        get() = status == DownloadStatus.COMPLETED && localFilePath.isNotBlank()
}

@Entity(tableName = "series_watch_history")
data class SeriesWatchHistoryEntity(
    @PrimaryKey val seriesId: String,
    val seriesTitle: String,
    val lastEpisodeId: String,
    val lastSeasonNumber: Int,
    val lastEpisodeNumber: Int,
    val lastEpisodeTitle: String,
    val lastPositionMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)
