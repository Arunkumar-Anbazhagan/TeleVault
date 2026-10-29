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

    fun refreshAuthState() {
        if (!clientManager.isRunning) return
        scope.launch {
            when (val result = clientManager.executeSuspend(TdApi.GetAuthorizationState())) {
                is AppResult.Success -> onAuthorizationState(result.data)
                else -> Unit
            }
        }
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
        val sanitizedPhone = phone.trim().replace(" ", "").replace("-", "")
        if (!sanitizedPhone.startsWith("+") || sanitizedPhone.length < 8 || !sanitizedPhone.drop(1).all { it.isDigit() }) {
            val err = "Invalid phone number format. Must start with '+' followed by country code (e.g. +14155552671)"
            _authState.value = TdLibAuthState.Error(err)
            return AppResult.Error(IllegalArgumentException(err), err)
        }

        val query = TdApi.SetAuthenticationPhoneNumber(sanitizedPhone, null)
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> {
                _authState.value = TdLibAuthState.AwaitingCode(isCodeSent = true)
                AppResult.Success(Unit)
            }
            is AppResult.Error -> {
                val userMsg = mapTdLibAuthError(result.message)
                _authState.value = TdLibAuthState.Error(userMsg)
                AppResult.Error(result.exception, userMsg)
            }
            else -> AppResult.Error(RuntimeException("Failed to set phone number"), "Failed to set phone number")
        }
    }

    suspend fun sendCode(code: String): AppResult<Unit> {
        val trimmed = code.trim()
        if (trimmed.isBlank() || trimmed.length < 3) {
            val err = "Please enter the complete verification code"
            _authState.value = TdLibAuthState.Error(err)
            return AppResult.Error(IllegalArgumentException(err), err)
        }

        val query = TdApi.CheckAuthenticationCode(trimmed)
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> {
                val userMsg = mapTdLibAuthError(result.message)
                StructuredLogger.e("TdLibAuthManager", "Invalid OTP code: $userMsg")
                _authState.value = TdLibAuthState.Error(userMsg)
                AppResult.Error(result.exception, userMsg)
            }
            else -> AppResult.Error(RuntimeException("Failed to check code"), "Failed to check code")
        }
    }

    suspend fun sendPassword(password: String): AppResult<Unit> {
        if (password.isEmpty()) {
            val err = "Password cannot be empty"
            _authState.value = TdLibAuthState.Error(err)
            return AppResult.Error(IllegalArgumentException(err), err)
        }

        val query = TdApi.CheckAuthenticationPassword(password)
        return when (val result = clientManager.executeSuspend(query)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> {
                val userMsg = mapTdLibAuthError(result.message)
                StructuredLogger.e("TdLibAuthManager", "Invalid 2FA password: $userMsg")
                _authState.value = TdLibAuthState.Error(userMsg)
                AppResult.Error(result.exception, userMsg)
            }
            else -> AppResult.Error(RuntimeException("Failed to check password"), "Failed to check password")
        }
    }

    private fun mapTdLibAuthError(rawMessage: String): String {
        return when {
            rawMessage.contains("PHONE_NUMBER_INVALID", ignoreCase = true) ->
                "Invalid phone number. Ensure it includes '+' and the correct international country code."
            rawMessage.contains("PHONE_CODE_INVALID", ignoreCase = true) ->
                "Incorrect verification code. Please check your Telegram chat or SMS."
            rawMessage.contains("PHONE_CODE_EXPIRED", ignoreCase = true) ->
                "Verification code has expired. Please request a new code."
            rawMessage.contains("PASSWORD_HASH_INVALID", ignoreCase = true) ->
                "Incorrect two-factor authentication (2FA) cloud password."
            rawMessage.contains("FLOOD_WAIT", ignoreCase = true) ->
                "Too many attempts. Telegram has placed a temporary rate limit. Please wait a few minutes before retrying."
            rawMessage.contains("API_ID_INVALID", ignoreCase = true) ->
                "The Telegram API ID or API Hash is invalid. Check your credentials on my.telegram.org."
            else -> rawMessage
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
