package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.televault.core.data.database.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("SELECT * FROM source_folders WHERE isEnabled = 1 ORDER BY id ASC")
    suspend fun getActiveFolders(): List<FolderEntity>

    @Query("SELECT * FROM source_folders ORDER BY id ASC")
    fun getAllFlow(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM source_folders WHERE treeUri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): FolderEntity?

    @Query("UPDATE source_folders SET lastScannedEpochMs = :timestamp WHERE id = :id")
    suspend fun updateLastScanned(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM source_folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}
