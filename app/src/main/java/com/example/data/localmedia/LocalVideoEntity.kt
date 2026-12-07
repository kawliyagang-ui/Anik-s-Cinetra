package com.example.data.localmedia

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_videos")
data class LocalVideoEntity(
    @PrimaryKey val uriString: String,
    val title: String,
    val folderName: String,
    val sourceKind: String, // "MEDIASTORE", "SAF_FILE", "SAF_FOLDER"
    val folderTreeUri: String? = null,
    val mimeType: String = "video/mp4",
    val codecSummary: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false,
    val lastPlayedAtMs: Long? = null,
    val addedAtMs: Long = System.currentTimeMillis(),
) {
    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height >= 1440 -> "1440p"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            width > 0 && height > 0 -> "${width}x${height}"
            else -> ""
        }

    val resumeFraction: Float
        get() = if (durationMs > 0L && lastPositionMs > 0L) {
            (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

@Entity(tableName = "local_saf_folders")
data class LocalSafFolderEntity(
    @PrimaryKey val treeUriString: String,
    val folderName: String,
    val addedAtMs: Long = System.currentTimeMillis(),
)
