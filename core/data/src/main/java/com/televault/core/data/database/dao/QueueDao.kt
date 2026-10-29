package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.common.model.UploadStatus
import com.televault.core.data.database.entity.QueueItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: QueueItemEntity): Long

    @Update
    suspend fun update(item: QueueItemEntity)

    @Query("SELECT * FROM upload_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QueueItemEntity?

    @Query("SELECT * FROM upload_queue WHERE status = 'PENDING' ORDER BY id ASC LIMIT :limit")
    suspend fun getPendingItems(limit: Int): List<QueueItemEntity>

    @Query("SELECT * FROM upload_queue ORDER BY id DESC")
    fun getAllFlow(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM upload_queue WHERE status = :status ORDER BY id DESC")
    fun getByStatusFlow(status: UploadStatus): Flow<List<QueueItemEntity>>

    @Query("SELECT COUNT(*) FROM upload_queue WHERE status = :status")
    fun getCountByStatusFlow(status: UploadStatus): Flow<Int>

    @Query("UPDATE upload_queue SET status = :status, updatedAtEpochMs = :timestamp WHERE id = :id")
    suspend fun updateStatus(id: Long, status: UploadStatus, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE upload_queue SET status = :status, assignedBotToken = :botToken, progressPercent = :progress, lastError = :error, updatedAtEpochMs = :timestamp WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        status: UploadStatus,
        botToken: String?,
        progress: Int,
        error: String?,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("UPDATE upload_queue SET attempts = attempts + 1, lastError = :error, status = :status, updatedAtEpochMs = :timestamp WHERE id = :id")
    suspend fun recordAttempt(
        id: Long,
        status: UploadStatus,
        error: String?,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("UPDATE upload_queue SET status = 'PENDING', lastError = NULL, attempts = 0 WHERE status = 'FAILED'")
    suspend fun retryAllFailed()

    @Query("UPDATE upload_queue SET status = 'PENDING', lastError = NULL WHERE id = :id")
    suspend fun retryItem(id: Long)

    @Query("UPDATE upload_queue SET status = 'PAUSED' WHERE status = 'PENDING' OR status = 'UPLOADING'")
    suspend fun pauseAll()

    @Query("UPDATE upload_queue SET status = 'PENDING' WHERE status = 'PAUSED'")
    suspend fun resumeAll()

    @Query("UPDATE upload_queue SET status = 'PENDING' WHERE status = 'UPLOADING'")
    suspend fun resetStuckUploading()

    @Query("DELETE FROM upload_queue WHERE status = 'DONE'")
    suspend fun clearCompleted()

    @Query("DELETE FROM upload_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM upload_queue WHERE mediaFileId = :mediaFileId AND (status = 'PENDING' OR status = 'UPLOADING')")
    suspend fun countActiveByMediaFileId(mediaFileId: String): Int

    @Query("SELECT COUNT(*) FROM upload_queue WHERE status = 'PENDING'")
    suspend fun getPendingCount(): Int

    @Query("DELETE FROM upload_queue WHERE mediaFileId = :mediaFileId AND status = 'FAILED'")
    suspend fun deleteFailedByMediaFileId(mediaFileId: String)
}
