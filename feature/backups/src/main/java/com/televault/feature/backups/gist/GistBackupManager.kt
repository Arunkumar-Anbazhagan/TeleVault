package com.televault.feature.backups.gist

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.crypto.EncryptedGistEnvelope
import com.televault.core.crypto.GistEncryptionEngine
import com.televault.core.crypto.TamperedDataException
import com.televault.core.crypto.WrongPassphraseException
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.model.TeleVaultCredentialBackupPayload
import com.televault.core.data.security.SecureCredentialStorage
import com.televault.core.telegram.tdlib.TdLibClientManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class GistBackupManager @Inject constructor(
    private val apiClient: GitHubGistApiClient,
    private val encryptionEngine: GistEncryptionEngine,
    private val secureStorage: SecureCredentialStorage,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val botDao: BotDao,
    private val tdLibClientManager: TdLibClientManager
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun getSavedPat(): String? = withContext(Dispatchers.IO) {
        secureStorage.getGitHubPat()
    }

    suspend fun getSavedGistId(): String? = withContext(Dispatchers.IO) {
        secureStorage.getGistId()
    }

    /**
     * Validates a new or existing PAT against GitHub and persists it in Android Keystore storage.
     */
    suspend fun loginWithPat(pat: String): AppResult<GitHubUser> = withContext(Dispatchers.IO) {
        val cleanPat = pat.trim()
        if (cleanPat.isBlank()) {
            return@withContext AppResult.Error(IllegalArgumentException("PAT is empty"), "Please provide a GitHub Personal Access Token.")
        }
        when (val res = apiClient.validatePat(cleanPat)) {
            is AppResult.Success -> {
                secureStorage.saveGitHubPat(cleanPat)
                // Discover existing backup gist if any
                val existingGistRes = apiClient.findBackupGist(cleanPat)
                if (existingGistRes is AppResult.Success) {
                    existingGistRes.data?.let { secureStorage.saveGistId(it.id) }
                }
                res
            }
            is AppResult.Error -> res
            else -> AppResult.Error(IllegalStateException("Unknown state"), "Validation failed")
        }
    }

    suspend fun logoutPat(): Unit = withContext(Dispatchers.IO) {
        secureStorage.clearGitHubPat()
    }

    /**
     * Creates or updates the encrypted gist backup.
     */
    suspend fun backupCredentials(passphrase: CharArray): AppResult<GistSummary> = withContext(Dispatchers.IO) {
        val pat = secureStorage.getGitHubPat()
        if (pat.isNullOrBlank()) {
            return@withContext AppResult.Error(IllegalStateException("Not logged in"), "GitHub PAT is not configured. Please log in first.")
        }

        // 1. Gather current credentials & settings
        val prefs = preferencesDataSource.preferencesFlow.first()
        val bots = botDao.getAllFlow().first()

        val settingsMap = mapOf(
            "supergroupChatId" to prefs.supergroupChatId,
            "dryRunMode" to prefs.dryRunMode.toString(),
            "autoUploadNewMedia" to prefs.autoUploadNewMedia.toString(),
            "requireWifi" to prefs.requireWifi.toString(),
            "requireCharging" to prefs.requireCharging.toString(),
            "hideRelativePath" to prefs.hideRelativePath.toString(),
            "hideDeviceId" to prefs.hideDeviceId.toString(),
            "captionTemplate" to prefs.captionTemplate,
            "customBotApiServerUrl" to prefs.customBotApiServerUrl,
            "enableSmartTagging" to prefs.enableSmartTagging.toString(),
            "globalEncryptionEnabled" to prefs.globalEncryptionEnabled.toString(),
            "backupTopicId" to prefs.backupTopicId.toString(),
            "activeConnectionMode" to prefs.activeConnectionMode,
            "proxyEnabled" to prefs.proxyEnabled.toString(),
            "proxyHost" to prefs.proxyHost,
            "proxyPort" to prefs.proxyPort.toString(),
            "proxyType" to prefs.proxyType,
            "uploadPreviewsEnabled" to prefs.uploadPreviewsEnabled.toString(),
            "mediaUploadMode" to prefs.mediaUploadMode
        )

        val payload = TeleVaultCredentialBackupPayload(
            version = 1,
            timestamp = System.currentTimeMillis(),
            telegramApiId = prefs.telegramApiId,
            telegramApiHash = prefs.telegramApiHash,
            botTokens = bots.map { it.token },
            selectedSupergroupId = prefs.supergroupChatId,
            selectedChannelId = if (prefs.mtprotoTargetChatId != 0L) prefs.mtprotoTargetChatId else null,
            mtprotoTargetType = prefs.mtprotoTargetType,
            mtprotoTargetTitle = prefs.mtprotoTargetTitle,
            appSettings = settingsMap
        )

        val plaintextJson = json.encodeToString(TeleVaultCredentialBackupPayload.serializer(), payload)

        // 2. Encrypt with AES-256-GCM + PBKDF2-HMAC-SHA256 (600,000 iterations)
        val envelope = try {
            encryptionEngine.encrypt(plaintextJson, passphrase, iterations = 600_000)
        } catch (e: Exception) {
            return@withContext AppResult.Error(e, "Encryption failed: ${e.message}")
        }

        val envelopeJson = encryptionEngine.serializeEnvelope(envelope)

        // 3. Post or update gist on GitHub
        val existingGistId = secureStorage.getGistId()
        val uploadResult = if (!existingGistId.isNullOrBlank()) {
            val updateRes = apiClient.updateBackupGist(pat, existingGistId, envelopeJson)
            if (updateRes is AppResult.Error && updateRes.message.contains("404")) {
                // If gist was deleted remotely, re-create
                apiClient.createBackupGist(pat, envelopeJson)
            } else {
                updateRes
            }
        } else {
            // First check if gist exists
            val searchRes = apiClient.findBackupGist(pat)
            val foundGist = (searchRes as? AppResult.Success)?.data
            if (foundGist != null) {
                apiClient.updateBackupGist(pat, foundGist.id, envelopeJson)
            } else {
                apiClient.createBackupGist(pat, envelopeJson)
            }
        }

        if (uploadResult is AppResult.Success) {
            secureStorage.saveGistId(uploadResult.data.id)
            StructuredLogger.i("GistBackupManager", "Credentials successfully backed up to gist ${uploadResult.data.id}")
        }
        uploadResult
    }

    /**
     * Fetches, decrypts, and restores the credentials and settings from the GitHub Gist backup.
     */
    suspend fun restoreCredentials(passphrase: CharArray): AppResult<TeleVaultCredentialBackupPayload> = withContext(Dispatchers.IO) {
        val pat = secureStorage.getGitHubPat()
        if (pat.isNullOrBlank()) {
            return@withContext AppResult.Error(IllegalStateException("Not logged in"), "GitHub PAT is not configured. Please log in first.")
        }

        var gistId = secureStorage.getGistId()
        if (gistId.isNullOrBlank()) {
            // Try to discover gist
            when (val searchRes = apiClient.findBackupGist(pat)) {
                is AppResult.Success -> {
                    val foundGist = searchRes.data
                    if (foundGist == null) {
                        return@withContext AppResult.Error(NoSuchElementException("No backup found"), "No TeleVault backup gist found on your GitHub account.")
                    }
                    gistId = foundGist.id
                    secureStorage.saveGistId(gistId)
                }
                is AppResult.Error -> return@withContext AppResult.Error(searchRes.exception, searchRes.message)
                else -> Unit
            }
        }

        // 1. Fetch raw envelope from GitHub
        val gistPayload = when (val res = apiClient.getGistPayload(pat, gistId!!)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> return@withContext AppResult.Error(res.exception, res.message)
            else -> return@withContext AppResult.Error(IllegalStateException("Unknown state"), "Failed to download gist.")
        }

        // 2. Deserialize envelope
        val envelope: EncryptedGistEnvelope = try {
            encryptionEngine.deserializeEnvelope(gistPayload)
        } catch (e: Exception) {
            return@withContext AppResult.Error(e, "Corrupt gist payload: ${e.message}")
        }

        // 3. Decrypt with passphrase
        val decryptedJson = try {
            encryptionEngine.decrypt(envelope, passphrase)
        } catch (e: TamperedDataException) {
            return@withContext AppResult.Error(e, "Integrity check failed: ${e.message}")
        } catch (e: WrongPassphraseException) {
            return@withContext AppResult.Error(e, "Decryption failed: Incorrect backup passphrase.")
        } catch (e: Exception) {
            return@withContext AppResult.Error(e, "Decryption failed: ${e.message}")
        }

        // 4. Parse payload
        val payload: TeleVaultCredentialBackupPayload = try {
            json.decodeFromString(TeleVaultCredentialBackupPayload.serializer(), decryptedJson)
        } catch (e: Exception) {
            return@withContext AppResult.Error(e, "Failed to parse decrypted backup payload: ${e.message}")
        }

        // 5. Restore preferences and tokens
        try {
            if (payload.telegramApiId != 0 && payload.telegramApiHash.isNotBlank()) {
                preferencesDataSource.setTelegramApiCredentials(payload.telegramApiId, payload.telegramApiHash)
            }
            val supergroup = payload.selectedSupergroupId
            if (!supergroup.isNullOrBlank()) {
                preferencesDataSource.setSupergroupChatId(supergroup)
            }
            val channel = payload.selectedChannelId
            if (channel != null && channel != 0L) {
                preferencesDataSource.setMtprotoTargetChat(
                    chatId = channel,
                    title = payload.mtprotoTargetTitle ?: "Saved Messages"
                )
            }
            val targetType = payload.mtprotoTargetType
            if (!targetType.isNullOrBlank()) {
                preferencesDataSource.setMtprotoTargetType(targetType)
            }

            // Restore bot tokens
            for (token in payload.botTokens) {
                val existing = botDao.getByToken(token)
                if (existing == null) {
                    val botId = token.substringBefore(':').toLongOrNull() ?: System.currentTimeMillis()
                    botDao.insertOrUpdate(
                        BotEntity(
                            id = botId,
                            token = token,
                            username = "bot_$botId",
                            botName = "Restored Bot",
                            canPostMessages = true,
                            canManageTopics = true
                        )
                    )
                }
            }

            // Apply app settings
            payload.appSettings["dryRunMode"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setDryRunMode(it) }
            payload.appSettings["autoUploadNewMedia"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setAutoUploadNewMedia(it) }
            payload.appSettings["requireWifi"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setRequireWifi(it) }
            payload.appSettings["requireCharging"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setRequireCharging(it) }
            payload.appSettings["hideRelativePath"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setHideRelativePath(it) }
            payload.appSettings["hideDeviceId"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setHideDeviceId(it) }
            payload.appSettings["captionTemplate"]?.let { preferencesDataSource.setCaptionTemplate(it) }
            payload.appSettings["customBotApiServerUrl"]?.let { preferencesDataSource.setCustomBotApiServerUrl(it) }
            payload.appSettings["enableSmartTagging"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setEnableSmartTagging(it) }
            payload.appSettings["globalEncryptionEnabled"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setGlobalEncryptionEnabled(it) }
            payload.appSettings["uploadPreviewsEnabled"]?.toBooleanStrictOrNull()?.let { preferencesDataSource.setUploadPreviewsEnabled(it) }
            payload.appSettings["mediaUploadMode"]?.let { preferencesDataSource.setMediaUploadMode(it) }

            // 6. Automatically initialize and reconnect MTProto user session without re-login
            if (payload.telegramApiId != 0 && payload.telegramApiHash.isNotBlank()) {
                StructuredLogger.i("GistBackupManager", "Re-initializing TDLib session with restored credentials (API ID: ${payload.telegramApiId})")
                tdLibClientManager.initialize(payload.telegramApiId, payload.telegramApiHash)
            }

            StructuredLogger.i("GistBackupManager", "Credentials and sessions successfully restored from GitHub Gist")
            AppResult.Success(payload)
        } catch (e: Exception) {
            StructuredLogger.e("GistBackupManager", "Failed applying restored configuration: ${e.message}", e)
            AppResult.Error(e, "Error applying restored configuration: ${e.message}")
        }
    }

    /**
     * Deletes the backup gist from GitHub and clears local reference.
     */
    suspend fun deleteBackupGist(): AppResult<Unit> = withContext(Dispatchers.IO) {
        val pat = secureStorage.getGitHubPat()
        if (pat.isNullOrBlank()) {
            return@withContext AppResult.Error(IllegalStateException("Not logged in"), "Not logged in to GitHub.")
        }
        val gistId = secureStorage.getGistId()
        if (gistId.isNullOrBlank()) {
            return@withContext AppResult.Success(Unit)
        }
        val res = apiClient.deleteBackupGist(pat, gistId)
        if (res is AppResult.Success) {
            secureStorage.clearGistId()
        }
        res
    }
}
