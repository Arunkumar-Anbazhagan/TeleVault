package com.televault.core.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.televault.core.common.util.CaptionBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "televault_settings")

data class UserPreferences(
    val supergroupChatId: String = "",
    val dryRunMode: Boolean = false,
    val autoUploadNewMedia: Boolean = true,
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
    val onboardingCompleted: Boolean = false,
    // Proxy Settings
    val proxyEnabled: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 1080,
    val proxyType: String = "SOCKS", // "SOCKS" or "HTTP"
    // Dual-Engine Settings
    val activeConnectionMode: String = "BOT_POOL", // "BOT_POOL" or "USER_ACCOUNT"
    val telegramApiId: Int = 0,
    val telegramApiHash: String = "",
    val mtprotoTargetChatId: Long = 0L,
    val mtprotoTargetTitle: String = "Saved Messages",
    val mtprotoTargetType: String = "SAVED_MESSAGES", // "SAVED_MESSAGES", "CHANNEL", or "SUPERGROUP"
    val uploadPreviewsEnabled: Boolean = true,
    val previewResolution: String = "MEDIUM", // "LOW", "MEDIUM", "HIGH"
    val mediaUploadMode: String = "DOCUMENT", // always DOCUMENT for actual files
    val backupScheduleMode: String = "AS_SOON_AS_DETECTED", // "AS_SOON_AS_DETECTED", "SCHEDULED", "MANUAL"
    val scheduledBackupHour: Int = 0,
    val scheduledBackupMinute: Int = 0,
    val maxUploadFileSizeMb: Long = 0L, // 0L means unlimited
    val excludedScanFolders: Set<String> = emptySet()
)

