package com.televault.core.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.televault.core.common.util.CaptionBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "televault_settings")

data class UserPreferences(
    val supergroupChatId: String = "",
    val dryRunMode: Boolean = false,
    val autoUploadNewMedia: Boolean = false,
    val requireWifi: Boolean = true,
    val requireCharging: Boolean = false,
    val hideRelativePath: Boolean = false,
    val hideDeviceId: Boolean = false,
    val captionTemplate: String = CaptionBuilder.DEFAULT_TEMPLATE,
    val customBotApiServerUrl: String = "",
    val enableSmartTagging: Boolean = false,
    val globalEncryptionEnabled: Boolean = false,
    val backupTopicId: Long = 0L,
    val themeMode: String = "SYSTEM",
    val onboardingCompleted: Boolean = false
)

@Singleton
class TeleVaultPreferencesDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val SUPERGROUP_CHAT_ID = stringPreferencesKey("supergroup_chat_id")
        val DRY_RUN_MODE = booleanPreferencesKey("dry_run_mode")
        val AUTO_UPLOAD_NEW_MEDIA = booleanPreferencesKey("auto_upload_new_media")
        val REQUIRE_WIFI = booleanPreferencesKey("require_wifi")
        val REQUIRE_CHARGING = booleanPreferencesKey("require_charging")
        val HIDE_RELATIVE_PATH = booleanPreferencesKey("hide_relative_path")
        val HIDE_DEVICE_ID = booleanPreferencesKey("hide_device_id")
        val CAPTION_TEMPLATE = stringPreferencesKey("caption_template")
        val CUSTOM_BOT_API_SERVER_URL = stringPreferencesKey("custom_bot_api_server_url")
        val ENABLE_SMART_TAGGING = booleanPreferencesKey("enable_smart_tagging")
        val GLOBAL_ENCRYPTION_ENABLED = booleanPreferencesKey("global_encryption_enabled")
        val BACKUP_TOPIC_ID = longPreferencesKey("backup_topic_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            supergroupChatId = prefs[Keys.SUPERGROUP_CHAT_ID] ?: "",
            dryRunMode = prefs[Keys.DRY_RUN_MODE] ?: false,
            autoUploadNewMedia = prefs[Keys.AUTO_UPLOAD_NEW_MEDIA] ?: false,
            requireWifi = prefs[Keys.REQUIRE_WIFI] ?: true,
            requireCharging = prefs[Keys.REQUIRE_CHARGING] ?: false,
            hideRelativePath = prefs[Keys.HIDE_RELATIVE_PATH] ?: false,
            hideDeviceId = prefs[Keys.HIDE_DEVICE_ID] ?: false,
            captionTemplate = prefs[Keys.CAPTION_TEMPLATE] ?: CaptionBuilder.DEFAULT_TEMPLATE,
            customBotApiServerUrl = prefs[Keys.CUSTOM_BOT_API_SERVER_URL] ?: "",
            enableSmartTagging = prefs[Keys.ENABLE_SMART_TAGGING] ?: false,
            globalEncryptionEnabled = prefs[Keys.GLOBAL_ENCRYPTION_ENABLED] ?: false,
            backupTopicId = prefs[Keys.BACKUP_TOPIC_ID] ?: 0L,
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    suspend fun setSupergroupChatId(chatId: String) = context.dataStore.edit { it[Keys.SUPERGROUP_CHAT_ID] = chatId }
    suspend fun setDryRunMode(enabled: Boolean) = context.dataStore.edit { it[Keys.DRY_RUN_MODE] = enabled }
    suspend fun setAutoUploadNewMedia(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_UPLOAD_NEW_MEDIA] = enabled }
    suspend fun setRequireWifi(enabled: Boolean) = context.dataStore.edit { it[Keys.REQUIRE_WIFI] = enabled }
    suspend fun setRequireCharging(enabled: Boolean) = context.dataStore.edit { it[Keys.REQUIRE_CHARGING] = enabled }
    suspend fun setHideRelativePath(hide: Boolean) = context.dataStore.edit { it[Keys.HIDE_RELATIVE_PATH] = hide }
    suspend fun setHideDeviceId(hide: Boolean) = context.dataStore.edit { it[Keys.HIDE_DEVICE_ID] = hide }
    suspend fun setCaptionTemplate(template: String) = context.dataStore.edit { it[Keys.CAPTION_TEMPLATE] = template }
    suspend fun setCustomBotApiServerUrl(url: String) = context.dataStore.edit { it[Keys.CUSTOM_BOT_API_SERVER_URL] = url }
    suspend fun setEnableSmartTagging(enabled: Boolean) = context.dataStore.edit { it[Keys.ENABLE_SMART_TAGGING] = enabled }
    suspend fun setGlobalEncryptionEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.GLOBAL_ENCRYPTION_ENABLED] = enabled }
    suspend fun setBackupTopicId(topicId: Long) = context.dataStore.edit { it[Keys.BACKUP_TOPIC_ID] = topicId }
    suspend fun setThemeMode(mode: String) = context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    suspend fun setOnboardingCompleted(completed: Boolean) = context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
}
