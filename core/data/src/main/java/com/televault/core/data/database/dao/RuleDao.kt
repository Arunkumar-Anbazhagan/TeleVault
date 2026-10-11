package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.data.database.entity.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: RuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<RuleEntity>)

    @Update
    suspend fun update(rule: RuleEntity)

    @Query("SELECT * FROM classification_rules WHERE isEnabled = 1 ORDER BY priority ASC")
    suspend fun getActiveRulesOrdered(): List<RuleEntity>

    @Query("SELECT * FROM classification_rules ORDER BY priority ASC")
    fun getAllFlow(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM classification_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RuleEntity?

    @Query("SELECT COUNT(*) FROM classification_rules")
    suspend fun getCount(): Int

    @Query("DELETE FROM classification_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
