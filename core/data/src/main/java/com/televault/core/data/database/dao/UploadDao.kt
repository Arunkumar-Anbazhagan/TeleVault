package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.data.database.entity.UploadEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UploadDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(upload: UploadEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(upload: UploadEntity): Long

    @Update
    suspend fun update(upload: UploadEntity)

    @Query("SELECT * FROM uploads WHERE sha256 = :sha256 AND chatId = :chatId LIMIT 1")
    suspend fun findBySha256AndChatId(sha256: String, chatId: Long): UploadEntity?

    @Query("SELECT * FROM uploads WHERE chatId = :chatId AND status = 'uploaded'")
    suspend fun getUploadedForChat(chatId: Long): List<UploadEntity>

    @Query("SELECT COUNT(*) FROM uploads WHERE chatId = :chatId AND status = 'uploaded'")
    suspend fun getUploadedCountForChat(chatId: Long): Int

    @Query("SELECT COUNT(*) FROM uploads WHERE chatId = :chatId AND status = 'uploaded'")
    fun getUploadedCountForChatFlow(chatId: Long): Flow<Int>

    @Query("UPDATE uploads SET status = 'uploading', attempts = attempts + 1 WHERE sha256 = :sha256 AND chatId = :chatId")
    suspend fun markUploading(sha256: String, chatId: Long)

    @Query("UPDATE uploads SET status = 'uploaded', messageId = :messageId, remoteFileUniqueId = :remoteFileUniqueId, uploadedAt = :uploadedAt WHERE sha256 = :sha256 AND chatId = :chatId")
    suspend fun markUploaded(sha256: String, chatId: Long, messageId: Long, remoteFileUniqueId: String?, uploadedAt: Long)

    @Query("UPDATE uploads SET status = 'pending' WHERE status = 'uploading' AND chatId = :chatId")
    suspend fun resetStaleUploading(chatId: Long)

    @Query("UPDATE uploads SET status = 'pending' WHERE status = 'uploading'")
    suspend fun resetAllStaleUploading()

    @Query("SELECT * FROM uploads WHERE status = 'uploading'")
    suspend fun getStaleUploading(): List<UploadEntity>
}
