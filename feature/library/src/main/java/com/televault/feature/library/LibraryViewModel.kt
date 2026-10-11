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
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

data class LibraryUiState(
    val uploadedFiles: List<MediaFileEntity> = emptyList(),
    val selectedItem: MediaFileEntity? = null,
    val supergroupChatId: String = "",
    val decryptMessage: String? = null
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaFileDao: MediaFileDao,
    private val cryptoManager: CryptoManager,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : ViewModel() {

    private val _selectedItem = MutableStateFlow<MediaFileEntity?>(null)
    private val _decryptMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LibraryUiState> = combine(
        mediaFileDao.getUploadedFlow(),
        preferencesDataSource.preferencesFlow,
        _selectedItem,
        _decryptMessage
    ) { files, prefs, selected, decryptMsg ->
        LibraryUiState(
            uploadedFiles = files,
            selectedItem = selected,
            supergroupChatId = prefs.supergroupChatId,
            decryptMessage = decryptMsg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    fun selectItem(item: MediaFileEntity?) {
        _selectedItem.value = item
        _decryptMessage.value = null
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
