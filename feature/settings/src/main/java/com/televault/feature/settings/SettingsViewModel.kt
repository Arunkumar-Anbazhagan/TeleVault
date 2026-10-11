package com.televault.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.CaptionVariables
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val liveCaptionPreview: String = "",
    val exportedLogsText: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : ViewModel() {

    private val _exportedLogs = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesDataSource.preferencesFlow,
        _exportedLogs
    ) { prefs, logs ->
        val dummyVars = CaptionVariables(
            fileName = "IMG_20261012_143000.jpg",
            relativePath = "DCIM/Camera/IMG_20261012_143000.jpg",
            fileSizeBytes = 4194304L, // 4 MB
            width = 4032,
            height = 3024,
            dateTakenEpochMs = 1728723600000L,
            dateAddedEpochMs = 1728723650000L,
            extension = "jpg",
            topicName = "Camera",
            deviceShortId = "9F2A1C",
            deviceModel = "Pixel 9 Pro",
            sha256Hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        val preview = CaptionBuilder.buildCaption(
            vars = dummyVars,
            template = prefs.captionTemplate,
            hidePath = prefs.hideRelativePath,
            hideDeviceId = prefs.hideDeviceId
        )

        SettingsUiState(
            preferences = prefs,
            liveCaptionPreview = preview,
            exportedLogsText = logs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun updateCaptionTemplate(template: String) {
        viewModelScope.launch { preferencesDataSource.setCaptionTemplate(template) }
    }

    fun resetCaptionTemplate() {
        viewModelScope.launch { preferencesDataSource.setCaptionTemplate(CaptionBuilder.DEFAULT_TEMPLATE) }
    }

    fun setHideRelativePath(hide: Boolean) {
        viewModelScope.launch { preferencesDataSource.setHideRelativePath(hide) }
    }

    fun setHideDeviceId(hide: Boolean) {
        viewModelScope.launch { preferencesDataSource.setHideDeviceId(hide) }
    }

    fun setRequireWifi(wifiOnly: Boolean) {
        viewModelScope.launch { preferencesDataSource.setRequireWifi(wifiOnly) }
    }

    fun setRequireCharging(chargingOnly: Boolean) {
        viewModelScope.launch { preferencesDataSource.setRequireCharging(chargingOnly) }
    }

    fun setAutoUploadNewMedia(autoUpload: Boolean) {
        viewModelScope.launch { preferencesDataSource.setAutoUploadNewMedia(autoUpload) }
    }

    fun setSupergroupId(id: String) {
        val clean = com.televault.core.common.util.TelegramChatIdHelper.sanitizeChatId(id)
        viewModelScope.launch { preferencesDataSource.setSupergroupChatId(clean) }
    }

    fun setCustomBotApiUrl(url: String) {
        viewModelScope.launch { preferencesDataSource.setCustomBotApiServerUrl(url) }
    }

    fun setSmartTagging(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setEnableSmartTagging(enabled) }
    }

    fun setGlobalEncryption(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setGlobalEncryptionEnabled(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { preferencesDataSource.setThemeMode(mode) }
    }

    fun exportLogs() {
        _exportedLogs.value = StructuredLogger.exportLogsAsString()
    }

    fun dismissLogsDialog() {
        _exportedLogs.value = null
    }
}
