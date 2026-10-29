package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.data.database.entity.MediaFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaFileDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(file: MediaFileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: MediaFileEntity): Long

    @Update
    suspend fun update(file: MediaFileEntity)

    @Query("SELECT * FROM media_files WHERE sha256Hash = :sha256 LIMIT 1")
    suspend fun findBySha256(sha256: String): MediaFileEntity?

    @Query("SELECT * FROM media_files WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaFileEntity?

    @Query("SELECT * FROM media_files WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): MediaFileEntity?

    @Query("SELECT * FROM media_files ORDER BY dateAddedEpochMs DESC")
    fun getAllFlow(): Flow<List<MediaFileEntity>>

    @Query("SELECT * FROM media_files WHERE isUploaded = 1 ORDER BY uploadedAtEpochMs DESC")
    fun getUploadedFlow(): Flow<List<MediaFileEntity>>

    @Query("SELECT COUNT(*) FROM media_files")
    fun getTotalCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_files WHERE isUploaded = 1")
    fun getUploadedCountFlow(): Flow<Int>

    @Query("SELECT SUM(fileSizeBytes) FROM media_files WHERE isUploaded = 1")
    fun getUploadedBytesFlow(): Flow<Long?>

    @Query("UPDATE media_files SET isUploaded = 1, uploadedAtEpochMs = :uploadedAt, telegramMessageId = :msgId, telegramFileId = :fileId WHERE id = :id")
    suspend fun markUploaded(id: String, uploadedAt: Long, msgId: Long?, fileId: String?)

    @Query("SELECT * FROM media_files WHERE sha256Hash LIKE :prefix || '%' AND fileSizeBytes = :sizeBytes LIMIT 1")
    suspend fun findBySha256PrefixAndSize(prefix: String, sizeBytes: Long): MediaFileEntity?

    @Query("SELECT * FROM media_files WHERE fileName = :fileName AND fileSizeBytes = :sizeBytes LIMIT 1")
    suspend fun findByFileNameAndSize(fileName: String, sizeBytes: Long): MediaFileEntity?
}
