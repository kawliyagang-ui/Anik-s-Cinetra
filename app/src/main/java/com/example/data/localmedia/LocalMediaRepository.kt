package com.example.data.localmedia

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import androidx.documentfile.provider.DocumentFile
import com.example.player.ExoPlayerEngineAdapter
import com.example.player.ExternalSubtitleSpec
import com.example.player.MediaCapabilityInspector
import com.example.player.MediaFormatCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class LocalMediaRepository(
    private val context: Context,
    private val dao: LocalMediaDao,
) {
    val allLocalVideos: Flow<List<LocalVideoEntity>> = dao.observeAllLocalVideos()
    val safFolders: Flow<List<LocalSafFolderEntity>> = dao.observeSafFolders()

    private val videoExtensions = MediaFormatCatalog.VIDEO_EXTENSIONS
    private val subtitleExtensions = MediaFormatCatalog.SUBTITLE_EXTENSIONS

    suspend fun refreshAccessibleLibrary(): Int = withContext(Dispatchers.IO) {
        val existingByUri = dao.getAllLocalVideosOnce().associateBy { it.uriString }
        val collected = mutableListOf<LocalVideoEntity>()

        // 1. Scoped-storage compliant MediaStore scan (returns app-owned / scoped accessible entries
        // without requiring broad READ_MEDIA_VIDEO or READ_EXTERNAL_STORAGE permissions).
        collected += scanMediaStoreScoped(existingByUri)

        // 2. Scan persisted Storage Access Framework (SAF) folders
        val folders = dao.getSafFoldersOnce()
        for (folder in folders) {
            val treeUri = runCatching { Uri.parse(folder.treeUriString) }.getOrNull() ?: continue
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: continue
            if (!rootDoc.canRead()) continue
            scanDocumentTreeRecursive(
                doc = rootDoc,
                folderLabel = folder.folderName,
                treeUriString = folder.treeUriString,
                existingByUri = existingByUri,
                out = collected,
                depth = 0,
            )
        }

        if (collected.isNotEmpty()) {
            dao.upsertVideos(collected)
        }
        collected.size
    }

    suspend fun importVideoUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val existing = dao.getAllLocalVideosOnce().associateBy { it.uriString }
        val imported = mutableListOf<LocalVideoEntity>()

        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val meta = inspectSafFile(uri, folderName = "Imported Videos", treeUriString = null, existing = existing[uri.toString()])
            if (meta != null) imported += meta
        }

        if (imported.isNotEmpty()) {
            dao.upsertVideos(imported)
        }
        imported.size
    }

    suspend fun importFolderTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val doc = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        val folderName = doc.name?.takeIf { it.isNotBlank() } ?: "Selected Folder"
        dao.upsertSafFolder(
            LocalSafFolderEntity(
                treeUriString = treeUri.toString(),
                folderName = folderName,
            )
        )
        val existingByUri = dao.getAllLocalVideosOnce().associateBy { it.uriString }
        val found = mutableListOf<LocalVideoEntity>()
        scanDocumentTreeRecursive(doc, folderName, treeUri.toString(), existingByUri, found, depth = 0)
        if (found.isNotEmpty()) dao.upsertVideos(found)
        found.size
    }

    suspend fun removeFolderTree(treeUriString: String) = withContext(Dispatchers.IO) {
        dao.deleteVideosForFolder(treeUriString)
        dao.deleteSafFolder(treeUriString)
    }

    suspend fun toggleFavorite(uriString: String, currentlyFavorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(uriString, !currentlyFavorite)
    }

    suspend fun getByUri(uriString: String): LocalVideoEntity? = withContext(Dispatchers.IO) {
        dao.getByUri(uriString)
    }

    suspend fun updatePlaybackProgress(
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        explicitSeekToStart: Boolean = false,
        completed: Boolean = false,
        allowNaturalCompletion: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(uriString)
        val decision = com.example.player.PlaybackProgressPolicy.resolvePersistDecision(
            existingSavedPositionMs = existing?.lastPositionMs ?: 0L,
            existingDurationMs = existing?.durationMs ?: 0L,
            newPositionMs = positionMs,
            newDurationMs = durationMs,
            explicitSeekToStart = explicitSeekToStart,
            completedEvent = completed,
            allowNaturalCompletion = allowNaturalCompletion,
        )
        if (!decision.shouldWrite) return@withContext
        dao.updatePlaybackProgress(
            uriString = uriString,
            positionMs = decision.positionToSaveMs,
            durationMs = decision.durationToSaveMs,
            playedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun deleteLocalVideoEntry(uriString: String) = withContext(Dispatchers.IO) {
        dao.deleteVideo(uriString)
    }

    suspend fun findMatchingExternalSubtitles(videoUri: Uri, videoTitle: String): List<ExternalSubtitleSpec> =
        withContext(Dispatchers.IO) {
            val specs = mutableListOf<ExternalSubtitleSpec>()
            val baseName = videoTitle.substringBeforeLast('.').trim().lowercase(Locale.US)
            if (baseName.isBlank()) return@withContext emptyList()

            // Case 1: file:// sibling subtitles in the same download folder
            if (videoUri.scheme.equals("file", true) && !videoUri.path.isNullOrBlank()) {
                val parent = File(videoUri.path!!).parentFile
                parent?.listFiles()?.forEach { candidate ->
                    val ext = candidate.extension.lowercase(Locale.US)
                    val candBase = candidate.nameWithoutExtension.lowercase(Locale.US)
                    if (ext in subtitleExtensions && (candBase == baseName || candBase.startsWith("$baseName."))) {
                        specs += ExternalSubtitleSpec(
                            uri = Uri.fromFile(candidate),
                            label = candidate.name,
                            mimeType = ExoPlayerEngineAdapter.mimeTypeForSubtitleName(candidate.name),
                        )
                    }
                }
            }

            // Case 2: SAF video belonging to an imported SAF folder tree
            val entity = dao.getByUri(videoUri.toString())
            val treeStr = entity?.folderTreeUri
            if (!treeStr.isNullOrBlank()) {
                val root = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(treeStr)) }.getOrNull()
                if (root != null) {
                    collectMatchingSubtitlesInTree(root, baseName, specs, depth = 0)
                }
            }

            specs.distinctBy { it.uri.toString() }
        }

    private fun collectMatchingSubtitlesInTree(
        dir: DocumentFile,
        baseName: String,
        out: MutableList<ExternalSubtitleSpec>,
        depth: Int,
    ) {
        if (depth > 3) return
        for (child in dir.listFiles()) {
            if (child.isDirectory) {
                collectMatchingSubtitlesInTree(child, baseName, out, depth + 1)
            } else {
                val name = child.name.orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                val candBase = name.substringBeforeLast('.').lowercase(Locale.US)
                if (ext in subtitleExtensions && (candBase == baseName || candBase.startsWith("$baseName."))) {
                    out += ExternalSubtitleSpec(
                        uri = child.uri,
                        label = name,
                        mimeType = ExoPlayerEngineAdapter.mimeTypeForSubtitleName(name),
                    )
                }
            }
        }
    }

    private fun scanDocumentTreeRecursive(
        doc: DocumentFile,
        folderLabel: String,
        treeUriString: String,
        existingByUri: Map<String, LocalVideoEntity>,
        out: MutableList<LocalVideoEntity>,
        depth: Int,
    ) {
        if (depth > 3) return
        for (child in doc.listFiles()) {
            if (child.isDirectory) {
                val subName = child.name?.takeIf { it.isNotBlank() } ?: folderLabel
                scanDocumentTreeRecursive(child, subName, treeUriString, existingByUri, out, depth + 1)
            } else {
                val name = child.name.orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                val mime = child.type.orEmpty().lowercase(Locale.US)
                val knownVideoByMeta = mime.startsWith("video/") || ext in videoExtensions
                val isUnknownOrBinary = mime.isBlank() ||
                    mime == "application/octet-stream" ||
                    mime == "binary/octet-stream"
                val sniffedVideo = if (!knownVideoByMeta && isUnknownOrBinary && ext !in subtitleExtensions) {
                    sniffSafVideoSignature(child.uri)
                } else {
                    false
                }
                if (knownVideoByMeta || sniffedVideo) {
                    val entity = inspectSafFile(
                        uri = child.uri,
                        folderName = folderLabel,
                        treeUriString = treeUriString,
                        existing = existingByUri[child.uri.toString()],
                        knownName = name,
                        knownSize = child.length(),
                        knownMime = mime.takeIf { it.isNotBlank() && it != "application/octet-stream" && it != "binary/octet-stream" },
                    )
                    if (entity != null) out += entity
                }
            }
        }
    }

    private fun sniffSafVideoSignature(uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(1024)
            val read = stream.read(buf).coerceAtLeast(0)
            if (read <= 0) false else MediaFormatCatalog.isPlayableVideoSignature(buf.copyOf(read))
        } ?: false
    }.getOrDefault(false)

    private fun inspectSafFile(
        uri: Uri,
        folderName: String,
        treeUriString: String?,
        existing: LocalVideoEntity?,
        knownName: String? = null,
        knownSize: Long? = null,
        knownMime: String? = null,
    ): LocalVideoEntity? {
        val uriStr = uri.toString()
        var displayName = knownName
        var size = knownSize ?: -1L
        if (displayName.isNullOrBlank() || size <= 0L) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (displayName.isNullOrBlank() && nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        if (size <= 0L && sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val resolvedKnownMime = knownMime?.ifBlank { null }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()

        val inspected = MediaCapabilityInspector.inspect(context, uri, resolvedKnownMime)
        val mime = inspected.detectedMimeType.takeIf { it.isNotBlank() }
            ?: resolvedKnownMime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: MediaFormatCatalog.mimeTypeForExtension(displayName?.substringAfterLast('.', "").orEmpty())
        val finalTitle = displayName?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "Local Video"
        val finalDurationMs = inspected.durationMs.takeIf { it > 0L } ?: existing?.durationMs ?: 0L

        return LocalVideoEntity(
            uriString = uriStr,
            title = finalTitle,
            folderName = existing?.folderName?.ifBlank { null } ?: folderName,
            sourceKind = if (treeUriString != null) "SAF_FOLDER" else "SAF_FILE",
            folderTreeUri = treeUriString ?: existing?.folderTreeUri,
            mimeType = mime,
            codecSummary = inspected.capabilitySummary,
            width = inspected.width.takeIf { it > 0 } ?: existing?.width ?: 0,
            height = inspected.height.takeIf { it > 0 } ?: existing?.height ?: 0,
            durationMs = finalDurationMs,
            sizeBytes = size.coerceAtLeast(0L),
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            isFavorite = existing?.isFavorite ?: false,
            lastPlayedAtMs = existing?.lastPlayedAtMs,
            addedAtMs = existing?.addedAtMs ?: System.currentTimeMillis(),
        )
    }

    private fun scanMediaStoreScoped(
        existingByUri: Map<String, LocalVideoEntity>,
    ): List<LocalVideoEntity> {
        val list = mutableListOf<LocalVideoEntity>()
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val uriStr = uri.toString()
                    val existing = existingByUri[uriStr]
                    val name = cursor.getString(nameCol) ?: "Video $id"
                    val dur = cursor.getLong(durCol).coerceAtLeast(0L)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val w = cursor.getInt(widthCol).coerceAtLeast(0)
                    val h = cursor.getInt(heightCol).coerceAtLeast(0)
                    val mime = cursor.getString(mimeCol) ?: "video/mp4"
                    val folder = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "MediaStore" else "MediaStore"

                    list += LocalVideoEntity(
                        uriString = uriStr,
                        title = name,
                        folderName = folder,
                        sourceKind = "MEDIASTORE",
                        mimeType = mime,
                        codecSummary = existing?.codecSummary?.ifBlank { null } ?: mime.uppercase(Locale.US),
                        width = w,
                        height = h,
                        durationMs = dur,
                        sizeBytes = size,
                        lastPositionMs = existing?.lastPositionMs ?: 0L,
                        isFavorite = existing?.isFavorite ?: false,
                        lastPlayedAtMs = existing?.lastPlayedAtMs,
                        addedAtMs = existing?.addedAtMs ?: System.currentTimeMillis(),
                    )
                }
            }
        }
        return list
    }
}

object LocalVideoThumbnailLoader {
    private val cache = object : LruCache<String, Bitmap>(48) {}

    suspend fun loadThumbnail(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        cache.get(key)?.let { return@withContext it }

        val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 200), null) }.getOrNull()
        } else {
            null
        } ?: runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                if (uri.scheme.equals("file", true) && !uri.path.isNullOrBlank()) {
                    retriever.setDataSource(uri.path)
                } else {
                    retriever.setDataSource(context, uri)
                }
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (bmp != null) {
            cache.put(key, bmp)
        }
        bmp
    }
}
