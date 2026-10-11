package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.data.database.entity.BackupRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backup: BackupRecordEntity): Long

    @Update
    suspend fun update(backup: BackupRecordEntity)

    @Query("SELECT * FROM backup_records ORDER BY timestampEpochMs DESC")
    fun getAllFlow(): Flow<List<BackupRecordEntity>>

    @Query("SELECT * FROM backup_records WHERE isPinned = 1 ORDER BY timestampEpochMs DESC LIMIT 1")
    suspend fun getLatestPinned(): BackupRecordEntity?

    @Query("UPDATE backup_records SET isPinned = 0 WHERE isPinned = 1")
    suspend fun unpinAll()

    @Query("UPDATE backup_records SET isPinned = 1, telegramMessageId = :messageId, status = 'CLOUD_PINNED' WHERE id = :id")
    suspend fun markPinned(id: Long, messageId: Long)

    @Query("SELECT * FROM backup_records ORDER BY timestampEpochMs DESC LIMIT :limit")
    suspend fun getRecentBackups(limit: Int): List<BackupRecordEntity>

    @Query("DELETE FROM backup_records WHERE id NOT IN (SELECT id FROM backup_records ORDER BY timestampEpochMs DESC LIMIT :keepCount)")
    suspend fun pruneOldBackups(keepCount: Int = 5)
}
