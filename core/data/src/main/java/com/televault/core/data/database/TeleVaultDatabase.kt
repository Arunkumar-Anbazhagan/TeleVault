package com.televault.core.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import java.io.File

@Database(
    entities = [
        MediaFileEntity::class,
        QueueItemEntity::class,
        BotEntity::class,
        RuleEntity::class,
        TopicCacheEntity::class,
        BackupRecordEntity::class,
        FolderEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class TeleVaultDatabase : RoomDatabase() {

    abstract fun mediaFileDao(): MediaFileDao
    abstract fun queueDao(): QueueDao
    abstract fun botDao(): BotDao
    abstract fun ruleDao(): RuleDao
    abstract fun topicCacheDao(): TopicCacheDao
    abstract fun backupDao(): BackupDao
    abstract fun folderDao(): FolderDao

    /**
     * Executes a full WAL checkpoint to ensure all uncommitted WAL pages are flushed to the main SQLite DB file.
     */
    fun checkpoint() {
        openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
    }

    /**
     * Creates a consistent point-in-time snapshot of the database using SQLite's VACUUM INTO.
     */
    fun vacuumInto(destinationFile: File) {
        if (destinationFile.exists()) {
            destinationFile.delete()
        }
        val path = destinationFile.absolutePath.replace("'", "''")
        openHelper.writableDatabase.execSQL("VACUUM INTO '$path'")
    }

    companion object {
        const val DATABASE_NAME = "televault.db"
    }
}
