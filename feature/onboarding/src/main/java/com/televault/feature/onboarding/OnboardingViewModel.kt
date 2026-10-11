package com.televault.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.pool.BotPoolManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val supergroupId: String = "",
    val botToken: String = "",
    val isValidating: Boolean = false,
    val validatedBot: BotEntity? = null,
    val validationError: String? = null,
    val isTestingConnection: Boolean = false,
    val testResult: String? = null,
    val testError: String? = null,
    val isCompleted: Boolean = false
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val botPoolManager: BotPoolManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onSupergroupIdChanged(id: String) {
        _uiState.value = _uiState.value.copy(supergroupId = id, validationError = null, testError = null, testResult = null)
    }

    fun onBotTokenChanged(token: String) {
        _uiState.value = _uiState.value.copy(botToken = token, validationError = null, testError = null, testResult = null)
    }

    fun validateAndAddBot() {
        val token = _uiState.value.botToken.trim()
        val supergroup = TelegramChatIdHelper.sanitizeChatId(_uiState.value.supergroupId)

        if (token.isBlank()) {
            _uiState.value = _uiState.value.copy(validationError = "Please enter a bot token")
            return
        }

        _uiState.value = _uiState.value.copy(isValidating = true, validationError = null, supergroupId = supergroup)

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            when (val result = botPoolManager.validateAndAddBot(token, supergroup)) {
                is AppResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isValidating = false,
                        validatedBot = result.data,
                        botToken = result.data.token,
                        validationError = null
                    )
                }
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isValidating = false,
                        validationError = result.message
                    )
                }
                is AppResult.Loading -> Unit
            }
        }
    }

    fun testConnection() {
        val token = _uiState.value.botToken.trim()
        val supergroup = TelegramChatIdHelper.sanitizeChatId(_uiState.value.supergroupId)

        if (token.isBlank()) {
            _uiState.value = _uiState.value.copy(testError = "Please enter a bot token first")
            return
        }
        if (supergroup.isBlank()) {
            _uiState.value = _uiState.value.copy(testError = "Please enter a Supergroup Chat ID (e.g. -1002458921820)")
            return
        }

        _uiState.value = _uiState.value.copy(isTestingConnection = true, testResult = null, testError = null, supergroupId = supergroup)

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            when (val result = botPoolManager.testGroupConnection(token, supergroup)) {
                is AppResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isTestingConnection = false,
                        testResult = result.data,
                        testError = null
                    )
                }
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isTestingConnection = false,
                        testResult = null,
                        testError = result.message
                    )
                }
                is AppResult.Loading -> Unit
            }
        }
    }

    fun completeOnboarding(onSuccess: () -> Unit) {
        val supergroup = TelegramChatIdHelper.sanitizeChatId(_uiState.value.supergroupId)
        viewModelScope.launch {
            if (supergroup.isNotBlank()) {
                preferencesDataSource.setSupergroupChatId(supergroup)
            }
            preferencesDataSource.setOnboardingCompleted(true)
            _uiState.value = _uiState.value.copy(isCompleted = true)
            onSuccess()
        }
    }
}
