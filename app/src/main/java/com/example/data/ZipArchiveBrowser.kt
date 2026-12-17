package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.example.player.MediaFormatCatalog
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ZipVideoEntry(
    val entryName: String,
    val displayName: String,
    val extension: String,
    val uncompressedBytes: Long,
)

data class LocalZipFileSummary(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
)

/**
 * Pure, safe ZIP inspection and zip-slip-protected extraction helpers for local archives only.
 */
object ZipArchiveBrowser {

    fun listVideoEntries(zipStream: InputStream): List<ZipVideoEntry> {
        val out = mutableListOf<ZipVideoEntry>()
        ZipInputStream(BufferedInputStream(zipStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val cleanName = sanitizeZipEntryPath(entry.name)
                    val ext = MediaFormatCatalog.extractExtension(cleanName)
                    if (cleanName != null && MediaFormatCatalog.isVideoExtension(ext)) {
                        val fileName = cleanName.substringAfterLast('/')
                        out.add(
                            ZipVideoEntry(
                                entryName = entry.name,
                                displayName = fileName,
                                extension = ext.orEmpty(),
                                uncompressedBytes = entry.size.coerceAtLeast(0L),
                            )
                        )
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return out.sortedBy { it.displayName.lowercase() }
    }

    /**
     * Prevents directory traversal ("zip-slip") attacks; rejects any entry containing ".." or leading "/".
     */
    fun sanitizeZipEntryPath(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it == "." || it.isBlank() }) return null
        return segments.joinToString("/")
    }

    fun resolveSafeExtractionTarget(targetRootDir: File, entryName: String): File {
        val safeRelative = sanitizeZipEntryPath(entryName)
            ?: throw SecurityException("Unsafe archive entry path: $entryName")
        val canonicalRoot = targetRootDir.canonicalPath
        val outFile = File(targetRootDir, safeRelative)
        val canonicalOut = outFile.canonicalPath
        if (!canonicalOut.startsWith(canonicalRoot + File.separator)) {
            throw SecurityException("Blocked zip-slip traversal path: $entryName")
        }
        return outFile
    }

    fun extractSingleVideoEntry(
        zipStream: InputStream,
        entryName: String,
        targetRootDir: File,
        onProgress: (Long) -> Unit = {},
    ): File {
        if (!targetRootDir.exists()) targetRootDir.mkdirs()
        val destFile = resolveSafeExtractionTarget(targetRootDir, entryName)
        destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

        ZipInputStream(BufferedInputStream(zipStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == entryName) {
                    val buf = ByteArray(64 * 1024)
                    var copied = 0L
                    FileOutputStream(destFile).use { fos ->
                        while (true) {
                            val read = zis.read(buf)
                            if (read <= 0) break
                            fos.write(buf, 0, read)
                            copied += read
                            onProgress(copied)
                        }
                    }
                    return destFile
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        throw IllegalStateException("Selected video entry was not found in the archive.")
    }

    fun scanDeviceDownloadZips(): List<LocalZipFileSummary> {
        val dirs = listOfNotNull(
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull(),
        ).distinctBy { it.absolutePath }

        return dirs.flatMap { dir ->
            dir.listFiles().orEmpty()
                .filter { it.isFile && it.extension.equals("zip", ignoreCase = true) && it.canRead() }
                .map { file ->
                    LocalZipFileSummary(
                        uriString = Uri.fromFile(file).toString(),
                        displayName = file.name,
                        sizeBytes = file.length(),
                    )
                }
        }.sortedBy { it.displayName.lowercase() }
    }

    suspend fun inspectZipUri(context: Context, uri: Uri): Result<Pair<String, List<ZipVideoEntry>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveUriDisplayName(context, uri)
                val stream = openUriInputStream(context, uri)
                    ?: throw IllegalStateException("Unable to open ZIP file.")
                stream.use { s ->
                    val entries = listVideoEntries(s)
                    displayName to entries
                }
            }
        }

    suspend fun extractEntryToPlayableCache(
        context: Context,
        zipUri: Uri,
        entryName: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val extractRoot = File(context.cacheDir, "cinetra_zip_videos")
            if (!extractRoot.exists()) extractRoot.mkdirs()
            // Prune older extracted files beyond 2 most recent to keep cache lean
            extractRoot.listFiles().orEmpty()
                .sortedByDescending { it.lastModified() }
                .drop(2)
                .forEach { old -> runCatching { old.deleteRecursively() } }

            val targetSubdir = File(extractRoot, System.currentTimeMillis().toString())
            val stream = openUriInputStream(context, zipUri)
                ?: throw IllegalStateException("Unable to open ZIP archive.")
            stream.use { s ->
                extractSingleVideoEntry(s, entryName, targetSubdir)
            }
        }
    }

    private fun openUriInputStream(context: Context, uri: Uri): InputStream? {
        return if (uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
            FileInputStream(File(uri.path!!))
        } else {
            context.contentResolver.openInputStream(uri)
        }
    }

    private fun resolveUriDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            return uri.lastPathSegment ?: "archive.zip"
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "archive.zip"
    }
}
