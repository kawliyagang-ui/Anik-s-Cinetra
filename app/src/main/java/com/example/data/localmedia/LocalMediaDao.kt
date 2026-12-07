package com.example.data.localmedia

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalMediaDao {

    @Query("SELECT * FROM local_videos ORDER BY addedAtMs DESC")
    fun observeAllLocalVideos(): Flow<List<LocalVideoEntity>>

    @Query("SELECT * FROM local_videos ORDER BY addedAtMs DESC")
    suspend fun getAllLocalVideosOnce(): List<LocalVideoEntity>

    @Query("SELECT * FROM local_videos WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUri(uriString: String): LocalVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideos(videos: List<LocalVideoEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideo(video: LocalVideoEntity)

    @Query("UPDATE local_videos SET isFavorite = :favorite WHERE uriString = :uriString")
    suspend fun setFavorite(uriString: String, favorite: Boolean)

    @Query(
        "UPDATE local_videos SET lastPositionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, lastPlayedAtMs = :playedAtMs WHERE uriString = :uriString"
    )
    suspend fun updatePlaybackProgress(
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        playedAtMs: Long,
    )

    @Query("DELETE FROM local_videos WHERE uriString = :uriString")
    suspend fun deleteVideo(uriString: String)

    @Query("SELECT * FROM local_saf_folders ORDER BY addedAtMs DESC")
    fun observeSafFolders(): Flow<List<LocalSafFolderEntity>>

    @Query("SELECT * FROM local_saf_folders")
    suspend fun getSafFoldersOnce(): List<LocalSafFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSafFolder(folder: LocalSafFolderEntity)

    @Query("DELETE FROM local_saf_folders WHERE treeUriString = :treeUriString")
    suspend fun deleteSafFolder(treeUriString: String)

    @Query("DELETE FROM local_videos WHERE folderTreeUri = :treeUriString")
    suspend fun deleteVideosForFolder(treeUriString: String)
}
