package com.televault.feature.library

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.util.StructuredLogger
import com.televault.core.crypto.CryptoManager
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.work.backup.MediaBackupCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

data class LibraryUiState(
    val files: List<MediaFileEntity> = emptyList(),
    val selectedIndex: Int? = null,
    val selectedItem: MediaFileEntity? = null,
    val supergroupChatId: String = "",
    val decryptMessage: String? = null,
    val isScanning: Boolean = false
) {
    val uploadedFiles: List<MediaFileEntity> get() = files.filter { it.isUploaded }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaFileDao: MediaFileDao,
    private val cryptoManager: CryptoManager,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val mediaBackupCoordinator: MediaBackupCoordinator
) : ViewModel() {

    private val _selectedIndex = MutableStateFlow<Int?>(null)
    private val _decryptMessage = MutableStateFlow<String?>(null)
    private val _isScanning = MutableStateFlow(false)

    val uiState: StateFlow<LibraryUiState> = combine(
        mediaFileDao.getAllFlow(),
        preferencesDataSource.preferencesFlow,
        _selectedIndex,
        _decryptMessage,
        _isScanning
    ) { files, prefs, selectedIdx, decryptMsg, scanning ->
        val selected = if (selectedIdx != null && selectedIdx in files.indices) files[selectedIdx] else null
        LibraryUiState(
            files = files,
            selectedIndex = selectedIdx,
            selectedItem = selected,
            supergroupChatId = prefs.supergroupChatId,
            decryptMessage = decryptMsg,
            isScanning = scanning
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    fun selectItem(item: MediaFileEntity?) {
        val index = if (item != null) {
            val idx = uiState.value.files.indexOfFirst { it.id == item.id }
            if (idx >= 0) idx else null
        } else null
        _selectedIndex.value = index
        _decryptMessage.value = null
    }

    fun selectIndex(index: Int?) {
        _selectedIndex.value = index
        _decryptMessage.value = null
    }

    fun triggerScan() {
        if (_isScanning.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.value = true
            try {
                val newCount = mediaBackupCoordinator.scanAndEnqueueNewMedia(forceUpload = true)
                StructuredLogger.i("LibraryViewModel", "Manual scan completed: $newCount new media files found")
            } catch (e: Exception) {
                StructuredLogger.e("LibraryViewModel", "Manual scan failed: ${e.message}", e)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun decryptAndSave(item: MediaFileEntity) {
        viewModelScope.launch {
            _decryptMessage.value = "Decrypting..."
            try {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val outName = item.fileName.removeSuffix(".enc")
                val targetFile = File(downloadsDir, "Decrypted_$outName")

                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { encIn ->
                        FileOutputStream(targetFile).use { decOut ->
                            cryptoManager.decryptStream(encIn, decOut)
                        }
                    }
                }

                _decryptMessage.value = "Saved to Downloads: ${targetFile.name}"
                StructuredLogger.i("LibraryViewModel", "Decrypted and saved to ${targetFile.absolutePath}")
            } catch (e: Exception) {
                _decryptMessage.value = "Decryption failed: ${e.message}"
                StructuredLogger.e("LibraryViewModel", "Decryption error", e)
            }
        }
    }
}
