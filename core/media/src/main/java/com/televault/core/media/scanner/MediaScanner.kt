package com.televault.core.media.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.media.metadata.ExifMetadataExtractor
import com.televault.core.media.util.FileHashUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaFileDao: MediaFileDao,
    private val folderDao: FolderDao,
    private val queueDao: QueueDao,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) {

    fun isPathExcluded(relativePath: String, fileName: String, excludedFolders: Set<String>): Boolean {
        if (excludedFolders.isEmpty()) return false
        val cleanPath = relativePath.trim('/', '\\').lowercase()
        val segments = cleanPath.split('/', '\\').filter { it.isNotBlank() }
        val cleanName = fileName.trim().lowercase()

        return excludedFolders.any { excluded ->
            val norm = excluded.trim('/', '\\').lowercase()
            if (norm.isEmpty()) false
            else {
                segments.any { seg ->
                    seg == norm ||
                    (norm.endsWith("s") && seg == norm.dropLast(1)) ||
                    (seg.endsWith("s") && norm == seg.dropLast(1))
                } ||
                cleanPath.contains(norm) ||
                cleanName == norm ||
                cleanPath.startsWith(norm) ||
                cleanPath.endsWith(norm)
            }
        }
    }

    /**
     * Scans MediaStore (Images & Videos) and any configured SAF folders.
     * Returns a list of newly discovered, deduplicated MediaFileEntities.
     */
    suspend fun scanAll(onProgress: ((scanned: Int, newFiles: Int) -> Unit)? = null): List<MediaFileEntity> = withContext(Dispatchers.IO) {
        val prefs = try { preferencesDataSource.preferencesFlow.first() } catch (e: Exception) { null }
        val excludedFolders = prefs?.excludedScanFolders ?: emptySet()
        val newMediaFiles = mutableListOf<MediaFileEntity>()
        var scannedCount = 0

        // 1. Scan MediaStore Images
        val mediaStoreImages = scanMediaStoreUri(
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isImage = true,
            excludedFolders = excludedFolders
        )
        for (item in mediaStoreImages) {
            scannedCount++
            val entity = processDiscoveredFile(item.uri, item.name, item.relativePath, item.size, item.mimeType, item.dateModifiedMs)
            if (entity != null) {
                newMediaFiles.add(entity)
            }
            onProgress?.invoke(scannedCount, newMediaFiles.size)
        }

        // 2. Scan MediaStore Videos
        val mediaStoreVideos = scanMediaStoreUri(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isImage = false,
            excludedFolders = excludedFolders
        )
        for (item in mediaStoreVideos) {
            scannedCount++
            val entity = processDiscoveredFile(item.uri, item.name, item.relativePath, item.size, item.mimeType, item.dateModifiedMs)
            if (entity != null) {
                newMediaFiles.add(entity)
            }
            onProgress?.invoke(scannedCount, newMediaFiles.size)
        }

        // 3. Scan SAF folders
        val folders = folderDao.getActiveFolders()
        for (folder in folders) {
            scanSafFolder(folder, excludedFolders) { uri, name, path, size, mime, mtime ->
                scannedCount++
                val entity = processDiscoveredFile(uri, name, path, size, mime, mtime)
                if (entity != null) {
                    newMediaFiles.add(entity)
                }
                onProgress?.invoke(scannedCount, newMediaFiles.size)
            }
            folderDao.updateLastScanned(folder.id)
        }

        StructuredLogger.i("MediaScanner", "Scan complete. Checked: $scannedCount, New files: ${newMediaFiles.size}")
        newMediaFiles
    }

    private suspend fun processDiscoveredFile(
        uri: Uri,
        fileName: String,
        relativePath: String,
        sizeBytes: Long,
        mimeType: String,
        dateModifiedMs: Long
    ): MediaFileEntity? {
        if (sizeBytes <= 0) return null

        val uriString = uri.toString()

        // 1. Fast path: check if this URI is already recorded in the database
        val existingByUri = mediaFileDao.getByUri(uriString)
        if (existingByUri != null) {
            if (existingByUri.isUploaded) {
                return null // Already uploaded, nothing to do
            }
            // File exists in DB but is not uploaded yet.
            // Check if it is already actively in the upload queue (PENDING or UPLOADING)
            val activeInQueue = queueDao.countActiveByMediaFileId(existingByUri.id)
            if (activeInQueue > 0) {
                return null // Already pending or uploading
            }
            // File needs to be queued for backup!
            return existingByUri
        }

        // 2. Open stream and calculate streaming SHA-256 for newly seen URI
        val sha256 = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                FileHashUtil.computeSha256(stream)
            }
        } catch (e: Exception) {
            StructuredLogger.w("MediaScanner", "Failed to hash $fileName: ${e.message}")
            null
        } ?: return null

        // 3. Deduplication: check if this SHA-256 has already been indexed
        val existing = mediaFileDao.findBySha256(sha256)
        if (existing != null) {
            if (existing.isUploaded) {
                StructuredLogger.d("MediaScanner", "Skipping duplicate uploaded file: $fileName (Matches hash ${sha256.take(8)})")
                // Update URI if file was moved or renamed
                if (existing.uri != uriString) {
                    mediaFileDao.upsert(existing.copy(uri = uriString, relativePath = relativePath, fileName = fileName))
                }
                return null
            }

            // Existing record is not uploaded yet
            val updated = if (existing.uri != uriString) {
                existing.copy(uri = uriString, relativePath = relativePath, fileName = fileName).also {
                    mediaFileDao.upsert(it)
                }
            } else {
                existing
            }

            val activeInQueue = queueDao.countActiveByMediaFileId(updated.id)
            if (activeInQueue > 0) {
                return null
            }
            return updated
        }

        // 4. Truly new file: extract metadata and store in database
        val metadata = ExifMetadataExtractor.extract(
            inputStreamProvider = { context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot open stream") },
            fileName = fileName,
            fallbackMtimeEpochMs = dateModifiedMs
        )

        val entity = MediaFileEntity(
            id = UUID.randomUUID().toString(),
            uri = uriString,
            relativePath = relativePath,
            fileName = fileName,
            fileSizeBytes = sizeBytes,
            mimeType = mimeType,
            sha256Hash = sha256,
            dateTakenEpochMs = metadata.dateTakenEpochMs,
            dateAddedEpochMs = System.currentTimeMillis(),
            width = metadata.width,
            height = metadata.height,
            isUploaded = false
        )

        mediaFileDao.upsert(entity)
        return entity
    }

    private data class DiscoveredItem(
        val uri: Uri,
        val name: String,
        val relativePath: String,
        val size: Long,
        val mimeType: String,
        val dateModifiedMs: Long
    )

    private fun scanMediaStoreUri(collection: Uri, isImage: Boolean, excludedFolders: Set<String>): List<DiscoveredItem> {
        val items = mutableListOf<DiscoveredItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.MediaColumns.RELATIVE_PATH
            } else {
                MediaStore.MediaColumns.DATA
            }
        )

        try {
            val cursor = context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val mtimeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    c.getColumnIndex(MediaStore.MediaColumns.DATA)
                }

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "unnamed"
                    val size = c.getLong(sizeCol)
                    val mime = c.getString(mimeCol) ?: if (isImage) "image/jpeg" else "video/mp4"
                    val mtimeSec = c.getLong(mtimeCol)
                    val relPath = if (pathCol != -1) c.getString(pathCol) ?: name else name

                    // Filter out excluded folders
                    if (isPathExcluded(relPath, name, excludedFolders)) {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, id)

                    items.add(
                        DiscoveredItem(
                            uri = contentUri,
                            name = name,
                            relativePath = relPath,
                            size = size,
                            mimeType = mime,
                            dateModifiedMs = mtimeSec * 1000L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            StructuredLogger.e("MediaScanner", "Error querying MediaStore collection $collection: ${e.message}", e)
        }
        return items
    }

    private suspend fun scanSafFolder(
        folder: FolderEntity,
        excludedFolders: Set<String>,
        consumer: suspend (Uri, String, String, Long, String, Long) -> Unit
    ) {
        if (isPathExcluded(folder.displayName, "", excludedFolders)) {
            StructuredLogger.d("MediaScanner", "Skipping excluded SAF folder: ${folder.displayName}")
            return
        }
        try {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(folder.treeUri)) ?: return
            traverseDocFile(rootDoc, folder.displayName, folder, excludedFolders, consumer)
        } catch (e: Exception) {
            StructuredLogger.w("MediaScanner", "Failed to scan SAF folder ${folder.displayName}: ${e.message}")
        }
    }

    private suspend fun traverseDocFile(
        dir: DocumentFile,
        currentPath: String,
        folder: FolderEntity,
        excludedFolders: Set<String>,
        consumer: suspend (Uri, String, String, Long, String, Long) -> Unit
    ) {
        val files = dir.listFiles()
        for (file in files) {
            val name = file.name ?: continue
            if (folder.ignoreHidden && name.startsWith(".")) continue

            val subPath = if (currentPath.isEmpty()) name else "$currentPath/$name"
            if (isPathExcluded(subPath, name, excludedFolders)) {
                continue
            }

            if (file.isDirectory) {
                if (folder.isRecursive) {
                    traverseDocFile(file, subPath, folder, excludedFolders, consumer)
                }
            } else {
                val mime = file.type ?: "application/octet-stream"
                val isImg = mime.startsWith("image/")
                val isVid = mime.startsWith("video/")
                if ((isImg && folder.includeImages) || (isVid && folder.includeVideos) || (!isImg && !isVid)) {
                    val fullPath = if (currentPath.isEmpty()) name else "$currentPath/$name"
                    consumer(file.uri, name, fullPath, file.length(), mime, file.lastModified())
                }
            }
        }
    }
}