@Singleton
open class TeleVaultPreferencesDataSource internal constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") dummy: Any?
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, null)

    constructor() : this(null, null)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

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
        // Proxy
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val PROXY_TYPE = stringPreferencesKey("proxy_type")
        // Dual engine
        val ACTIVE_CONNECTION_MODE = stringPreferencesKey("active_connection_mode")
        val TELEGRAM_API_ID = intPreferencesKey("telegram_api_id")
        val TELEGRAM_API_HASH = stringPreferencesKey("telegram_api_hash")
        val MTPROTO_TARGET_CHAT_ID = longPreferencesKey("mtproto_target_chat_id")
        val MTPROTO_TARGET_TITLE = stringPreferencesKey("mtproto_target_title")
        val MTPROTO_TARGET_TYPE = stringPreferencesKey("mtproto_target_type")
        val UPLOAD_PREVIEWS_ENABLED = booleanPreferencesKey("upload_previews_enabled")
        val PREVIEW_RESOLUTION = stringPreferencesKey("preview_resolution")
        val MEDIA_UPLOAD_MODE = stringPreferencesKey("media_upload_mode")
        val BACKUP_SCHEDULE_MODE = stringPreferencesKey("backup_schedule_mode")
        val SCHEDULED_BACKUP_HOUR = intPreferencesKey("scheduled_backup_hour")
        val SCHEDULED_BACKUP_MINUTE = intPreferencesKey("scheduled_backup_minute")
        val MAX_UPLOAD_FILE_SIZE_MB = longPreferencesKey("max_upload_file_size_mb")
        val EXCLUDED_SCAN_FOLDERS = stringSetPreferencesKey("excluded_scan_folders")
    }

    open val preferencesFlow: Flow<UserPreferences> = context?.dataStore?.data?.map { prefs ->
        val legacyAuto = prefs[Keys.AUTO_UPLOAD_NEW_MEDIA] ?: false
        val defaultMode = if (legacyAuto) "AS_SOON_AS_DETECTED" else "AS_SOON_AS_DETECTED"
        UserPreferences(
            supergroupChatId = prefs[Keys.SUPERGROUP_CHAT_ID] ?: "",
            dryRunMode = prefs[Keys.DRY_RUN_MODE] ?: false,
            autoUploadNewMedia = prefs[Keys.AUTO_UPLOAD_NEW_MEDIA] ?: true,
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
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            proxyHost = prefs[Keys.PROXY_HOST] ?: "",
            proxyPort = prefs[Keys.PROXY_PORT] ?: 1080,
            proxyType = prefs[Keys.PROXY_TYPE] ?: "SOCKS",
            activeConnectionMode = prefs[Keys.ACTIVE_CONNECTION_MODE] ?: "BOT_POOL",
            telegramApiId = prefs[Keys.TELEGRAM_API_ID] ?: 0,
            telegramApiHash = prefs[Keys.TELEGRAM_API_HASH] ?: "",
            mtprotoTargetChatId = prefs[Keys.MTPROTO_TARGET_CHAT_ID] ?: 0L,
            mtprotoTargetTitle = prefs[Keys.MTPROTO_TARGET_TITLE] ?: "Saved Messages",
            mtprotoTargetType = prefs[Keys.MTPROTO_TARGET_TYPE] ?: "SAVED_MESSAGES",
            uploadPreviewsEnabled = prefs[Keys.UPLOAD_PREVIEWS_ENABLED] ?: true,
            previewResolution = prefs[Keys.PREVIEW_RESOLUTION] ?: "MEDIUM",
            mediaUploadMode = prefs[Keys.MEDIA_UPLOAD_MODE] ?: "DOCUMENT",
            backupScheduleMode = prefs[Keys.BACKUP_SCHEDULE_MODE] ?: defaultMode,
            scheduledBackupHour = prefs[Keys.SCHEDULED_BACKUP_HOUR] ?: 0,
            scheduledBackupMinute = prefs[Keys.SCHEDULED_BACKUP_MINUTE] ?: 0,
            maxUploadFileSizeMb = prefs[Keys.MAX_UPLOAD_FILE_SIZE_MB] ?: 0L,
            excludedScanFolders = prefs[Keys.EXCLUDED_SCAN_FOLDERS] ?: emptySet()
        )
    } ?: kotlinx.coroutines.flow.flowOf(UserPreferences())

    open val preferencesStateFlow: kotlinx.coroutines.flow.StateFlow<UserPreferences> by lazy {
        preferencesFlow.stateIn(
            scope = scope,
            started = kotlinx.coroutines.flow.SharingStarted.Eagerly,
            initialValue = UserPreferences()
        )
    }

    open val currentPreferences: UserPreferences
        get() = preferencesStateFlow.value

    suspend fun setSupergroupChatId(chatId: String) { context?.dataStore?.edit { it[Keys.SUPERGROUP_CHAT_ID] = chatId } }
    suspend fun setDryRunMode(enabled: Boolean) { context?.dataStore?.edit { it[Keys.DRY_RUN_MODE] = enabled } }
    suspend fun setAutoUploadNewMedia(enabled: Boolean) { context?.dataStore?.edit { it[Keys.AUTO_UPLOAD_NEW_MEDIA] = enabled } }
    suspend fun setRequireWifi(enabled: Boolean) { context?.dataStore?.edit { it[Keys.REQUIRE_WIFI] = enabled } }
    suspend fun setRequireCharging(enabled: Boolean) { context?.dataStore?.edit { it[Keys.REQUIRE_CHARGING] = enabled } }
    suspend fun setHideRelativePath(hide: Boolean) { context?.dataStore?.edit { it[Keys.HIDE_RELATIVE_PATH] = hide } }
    suspend fun setHideDeviceId(hide: Boolean) { context?.dataStore?.edit { it[Keys.HIDE_DEVICE_ID] = hide } }
    suspend fun setCaptionTemplate(template: String) { context?.dataStore?.edit { it[Keys.CAPTION_TEMPLATE] = template } }
    suspend fun setCustomBotApiServerUrl(url: String) { context?.dataStore?.edit { it[Keys.CUSTOM_BOT_API_SERVER_URL] = url } }
    suspend fun setEnableSmartTagging(enabled: Boolean) { context?.dataStore?.edit { it[Keys.ENABLE_SMART_TAGGING] = enabled } }
    suspend fun setGlobalEncryptionEnabled(enabled: Boolean) { context?.dataStore?.edit { it[Keys.GLOBAL_ENCRYPTION_ENABLED] = enabled } }
    suspend fun setBackupTopicId(topicId: Long) { context?.dataStore?.edit { it[Keys.BACKUP_TOPIC_ID] = topicId } }
    suspend fun setThemeMode(mode: String) { context?.dataStore?.edit { it[Keys.THEME_MODE] = mode } }
    suspend fun setOnboardingCompleted(completed: Boolean) { context?.dataStore?.edit { it[Keys.ONBOARDING_COMPLETED] = completed } }

    // Proxy setters
    suspend fun setProxySettings(enabled: Boolean, host: String, port: Int, type: String) {
        context?.dataStore?.edit {
            it[Keys.PROXY_ENABLED] = enabled
            it[Keys.PROXY_HOST] = host
            it[Keys.PROXY_PORT] = port
            it[Keys.PROXY_TYPE] = type
        }
    }

    // Dual-Engine & MTProto setters
    suspend fun setActiveConnectionMode(mode: String) { context?.dataStore?.edit { it[Keys.ACTIVE_CONNECTION_MODE] = mode } }
    suspend fun setTelegramApiCredentials(apiId: Int, apiHash: String) {
        context?.dataStore?.edit {
            it[Keys.TELEGRAM_API_ID] = apiId
            it[Keys.TELEGRAM_API_HASH] = apiHash
        }
    }
    suspend fun setMtprotoTargetChat(chatId: Long, title: String) {
        context?.dataStore?.edit {
            it[Keys.MTPROTO_TARGET_CHAT_ID] = chatId
            it[Keys.MTPROTO_TARGET_TITLE] = title
        }
    }
    suspend fun setMtprotoTargetType(type: String) {
        context?.dataStore?.edit {
            it[Keys.MTPROTO_TARGET_TYPE] = type
        }
    }
    suspend fun setUploadPreviewsEnabled(enabled: Boolean) {
        context?.dataStore?.edit {
            it[Keys.UPLOAD_PREVIEWS_ENABLED] = enabled
        }
    }
    suspend fun setPreviewResolution(resolution: String) {
        context?.dataStore?.edit {
            it[Keys.PREVIEW_RESOLUTION] = resolution
        }
    }
    suspend fun setMediaUploadMode(mode: String) {
        context?.dataStore?.edit {
            it[Keys.MEDIA_UPLOAD_MODE] = mode
        }
    }
    suspend fun setBackupScheduleMode(mode: String) {
        context?.dataStore?.edit {
            it[Keys.BACKUP_SCHEDULE_MODE] = mode
            it[Keys.AUTO_UPLOAD_NEW_MEDIA] = (mode == "AS_SOON_AS_DETECTED")
        }
    }
    suspend fun setScheduledBackupTime(hour: Int, minute: Int) {
        context?.dataStore?.edit {
            it[Keys.SCHEDULED_BACKUP_HOUR] = hour
            it[Keys.SCHEDULED_BACKUP_MINUTE] = minute
        }
    }
    suspend fun setMaxUploadFileSizeMb(limitMb: Long) {
        context?.dataStore?.edit {
            it[Keys.MAX_UPLOAD_FILE_SIZE_MB] = limitMb.coerceAtLeast(0L)
        }
    }
    suspend fun setExcludedScanFolders(folders: Set<String>) {
        context?.dataStore?.edit {
            it[Keys.EXCLUDED_SCAN_FOLDERS] = folders
        }
    }
    suspend fun addExcludedScanFolder(folder: String) {
        val clean = folder.trim()
        if (clean.isBlank()) return
        context?.dataStore?.edit {
            val current = it[Keys.EXCLUDED_SCAN_FOLDERS] ?: emptySet()
            it[Keys.EXCLUDED_SCAN_FOLDERS] = current + clean
        }
    }
    suspend fun removeExcludedScanFolder(folder: String) {
        val clean = folder.trim()
        if (clean.isBlank()) return
        context?.dataStore?.edit {
            val current = it[Keys.EXCLUDED_SCAN_FOLDERS] ?: emptySet()
            it[Keys.EXCLUDED_SCAN_FOLDERS] = current - clean
        }
    }

    suspend fun restoreAllPreferences(prefs: UserPreferences) {
        context?.dataStore?.edit {
            it[Keys.SUPERGROUP_CHAT_ID] = prefs.supergroupChatId
            it[Keys.DRY_RUN_MODE] = prefs.dryRunMode
            it[Keys.AUTO_UPLOAD_NEW_MEDIA] = prefs.autoUploadNewMedia
            it[Keys.REQUIRE_WIFI] = prefs.requireWifi
            it[Keys.REQUIRE_CHARGING] = prefs.requireCharging
            it[Keys.HIDE_RELATIVE_PATH] = prefs.hideRelativePath
            it[Keys.HIDE_DEVICE_ID] = prefs.hideDeviceId
            it[Keys.CAPTION_TEMPLATE] = prefs.captionTemplate
            it[Keys.CUSTOM_BOT_API_SERVER_URL] = prefs.customBotApiServerUrl
            it[Keys.ENABLE_SMART_TAGGING] = prefs.enableSmartTagging
            it[Keys.GLOBAL_ENCRYPTION_ENABLED] = prefs.globalEncryptionEnabled
            it[Keys.BACKUP_TOPIC_ID] = prefs.backupTopicId
            it[Keys.THEME_MODE] = prefs.themeMode
            it[Keys.ONBOARDING_COMPLETED] = prefs.onboardingCompleted
            it[Keys.PROXY_ENABLED] = prefs.proxyEnabled
            it[Keys.PROXY_HOST] = prefs.proxyHost
            it[Keys.PROXY_PORT] = prefs.proxyPort
            it[Keys.PROXY_TYPE] = prefs.proxyType
            it[Keys.ACTIVE_CONNECTION_MODE] = prefs.activeConnectionMode
            it[Keys.TELEGRAM_API_ID] = prefs.telegramApiId
            it[Keys.TELEGRAM_API_HASH] = prefs.telegramApiHash
            it[Keys.MTPROTO_TARGET_CHAT_ID] = prefs.mtprotoTargetChatId
            it[Keys.MTPROTO_TARGET_TITLE] = prefs.mtprotoTargetTitle
            it[Keys.MTPROTO_TARGET_TYPE] = prefs.mtprotoTargetType
            it[Keys.UPLOAD_PREVIEWS_ENABLED] = prefs.uploadPreviewsEnabled
            it[Keys.PREVIEW_RESOLUTION] = prefs.previewResolution
            it[Keys.MEDIA_UPLOAD_MODE] = prefs.mediaUploadMode
            it[Keys.BACKUP_SCHEDULE_MODE] = prefs.backupScheduleMode
            it[Keys.SCHEDULED_BACKUP_HOUR] = prefs.scheduledBackupHour
            it[Keys.SCHEDULED_BACKUP_MINUTE] = prefs.scheduledBackupMinute
            it[Keys.MAX_UPLOAD_FILE_SIZE_MB] = prefs.maxUploadFileSizeMb
            it[Keys.EXCLUDED_SCAN_FOLDERS] = prefs.excludedScanFolders
        }
    }
}
