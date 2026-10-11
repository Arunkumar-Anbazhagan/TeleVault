package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.common.model.BotStatus
import com.televault.core.data.database.entity.BotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(bot: BotEntity): Long

    @Update
    suspend fun update(bot: BotEntity)

    @Query("SELECT * FROM telegram_bots WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): BotEntity?

    @Query("SELECT * FROM telegram_bots WHERE token = :token LIMIT 1")
    suspend fun getByToken(token: String): BotEntity?

    @Query("SELECT * FROM telegram_bots WHERE status = 'ACTIVE' OR status = 'RATE_LIMITED' ORDER BY failureCount ASC")
    suspend fun getAvailableBots(): List<BotEntity>

    @Query("SELECT * FROM telegram_bots ORDER BY id ASC")
    fun getAllFlow(): Flow<List<BotEntity>>

    @Query("SELECT COUNT(*) FROM telegram_bots WHERE status = 'ACTIVE'")
    fun getActiveBotCountFlow(): Flow<Int>

    @Query("UPDATE telegram_bots SET status = :status, retryAfterUntilEpochMs = :retryUntil WHERE id = :id")
    suspend fun updateStatus(id: Long, status: BotStatus, retryUntil: Long = 0L)

    @Query("UPDATE telegram_bots SET failureCount = failureCount + 1 WHERE id = :id")
    suspend fun incrementFailure(id: Long)

    @Query("UPDATE telegram_bots SET failureCount = 0 WHERE id = :id")
    suspend fun resetFailure(id: Long)

    @Query("DELETE FROM telegram_bots WHERE id = :id")
    suspend fun deleteById(id: Long)
}
