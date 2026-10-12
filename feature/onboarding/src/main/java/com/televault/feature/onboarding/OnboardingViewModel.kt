package com.televault.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.tdlib.TdLibAuthManager
import com.televault.core.telegram.tdlib.TdLibAuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val connectionMode: String = "BOT_POOL", // "BOT_POOL" or "USER_ACCOUNT"
    val supergroupId: String = "",
    val botToken: String = "",
    val isValidating: Boolean = false,
    val validatedBot: BotEntity? = null,
    val validationError: String? = null,
    val isTestingConnection: Boolean = false,
    val testResult: String? = null,
    val testError: String? = null,
    // MTProto / TDLib fields
    val apiId: String = "",
    val apiHash: String = "",
    val phoneNumber: String = "",
    val otpCode: String = "",
    val twoFactorPassword: String = "",
    val tdLibAuthState: TdLibAuthState = TdLibAuthState.Uninitialized,
    val isTdLibBusy: Boolean = false,
    val tdLibError: String? = null,
    val isCompleted: Boolean = false
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val botPoolManager: BotPoolManager,
    private val tdLibAuthManager: TdLibAuthManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            tdLibAuthManager.authState.collect { authState ->
                _uiState.value = _uiState.value.copy(
                    tdLibAuthState = authState,
                    isTdLibBusy = false,
                    tdLibError = if (authState is TdLibAuthState.Error) authState.message else null
                )
            }
        }
    }

    fun setConnectionMode(mode: String) {
        _uiState.value = _uiState.value.copy(connectionMode = mode)
    }

    fun onSupergroupIdChanged(id: String) {
        _uiState.value = _uiState.value.copy(supergroupId = id, validationError = null, testError = null, testResult = null)
    }

    fun onBotTokenChanged(token: String) {
        _uiState.value = _uiState.value.copy(botToken = token, validationError = null, testError = null, testResult = null)
    }

    fun onApiIdChanged(id: String) {
        _uiState.value = _uiState.value.copy(apiId = id, tdLibError = null)
    }

    fun onApiHashChanged(hash: String) {
        _uiState.value = _uiState.value.copy(apiHash = hash, tdLibError = null)
    }

    fun onPhoneNumberChanged(phone: String) {
        _uiState.value = _uiState.value.copy(phoneNumber = phone, tdLibError = null)
    }

    fun onOtpCodeChanged(code: String) {
        _uiState.value = _uiState.value.copy(otpCode = code, tdLibError = null)
    }

    fun onTwoFactorPasswordChanged(password: String) {
        _uiState.value = _uiState.value.copy(twoFactorPassword = password, tdLibError = null)
    }

    fun startTdLibAuth() {
        val id = _uiState.value.apiId.trim().toIntOrNull() ?: 0
        val hash = _uiState.value.apiHash.trim()
        if (id <= 0 || hash.isBlank()) {
            _uiState.value = _uiState.value.copy(tdLibError = "Please enter valid Telegram API ID and Hash")
            return
        }
        _uiState.value = _uiState.value.copy(isTdLibBusy = true, tdLibError = null)
        tdLibAuthManager.start(id, hash)
    }

    fun submitPhoneNumber() {
        val phone = _uiState.value.phoneNumber.trim()
        if (phone.isBlank()) {
            _uiState.value = _uiState.value.copy(tdLibError = "Please enter a valid phone number with country code")
            return
        }
        _uiState.value = _uiState.value.copy(isTdLibBusy = true, tdLibError = null)
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendPhoneNumber(phone)) {
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(isTdLibBusy = false, tdLibError = res.message)
                }
                else -> Unit
            }
        }
    }

    fun submitOtpCode() {
        val code = _uiState.value.otpCode.trim()
        if (code.isBlank()) {
            _uiState.value = _uiState.value.copy(tdLibError = "Please enter the verification code")
            return
        }
        _uiState.value = _uiState.value.copy(isTdLibBusy = true, tdLibError = null)
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendCode(code)) {
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(isTdLibBusy = false, tdLibError = res.message)
                }
                else -> Unit
            }
        }
    }

    fun submitPassword() {
        val pwd = _uiState.value.twoFactorPassword
        if (pwd.isBlank()) {
            _uiState.value = _uiState.value.copy(tdLibError = "Please enter your 2FA password")
            return
        }
        _uiState.value = _uiState.value.copy(isTdLibBusy = true, tdLibError = null)
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendPassword(pwd)) {
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(isTdLibBusy = false, tdLibError = res.message)
                }
                else -> Unit
            }
        }
    }

    fun requestQrCode() {
        _uiState.value = _uiState.value.copy(isTdLibBusy = true, tdLibError = null)
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.requestQrCode()) {
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(isTdLibBusy = false, tdLibError = res.message)
                }
                else -> Unit
            }
        }
    }

    fun validateAndAddBot() {
        val token = _uiState.value.botToken.trim()
        val supergroup = TelegramChatIdHelper.sanitizeChatId(_uiState.value.supergroupId)

        if (token.isBlank()) {
            _uiState.value = _uiState.value.copy(validationError = "Please enter a bot token")
            return
        }

        _uiState.value = _uiState.value.copy(isValidating = true, validationError = null, supergroupId = supergroup)

        viewModelScope.launch(Dispatchers.IO) {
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

        viewModelScope.launch(Dispatchers.IO) {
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
        val mode = _uiState.value.connectionMode
        val supergroup = TelegramChatIdHelper.sanitizeChatId(_uiState.value.supergroupId)
        val apiId = _uiState.value.apiId.trim().toIntOrNull() ?: 0
        val apiHash = _uiState.value.apiHash.trim()

        viewModelScope.launch {
            preferencesDataSource.setActiveConnectionMode(mode)
            if (mode == "USER_ACCOUNT") {
                if (apiId > 0 && apiHash.isNotBlank()) {
                    preferencesDataSource.setTelegramApiCredentials(apiId, apiHash)
                }
            } else {
                if (supergroup.isNotBlank()) {
                    preferencesDataSource.setSupergroupChatId(supergroup)
                }
            }
            preferencesDataSource.setOnboardingCompleted(true)
            _uiState.value = _uiState.value.copy(isCompleted = true)
            onSuccess()
        }
    }
}
