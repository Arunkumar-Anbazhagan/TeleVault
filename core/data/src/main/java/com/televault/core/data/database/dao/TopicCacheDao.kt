package com.televault.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.televault.core.data.database.entity.TopicCacheEntity

@Dao
interface TopicCacheDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(topic: TopicCacheEntity): Long

    @Query("SELECT * FROM topic_cache WHERE topicName = :topicName AND supergroupId = :supergroupId LIMIT 1")
    suspend fun getTopic(topicName: String, supergroupId: String): TopicCacheEntity?

    @Query("SELECT * FROM topic_cache WHERE supergroupId = :supergroupId")
    suspend fun getAllForSupergroup(supergroupId: String): List<TopicCacheEntity>

    @Query("DELETE FROM topic_cache WHERE supergroupId = :supergroupId")
    suspend fun clearForSupergroup(supergroupId: String)
}
