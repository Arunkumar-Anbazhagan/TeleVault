package com.televault.core.telegram.tdlib

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TdLibAuthManager @Inject constructor(
    private val clientManager: TdLibClientManager
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _authState = MutableStateFlow<TdLibAuthState>(TdLibAuthState.Uninitialized)
    val authState: StateFlow<TdLibAuthState> = _authState.asStateFlow()

    init {
        scope.launch {
            clientManager.updates.collect { update ->
                handleUpdate(update)
            }
        }
    }

    fun start(apiId: Int, apiHash: String) {
        if (apiId <= 0 || apiHash.isBlank()) {
            _authState.value = TdLibAuthState.Error("Invalid api_id or api_hash. Please obtain them from my.telegram.org")
            return
        }
        _authState.value = TdLibAuthState.AwaitingParameters
        clientManager.initialize(apiId, apiHash)
    }

    private fun handleUpdate(update: TdApi.Object) {
        if (update is TdApi.UpdateAuthorizationState) {
            onAuthorizationState(update.authorizationState)
        }
    }

    internal fun onAuthorizationState(state: TdApi.AuthorizationState) {
        when (state.constructor) {
            TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR -> {
                _authState.value = TdLibAuthState.AwaitingParameters
            }
            TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR -> {
                _authState.value = TdLibAuthState.AwaitingPhoneNumber
            }
            TdApi.AuthorizationStateWaitCode.CONSTRUCTOR -> {
                _authState.value = TdLibAuthState.AwaitingCode(isCodeSent = true)
            }
            TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR -> {
                val passwordState = state as TdApi.AuthorizationStateWaitPassword
                _authState.value = TdLibAuthState.AwaitingPassword(passwordState.passwordHint)
            }
            TdApi.AuthorizationStateWaitOtherDeviceConfirmation.CONSTRUCTOR -> {
                val qrState = state as TdApi.AuthorizationStateWaitOtherDeviceConfirmation
                _authState.value = TdLibAuthState.AwaitingQrScan(qrState.link)
            }
            TdApi.AuthorizationStateReady.CONSTRUCTOR -> {
                fetchCurrentUser()
            }
            TdApi.AuthorizationStateLoggingOut.CONSTRUCTOR,
            TdApi.AuthorizationStateClosed.CONSTRUCTOR -> {
                _authState.value = TdLibAuthState.Uninitialized
            }
        }
    }

    private fun fetchCurrentUser() {
        scope.launch {
            when (val result = clientManager.executeSuspend(TdApi.GetMe())) {
                is AppResult.Success -> {
                    val user = result.data
                    val activeUsernames = user.usernames?.activeUsernames
                    val username = if (!activeUsernames.isNullOrEmpty()) {
                        activeUsernames[0]
                    } else null

                    _authState.value = TdLibAuthState.Authenticated(
                        userId = user.id,
                        firstName = user.firstName ?: "",
                        lastName = user.lastName ?: "",
                        username = username,
                        phoneNumber = user.phoneNumber ?: "",
                        isPremium = user.isPremium
                    )
                    StructuredLogger.i("TdLibAuthManager", "User authenticated: ${user.firstName} (ID: ${user.id})")
                }
                is AppResult.Error -> {
                    StructuredLogger.e("TdLibAuthManager", "Failed to fetch current user after auth: ${result.message}")
                    _authState.value = TdLibAuthState.Error("Authenticated but failed to load profile: ${result.message}")
                }
                else -> Unit
            }
        }
    }

    suspend fun sendPhoneNumber(phone: String): AppResult<Unit> {
        val query = TdApi.SetAuthenticationPhoneNumber(phone, null)
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> {
                _authState.value = TdLibAuthState.AwaitingCode(isCodeSent = true)
                AppResult.Success(Unit)
            }
            is AppResult.Error -> {
                _authState.value = TdLibAuthState.Error(result.message)
                result
            }
            else -> AppResult.Error(RuntimeException("Failed to set phone number"), "Failed to set phone number")
        }
    }

    suspend fun sendCode(code: String): AppResult<Unit> {
        val query = TdApi.CheckAuthenticationCode(code.trim())
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> {
                StructuredLogger.e("TdLibAuthManager", "Invalid OTP code: ${result.message}")
                result
            }
            else -> AppResult.Error(RuntimeException("Failed to check code"), "Failed to check code")
        }
    }

    suspend fun sendPassword(password: String): AppResult<Unit> {
        val query = TdApi.CheckAuthenticationPassword(password)
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> {
                StructuredLogger.e("TdLibAuthManager", "Invalid 2FA password: ${result.message}")
                result
            }
            else -> AppResult.Error(RuntimeException("Failed to check password"), "Failed to check password")
        }
    }

    suspend fun requestQrCode(): AppResult<Unit> {
        val query = TdApi.RequestQrCodeAuthentication(longArrayOf())
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> result
            else -> AppResult.Error(RuntimeException("Failed to request QR code"), "Failed to request QR code")
        }
    }

    suspend fun logOut(): AppResult<Unit> {
        val query = TdApi.LogOut()
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> {
                _authState.value = TdLibAuthState.Uninitialized
                AppResult.Success(Unit)
            }
            is AppResult.Error -> result
            else -> AppResult.Error(RuntimeException("Failed to log out"), "Failed to log out")
        }
    }
}
