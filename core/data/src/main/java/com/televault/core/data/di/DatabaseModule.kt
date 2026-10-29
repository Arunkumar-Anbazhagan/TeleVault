package com.televault.core.data.di

import android.content.Context
import androidx.room.Room
import com.televault.core.data.database.TeleVaultDatabase
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.dao.UploadDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): TeleVaultDatabase {
        return Room.databaseBuilder(
            context,
            TeleVaultDatabase::class.java,
            TeleVaultDatabase.DATABASE_NAME
        )
        .addMigrations(TeleVaultDatabase.MIGRATION_1_2)
        .fallbackToDestructiveMigration()
        .build()
    }

    @Provides
    fun provideMediaFileDao(db: TeleVaultDatabase): MediaFileDao = db.mediaFileDao()

    @Provides
    fun provideQueueDao(db: TeleVaultDatabase): QueueDao = db.queueDao()

    @Provides
    fun provideBotDao(db: TeleVaultDatabase): BotDao = db.botDao()

    @Provides
    fun provideRuleDao(db: TeleVaultDatabase): RuleDao = db.ruleDao()

    @Provides
    fun provideTopicCacheDao(db: TeleVaultDatabase): TopicCacheDao = db.topicCacheDao()

    @Provides
    fun provideBackupDao(db: TeleVaultDatabase): BackupDao = db.backupDao()

    @Provides
    fun provideFolderDao(db: TeleVaultDatabase): FolderDao = db.folderDao()

    @Provides
    fun provideUploadDao(db: TeleVaultDatabase): UploadDao = db.uploadDao()
}
