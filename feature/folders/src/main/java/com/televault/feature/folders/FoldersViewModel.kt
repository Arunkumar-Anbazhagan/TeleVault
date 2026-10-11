package com.televault.feature.folders

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.classifier.ClassificationResult
import com.televault.core.classifier.RuleClassifier
import com.televault.core.common.model.DestinationType
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.media.scanner.MediaScanner
import com.televault.core.work.engine.MultiBotUploadEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FoldersUiState(
    val folders: List<FolderEntity> = emptyList(),
    val rules: List<RuleEntity> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgressText: String = "",
    val testFilePath: String = "DCIM/Screenshots/Screenshot_20261012_test.png",
    val testResult: ClassificationResult? = null
)

@HiltViewModel
class FoldersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    private val ruleDao: RuleDao,
    private val mediaFileDao: MediaFileDao,
    private val queueDao: QueueDao,
    private val mediaScanner: MediaScanner,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val uploadEngine: MultiBotUploadEngine
) : ViewModel() {

    private val _testFilePath = MutableStateFlow("DCIM/Screenshots/Screenshot_20261012_test.png")
    private val _isScanning = MutableStateFlow(false)
    private val _scanProgressText = MutableStateFlow("")

    val uiState: StateFlow<FoldersUiState> = combine(
        folderDao.getAllFlow(),
        ruleDao.getAllFlow(),
        _testFilePath,
        _isScanning,
        _scanProgressText
    ) { folders, rules, testPath, isScanning, scanProgress ->
        val effectiveRules = if (rules.isEmpty()) RuleClassifier.DEFAULT_SEED_RULES else rules
        val dummyFile = MediaFileEntity(
            id = "test",
            uri = "content://test",
            relativePath = testPath,
            fileName = testPath.substringAfterLast('/'),
            fileSizeBytes = 2048576,
            mimeType = if (testPath.endsWith(".mp4", ignoreCase = true)) "video/mp4" else "image/png",
            sha256Hash = "testhash",
            dateTakenEpochMs = System.currentTimeMillis(),
            dateAddedEpochMs = System.currentTimeMillis(),
            width = 1080,
            height = 1920
        )
        val testResult = RuleClassifier.classify(dummyFile, effectiveRules)

        FoldersUiState(
            folders = folders,
            rules = effectiveRules,
            isScanning = isScanning,
            scanProgressText = scanProgress,
            testFilePath = testPath,
            testResult = testResult
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FoldersUiState())

    init {
        // Seed initial rules if empty
        viewModelScope.launch {
            if (ruleDao.getCount() == 0) {
                ruleDao.insertAll(RuleClassifier.DEFAULT_SEED_RULES)
                StructuredLogger.i("FoldersViewModel", "Seeded default classification rules")
            }
        }
    }

    fun onTestPathChanged(path: String) {
        _testFilePath.value = path
    }

    fun addSafFolder(treeUri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (e: Exception) {
            StructuredLogger.w("FoldersViewModel", "Could not take persistable permission: ${e.message}")
        }

        viewModelScope.launch {
            val displayName = treeUri.lastPathSegment?.substringAfterLast(':') ?: "Custom Folder"
            folderDao.insert(
                FolderEntity(
                    treeUri = treeUri.toString(),
                    displayName = displayName,
                    isRecursive = true
                )
            )
            StructuredLogger.i("FoldersViewModel", "Added SAF folder: $displayName")
        }
    }

    fun removeFolder(id: Long) {
        viewModelScope.launch { folderDao.deleteById(id) }
    }

    fun addRule(
        name: String,
        pathPattern: String?,
        filenamePattern: String?,
        mimePattern: String?,
        destinationTopic: String,
        isEncrypted: Boolean,
        destinationType: DestinationType = DestinationType.TELEGRAM_TOPIC
    ) {
        viewModelScope.launch {
            val priority = (uiState.value.rules.maxOfOrNull { it.priority } ?: 0) + 10
            ruleDao.insert(
                RuleEntity(
                    priority = priority,
                    name = name,
                    pathPattern = pathPattern?.ifBlank { null },
                    filenamePattern = filenamePattern?.ifBlank { null },
                    mimeTypePattern = mimePattern?.ifBlank { null },
                    destinationTopic = destinationTopic.ifBlank { "General" },
                    destinationType = destinationType,
                    isEncrypted = isEncrypted
                )
            )
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch { ruleDao.deleteById(id) }
    }

    fun runScan() {
        if (_isScanning.value) return
        _isScanning.value = true
        _scanProgressText.value = "Scanning MediaStore and folders..."

        viewModelScope.launch {
            try {
                val newFiles = mediaScanner.scanAll { scanned, newCount ->
                    _scanProgressText.value = "Scanned $scanned files ($newCount new discovered)..."
                }

                val rules = ruleDao.getActiveRulesOrdered()
                val prefs = preferencesDataSource.preferencesFlow.first()

                // Queue new files
                for (file in newFiles) {
                    val classification = RuleClassifier.classify(file, rules)
                    queueDao.insert(
                        QueueItemEntity(
                            mediaFileId = file.id,
                            destinationTopic = classification.destinationTopic,
                            isEncrypted = classification.isEncrypted || prefs.globalEncryptionEnabled
                        )
                    )
                }
                StructuredLogger.i("FoldersViewModel", "Scan completed. Enqueued ${newFiles.size} new items.")
                if (newFiles.isNotEmpty()) {
                    uploadEngine.start()
                }
            } catch (e: Exception) {
                StructuredLogger.e("FoldersViewModel", "Scan error: ${e.message}", e)
            } finally {
                _isScanning.value = false
                _scanProgressText.value = ""
            }
        }
    }
}
