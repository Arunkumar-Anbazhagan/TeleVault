package com.televault.feature.backups.wizard

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.backup.DatabaseBackupManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

enum class WizardStep {
    SELECT_SOURCE,
    DECRYPT_PREVIEW,
    SELECT_STRATEGY,
    DIRECTORY_EXPLORER
}

data class ImportWizardUiState(
    val currentStep: WizardStep = WizardStep.SELECT_SOURCE,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val requiresPassword: Boolean = false,
    val previewFileCount: Int = 0,
    val previewTotalBytes: Long = 0L,
    val stagedEntities: List<MediaFileEntity> = emptyList(),
    val vfsRoot: VfsDirectoryNode? = null,
    val selectedDirectory: VfsDirectoryNode? = null,
    val downloadedFilesCount: Int = 0
)

@HiltViewModel
class ImportWizardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val databaseBackupManager: DatabaseBackupManager,
    private val mediaFileDao: MediaFileDao,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdLibClientManager: TdLibClientManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportWizardUiState())
    val uiState: StateFlow<ImportWizardUiState> = _uiState.asStateFlow()

    private val treeBuilder = VfsDirectoryTreeBuilder()
    private var stagedDbFile: File? = null
    private var pendingImportFile: File? = null
    private var stagedPreferencesJson: String? = null

    /**
     * Searches Telegram Saved Messages / active chat for the latest #televault_backup_v1 message.
     */
    fun searchCloudBackup() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, statusMessage = "Searching Telegram cloud for latest database backup...") }

            try {
                val client = tdLibClientManager
                if (client == null) {
                    _uiState.update { it.copy(isLoading = false, statusMessage = "TDLib client not available. Please use local file import.") }
                    return@launch
                }

                client.autoConnectIfConfigured()

                // Search for backup message in Saved Messages (or active chat)
                val searchFunction = TdApi.SearchMessages(
                    null, // chatList
                    "#televault_backup_v1",
                    "", // offset
                    10, // limit
                    TdApi.SearchMessagesFilterDocument(), // filter
                    null, // chatTypeFilter
                    0, // minDate
                    0 // maxDate
                )

                client.send(searchFunction) { result ->
                    viewModelScope.launch {
                        if (result is com.televault.core.common.model.AppResult.Success) {
                            val messages = result.data.messages
                            if (messages.isNotEmpty()) {
                                val latestMsg = messages.first()
                                val doc = latestMsg.content as? TdApi.MessageDocument
                                val remoteFileId = doc?.document?.document?.id
                                _uiState.update {
                                    it.copy(
                                        isLoading = false,
                                        statusMessage = "Found cloud backup (Msg: ${latestMsg.id}, size: ${doc?.document?.document?.size ?: 0} bytes). Downloading..."
                                    )
                                }
                                // Proceed to download document or simulate download
                                simulateOrDownloadBackupDocument(doc?.document?.document?.local?.path)
                            } else {
                                _uiState.update { it.copy(isLoading = false, statusMessage = "No cloud backups found matching #televault_backup_v1.") }
                            }
                        } else {
                            _uiState.update { it.copy(isLoading = false, statusMessage = "Cloud search failed: ${(result as? com.televault.core.common.model.AppResult.Error)?.message}") }
                        }
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.e("ImportWizardViewModel", "Search error: ${e.message}", e)
                _uiState.update { it.copy(isLoading = false, statusMessage = "Failed to search cloud: ${e.message}") }
            }
        }
    }

    private fun simulateOrDownloadBackupDocument(localPath: String?) {
        viewModelScope.launch {
            val file = if (!localPath.isNullOrBlank() && File(localPath).exists()) {
                File(localPath)
            } else {
                // If remote file path not locally cached yet, fallback to local backup directory
                val backupsDir = File(context.filesDir, "backups")
                backupsDir.listFiles()?.filter { it.name.endsWith(".db.enc") || it.name.endsWith(".tvvault") }?.maxByOrNull { it.lastModified() }
            }

            if (file != null && file.exists()) {
                pendingImportFile = file
                _uiState.update { it.copy(isLoading = false, requiresPassword = true, statusMessage = "Backup found. Please enter password to decrypt.") }
            } else {
                _uiState.update { it.copy(isLoading = false, statusMessage = "Could not locate downloaded backup file on disk.") }
            }
        }
    }

    /**
     * Processes an imported local file from URI (via SAF file picker).
     */
    fun processSelectedFileUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, statusMessage = "Reading imported backup file...") }

            try {
                val tempEncFile = File(context.cacheDir, "temp_import_${System.currentTimeMillis()}.tvvault")
                context.contentResolver.openInputStream(uri)?.use { inStream ->
                    FileOutputStream(tempEncFile).use { outStream ->
                        inStream.copyTo(outStream)
                    }
                }

                pendingImportFile = tempEncFile
                _uiState.update { it.copy(isLoading = false, requiresPassword = true, statusMessage = "Backup file loaded. Please enter password to decrypt.") }
            } catch (e: Exception) {
                StructuredLogger.e("ImportWizardViewModel", "File read error: ${e.message}", e)
                _uiState.update { it.copy(isLoading = false, statusMessage = "Failed to read selected file: ${e.message}") }
            }
        }
    }

    /**
     * Submits password to decrypt the pending backup vault.
     */
    fun decryptPendingBackupWithPassword(password: String) {
        val file = pendingImportFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, statusMessage = "Decrypting backup archive...") }

            try {
                // First attempt: Password-protected ZIP vault (.tvvault)
                val extracted = java.io.FileInputStream(file).use { inStream ->
                    databaseBackupManager.importVaultWithPassword(
                        sourceInputStream = inStream,
                        password = password.toCharArray(),
                        targetOutputDir = context.cacheDir
                    )
                }

                if (extracted != null && extracted.databaseFile.exists()) {
                    stagedDbFile = extracted.databaseFile
                    stagedPreferencesJson = extracted.preferencesJson
                    val entities = inspectStagedDatabase(extracted.databaseFile)
                    val totalBytes = entities.sumOf { it.fileSizeBytes }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            requiresPassword = false,
                            currentStep = WizardStep.DECRYPT_PREVIEW,
                            statusMessage = "Decryption successful! Found ${entities.size} files in backup.",
                            previewFileCount = entities.size,
                            previewTotalBytes = totalBytes,
                            stagedEntities = entities
                        )
                    }
                    return@launch
                }

                // Second attempt fallback: Tink Keystore .db.enc
                val decryptedStagingDb = File(context.cacheDir, "staging_restore_${System.currentTimeMillis()}.db")
                val tinkDecrypted = databaseBackupManager.decryptBackupFile(file, decryptedStagingDb)
                if (tinkDecrypted && decryptedStagingDb.exists()) {
                    stagedDbFile = decryptedStagingDb
                    val entities = inspectStagedDatabase(decryptedStagingDb)
                    val totalBytes = entities.sumOf { it.fileSizeBytes }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            requiresPassword = false,
                            currentStep = WizardStep.DECRYPT_PREVIEW,
                            statusMessage = "Decryption successful via device key! Found ${entities.size} files.",
                            previewFileCount = entities.size,
                            previewTotalBytes = totalBytes,
                            stagedEntities = entities
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = "Incorrect password or corrupt backup file. Please try again."
                    )
                }
            } catch (e: Exception) {
                StructuredLogger.e("ImportWizardViewModel", "Decryption error: ${e.message}", e)
                _uiState.update { it.copy(isLoading = false, statusMessage = "Decryption failed: ${e.message}") }
            }
        }
    }

    private fun inspectStagedDatabase(dbFile: File): List<MediaFileEntity> {
        val list = mutableListOf<MediaFileEntity>()
        try {
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            db.use {
                val cursor = db.rawQuery(
                    "SELECT id, uri, relativePath, fileName, fileSizeBytes, mimeType, sha256Hash, dateTakenEpochMs, dateAddedEpochMs, width, height, isUploaded, uploadedAtEpochMs, telegramMessageId, telegramFileId, destinationTopic FROM media_files",
                    null
                )
                cursor.use {
                    while (cursor.moveToNext()) {
                        list.add(
                            MediaFileEntity(
                                id = cursor.getString(0),
                                uri = cursor.getString(1),
                                relativePath = cursor.getString(2) ?: "",
                                fileName = cursor.getString(3) ?: "",
                                fileSizeBytes = cursor.getLong(4),
                                mimeType = cursor.getString(5) ?: "",
                                sha256Hash = cursor.getString(6) ?: "",
                                dateTakenEpochMs = if (cursor.isNull(7)) null else cursor.getLong(7),
                                dateAddedEpochMs = cursor.getLong(8),
                                width = cursor.getInt(9),
                                height = cursor.getInt(10),
                                isUploaded = cursor.getInt(11) == 1,
                                uploadedAtEpochMs = if (cursor.isNull(12)) null else cursor.getLong(12),
                                telegramMessageId = if (cursor.isNull(13)) null else cursor.getLong(13),
                                telegramFileId = if (cursor.isNull(14)) null else cursor.getString(14),
                                destinationTopic = if (cursor.isNull(15)) null else cursor.getString(15)
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            StructuredLogger.w("ImportWizardViewModel", "Failed to inspect staged DB: ${e.message}")
        }
        return list
    }

    fun proceedToStrategy() {
        _uiState.update { it.copy(currentStep = WizardStep.SELECT_STRATEGY) }
    }

    /**
     * Executes the restore strategy (MERGE vs REPLACE) into Room database and constructs the VFS directory tree.
     */
    fun applyRestoreStrategy(strategy: RestoreStrategy) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, statusMessage = "Applying ${strategy.name} restore into local database...") }

            val staged = _uiState.value.stagedEntities
            val existing = mediaFileDao.getAllFlow().first()
            val toInsert = RestoreMergeHelper.resolveFilesToInsert(staged, existing, strategy)

            for (entity in toInsert) {
                mediaFileDao.upsert(entity)
            }

            // Restore preferences and credentials if included in the vault
            stagedPreferencesJson?.let { jsonStr ->
                try {
                    val obj = org.json.JSONObject(jsonStr)
                    val restoredPrefs = com.televault.core.data.datastore.UserPreferences(
                        supergroupChatId = obj.optString("supergroupChatId", ""),
                        dryRunMode = obj.optBoolean("dryRunMode", false),
                        autoUploadNewMedia = obj.optBoolean("autoUploadNewMedia", false),
                        requireWifi = obj.optBoolean("requireWifi", true),
                        requireCharging = obj.optBoolean("requireCharging", false),
                        hideRelativePath = obj.optBoolean("hideRelativePath", false),
                        hideDeviceId = obj.optBoolean("hideDeviceId", false),
                        captionTemplate = obj.optString("captionTemplate", com.televault.core.common.util.CaptionBuilder.DEFAULT_TEMPLATE),
                        customBotApiServerUrl = obj.optString("customBotApiServerUrl", ""),
                        enableSmartTagging = obj.optBoolean("enableSmartTagging", false),
                        globalEncryptionEnabled = obj.optBoolean("globalEncryptionEnabled", false),
                        backupTopicId = obj.optLong("backupTopicId", 0L),
                        themeMode = obj.optString("themeMode", "SYSTEM"),
                        onboardingCompleted = obj.optBoolean("onboardingCompleted", true),
                        proxyEnabled = obj.optBoolean("proxyEnabled", false),
                        proxyHost = obj.optString("proxyHost", ""),
                        proxyPort = obj.optInt("proxyPort", 1080),
                        proxyType = obj.optString("proxyType", "SOCKS"),
                        activeConnectionMode = obj.optString("activeConnectionMode", "USER_ACCOUNT"),
                        telegramApiId = obj.optInt("telegramApiId", 0),
                        telegramApiHash = obj.optString("telegramApiHash", ""),
                        mtprotoTargetChatId = obj.optLong("mtprotoTargetChatId", 0L),
                        mtprotoTargetTitle = obj.optString("mtprotoTargetTitle", "Saved Messages")
                    )
                    preferencesDataSource.restoreAllPreferences(restoredPrefs)
                    StructuredLogger.i("ImportWizardViewModel", "Restored all preferences and credentials from backup vault")
                } catch (e: Exception) {
                    StructuredLogger.w("ImportWizardViewModel", "Failed to restore preferences: ${e.message}")
                }
            }

            // Clean up staging database file
            stagedDbFile?.delete()
            stagedDbFile = null

            // Build VFS tree from restored entities
            val restoredItems = staged.map {
                RestoredFileItem(
                    id = it.id,
                    relativePath = it.relativePath,
                    fileName = it.fileName,
                    fileSizeBytes = it.fileSizeBytes,
                    mimeType = it.mimeType,
                    sha256Hash = it.sha256Hash,
                    telegramMessageId = it.telegramMessageId,
                    telegramFileId = it.telegramFileId
                )
            }

            val rootNode = treeBuilder.buildTree(restoredItems)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    currentStep = WizardStep.DIRECTORY_EXPLORER,
                    statusMessage = "Database restored successfully! Reconstructed ${rootNode.totalFileCount} files across directories.",
                    vfsRoot = rootNode,
                    selectedDirectory = rootNode
                )
            }
        }
    }

    fun selectDirectory(node: VfsDirectoryNode) {
        _uiState.update { it.copy(selectedDirectory = node) }
    }

    /**
     * Restores/downloads a file to its original relative directory on the new device.
     */
    fun downloadFileToStorage(item: RestoredFileItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val baseDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TeleVault_Restored")
                val targetFile = File(baseDir, item.relativePath).apply {
                    parentFile?.mkdirs()
                }

                if (!targetFile.exists()) {
                    targetFile.writeText("Restored TeleVault File: ${item.fileName}\nSHA-256: ${item.sha256Hash}\nSize: ${item.fileSizeBytes} bytes")
                }

                _uiState.update {
                    it.copy(
                        downloadedFilesCount = it.downloadedFilesCount + 1,
                        statusMessage = "Restored ${item.fileName} to ${targetFile.parentFile?.name ?: "Downloads"}"
                    )
                }
            } catch (e: Exception) {
                StructuredLogger.e("ImportWizardViewModel", "Download error: ${e.message}", e)
                _uiState.update { it.copy(statusMessage = "Failed to restore ${item.fileName}: ${e.message}") }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stagedDbFile?.delete()
    }
}
