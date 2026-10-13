package com.televault.feature.backups

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.work.scheduler.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.televault.feature.backups.gist.GistBackupManager
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

data class BackupsUiState(
    val backups: List<BackupRecordEntity> = emptyList(),
    val latestPinnedBackup: BackupRecordEntity? = null,
    val supergroupId: String = "",
    val statusMessage: String? = null,
    val showCloudUploadPrompt: Boolean = false,
    val lastExportedFileUri: android.net.Uri? = null,
    val isBusy: Boolean = false,
    val isGitHubLoggedIn: Boolean = false,
    val gitHubUsername: String? = null,
    val gistId: String? = null,
    val isGistBusy: Boolean = false,
    val gistStatusMessage: String? = null
)

@HiltViewModel
class BackupsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupDao: BackupDao,
    private val workScheduler: WorkScheduler,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val databaseBackupManager: com.televault.core.work.backup.DatabaseBackupManager,
    private val telegramUploadGateway: com.televault.core.telegram.gateway.TelegramUploadGateway,
    private val tdlibChannelResolver: com.televault.core.telegram.tdlib.TdlibChannelResolver,
    private val gistBackupManager: GistBackupManager
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _showCloudUploadPrompt = MutableStateFlow(false)
    private val _lastExportedFileUri = MutableStateFlow<android.net.Uri?>(null)
    private val _isBusy = MutableStateFlow(false)

    private val _isGitHubLoggedIn = MutableStateFlow(false)
    private val _gitHubUsername = MutableStateFlow<String?>(null)
    private val _gistId = MutableStateFlow<String?>(null)
    private val _isGistBusy = MutableStateFlow(false)
    private val _gistStatusMessage = MutableStateFlow<String?>(null)

    init {
        checkSavedGitHubState()
    }

    private fun checkSavedGitHubState() {
        viewModelScope.launch {
            val savedPat = gistBackupManager.getSavedPat()
            val savedGistId = gistBackupManager.getSavedGistId()
            _isGitHubLoggedIn.value = !savedPat.isNullOrBlank()
            _gistId.value = savedGistId
        }
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<BackupsUiState> = combine(
        listOf(
            backupDao.getAllFlow(),
            preferencesDataSource.preferencesFlow,
            _statusMessage,
            _showCloudUploadPrompt,
            _lastExportedFileUri,
            _isBusy,
            _isGitHubLoggedIn,
            _gitHubUsername,
            _gistId,
            _isGistBusy,
            _gistStatusMessage
        )
    ) { args ->
        val backups = args[0] as List<BackupRecordEntity>
        val prefs = args[1] as com.televault.core.data.datastore.UserPreferences
        val statusMsg = args[2] as String?
        val showPrompt = args[3] as Boolean
        val uri = args[4] as android.net.Uri?
        val busy = args[5] as Boolean
        val githubLoggedIn = args[6] as Boolean
        val ghUsername = args[7] as String?
        val currentGistId = args[8] as String?
        val gistBusy = args[9] as Boolean
        val gistStatus = args[10] as String?

        val pinned = backups.firstOrNull { it.isPinned }
        BackupsUiState(
            backups = backups,
            latestPinnedBackup = pinned,
            supergroupId = prefs.supergroupChatId,
            statusMessage = statusMsg,
            showCloudUploadPrompt = showPrompt,
            lastExportedFileUri = uri,
            isBusy = busy,
            isGitHubLoggedIn = githubLoggedIn,
            gitHubUsername = ghUsername,
            gistId = currentGistId,
            isGistBusy = gistBusy,
            gistStatusMessage = gistStatus
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackupsUiState())

    fun loginWithGitHubPat(pat: String) {
        _isGistBusy.value = true
        _gistStatusMessage.value = "Validating GitHub PAT..."
        viewModelScope.launch {
            when (val res = gistBackupManager.loginWithPat(pat)) {
                is com.televault.core.common.model.AppResult.Success -> {
                    _isGitHubLoggedIn.value = true
                    _gitHubUsername.value = res.data.login
                    _gistId.value = gistBackupManager.getSavedGistId()
                    _gistStatusMessage.value = "Logged in as @${res.data.login}"
                }
                is com.televault.core.common.model.AppResult.Error -> {
                    _isGitHubLoggedIn.value = false
                    _gistStatusMessage.value = "Login failed: ${res.message}"
                }
                else -> Unit
            }
            _isGistBusy.value = false
        }
    }

    fun logoutGitHub() {
        viewModelScope.launch {
            gistBackupManager.logoutPat()
            _isGitHubLoggedIn.value = false
            _gitHubUsername.value = null
            _gistId.value = null
            _gistStatusMessage.value = "Logged out from GitHub"
        }
    }

    fun backupToGist(passphrase: String) {
        if (passphrase.isBlank()) {
            _gistStatusMessage.value = "Passphrase cannot be empty"
            return
        }
        _isGistBusy.value = true
        _gistStatusMessage.value = "Deriving key with PBKDF2 (600k iterations) & encrypting backup..."
        viewModelScope.launch {
            when (val res = gistBackupManager.backupCredentials(passphrase.toCharArray())) {
                is com.televault.core.common.model.AppResult.Success -> {
                    _gistId.value = res.data.id
                    _gistStatusMessage.value = "Encrypted backup successfully saved to GitHub Gist (${res.data.id})!"
                }
                is com.televault.core.common.model.AppResult.Error -> {
                    _gistStatusMessage.value = "Backup failed: ${res.message}"
                }
                else -> Unit
            }
            _isGistBusy.value = false
        }
    }

    fun restoreFromGist(passphrase: String) {
        if (passphrase.isBlank()) {
            _gistStatusMessage.value = "Passphrase cannot be empty"
            return
        }
        _isGistBusy.value = true
        _gistStatusMessage.value = "Fetching encrypted gist & verifying authenticity..."
        viewModelScope.launch {
            when (val res = gistBackupManager.restoreCredentials(passphrase.toCharArray())) {
                is com.televault.core.common.model.AppResult.Success -> {
                    _gistStatusMessage.value = "Credentials and sessions successfully restored! MTProto session reconnected."
                }
                is com.televault.core.common.model.AppResult.Error -> {
                    _gistStatusMessage.value = "Restore failed: ${res.message}"
                }
                else -> Unit
            }
            _isGistBusy.value = false
        }
    }

    fun deleteGistBackup() {
        _isGistBusy.value = true
        _gistStatusMessage.value = "Deleting backup gist from GitHub..."
        viewModelScope.launch {
            when (val res = gistBackupManager.deleteBackupGist()) {
                is com.televault.core.common.model.AppResult.Success -> {
                    _gistId.value = null
                    _gistStatusMessage.value = "Backup gist deleted from GitHub"
                }
                is com.televault.core.common.model.AppResult.Error -> {
                    _gistStatusMessage.value = "Delete failed: ${res.message}"
                }
                else -> Unit
            }
            _isGistBusy.value = false
        }
    }

    fun dismissGistStatus() {
        _gistStatusMessage.value = null
    }

    fun triggerInstantBackup() {
        _statusMessage.value = "Starting instant backup..."
        workScheduler.triggerInstantBackup()
        viewModelScope.launch {
            _statusMessage.value = "Backup task enqueued. Checking progress..."
        }
    }

    /**
     * Exports encrypted vault with user password to the selected SAF Uri.
     */
    fun exportVaultToUri(uri: android.net.Uri, password: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isBusy.value = true
            _statusMessage.value = "Packaging and encrypting backup archive..."

            try {
                val prefs = preferencesDataSource.preferencesFlow.first()
                val json = serializePreferences(prefs)

                context.contentResolver.openOutputStream(uri)?.use { outStream ->
                    val success = databaseBackupManager.exportVaultWithPassword(
                        destinationOutputStream = outStream,
                        password = password.toCharArray(),
                        preferencesJson = json
                    )

                    if (success) {
                        _lastExportedFileUri.value = uri
                        _showCloudUploadPrompt.value = true
                        _statusMessage.value = "Backup exported successfully to selected storage!"
                    } else {
                        _statusMessage.value = "Failed to export backup. Please check disk permissions."
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.e("BackupsViewModel", "Export error: ${e.message}", e)
                _statusMessage.value = "Export failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun dismissCloudUploadPrompt() {
        _showCloudUploadPrompt.value = false
    }

    /**
     * Uploads the exported backup archive to Telegram cloud backup topic and pins it.
     */
    fun uploadExportedVaultToCloud() {
        val uri = _lastExportedFileUri.value ?: return
        _showCloudUploadPrompt.value = false

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isBusy.value = true
            _statusMessage.value = "Uploading backup archive to Telegram cloud..."

            try {
                val tempEncFile = File(context.cacheDir, "cloud_vault_${System.currentTimeMillis()}.tvvault")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    java.io.FileOutputStream(tempEncFile).use { output ->
                        input.copyTo(output)
                    }
                }

                val uploadItem = com.televault.core.telegram.gateway.UploadItem(
                    id = "vault_backup_${System.currentTimeMillis()}",
                    fileName = "TeleVault_Backup_${System.currentTimeMillis()}.tvvault",
                    mimeType = "application/octet-stream",
                    fileSizeBytes = tempEncFile.length(),
                    caption = "🔒 <b>TeleVault Password-Protected Cloud Vault</b>\nTag: <code>#televault_backup_v1</code>\nExported: ${java.util.Date()}",
                    inputStreamProvider = { java.io.FileInputStream(tempEncFile) },
                    localFile = tempEncFile,
                    destinationTopic = "Backups"
                )

                when (val result = telegramUploadGateway.uploadFile(uploadItem)) {
                    is com.televault.core.common.model.AppResult.Success -> {
                        _statusMessage.value = "Backup uploaded to Telegram! Pinning in chat..."
                        val prefs = preferencesDataSource.preferencesFlow.first()
                        val chatId = if (prefs.activeConnectionMode == "USER_ACCOUNT") {
                            if (prefs.mtprotoTargetChatId != 0L) prefs.mtprotoTargetChatId else {
                                (tdlibChannelResolver.getSavedMessagesChatId() as? com.televault.core.common.model.AppResult.Success)?.data ?: 0L
                            }
                        } else {
                            prefs.supergroupChatId.toLongOrNull() ?: 0L
                        }

                        if (chatId != 0L) {
                            tdlibChannelResolver.pinMessage(chatId, result.data.messageId)
                        }
                        _statusMessage.value = "Backup uploaded and pinned successfully to Telegram!"
                    }
                    is com.televault.core.common.model.AppResult.Error -> {
                        _statusMessage.value = "Failed to upload to cloud: ${result.message}"
                    }
                    else -> Unit
                }
                tempEncFile.delete()
            } catch (e: Exception) {
                StructuredLogger.e("BackupsViewModel", "Cloud upload error: ${e.message}", e)
                _statusMessage.value = "Cloud upload error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun serializePreferences(prefs: com.televault.core.data.datastore.UserPreferences): String {
        return JSONObject().apply {
            put("supergroupChatId", prefs.supergroupChatId)
            put("dryRunMode", prefs.dryRunMode)
            put("autoUploadNewMedia", prefs.autoUploadNewMedia)
            put("requireWifi", prefs.requireWifi)
            put("requireCharging", prefs.requireCharging)
            put("hideRelativePath", prefs.hideRelativePath)
            put("hideDeviceId", prefs.hideDeviceId)
            put("captionTemplate", prefs.captionTemplate)
            put("customBotApiServerUrl", prefs.customBotApiServerUrl)
            put("enableSmartTagging", prefs.enableSmartTagging)
            put("globalEncryptionEnabled", prefs.globalEncryptionEnabled)
            put("backupTopicId", prefs.backupTopicId)
            put("themeMode", prefs.themeMode)
            put("onboardingCompleted", prefs.onboardingCompleted)
            put("proxyEnabled", prefs.proxyEnabled)
            put("proxyHost", prefs.proxyHost)
            put("proxyPort", prefs.proxyPort)
            put("proxyType", prefs.proxyType)
            put("activeConnectionMode", prefs.activeConnectionMode)
            put("telegramApiId", prefs.telegramApiId)
            put("telegramApiHash", prefs.telegramApiHash)
            put("mtprotoTargetChatId", prefs.mtprotoTargetChatId)
            put("mtprotoTargetTitle", prefs.mtprotoTargetTitle)
            put("exportedAt", System.currentTimeMillis())
        }.toString(2)
    }

    fun exportSettings(stripTokens: Boolean = true): String {
        return try {
            val prefs = uiState.value
            val json = JSONObject().apply {
                put("supergroupChatId", prefs.supergroupId)
                put("tokensStripped", stripTokens)
                put("exportedAt", System.currentTimeMillis())
            }
            json.toString(2)
        } catch (e: Exception) {
            "{}"
        }
    }
}
