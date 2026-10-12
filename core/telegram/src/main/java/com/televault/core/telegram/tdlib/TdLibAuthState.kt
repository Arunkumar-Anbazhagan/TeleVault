package com.televault.core.telegram.tdlib

sealed class TdLibAuthState {
    object Uninitialized : TdLibAuthState()
    object AwaitingParameters : TdLibAuthState()
    object AwaitingPhoneNumber : TdLibAuthState()
    data class AwaitingCode(val isCodeSent: Boolean = true) : TdLibAuthState()
    data class AwaitingPassword(val passwordHint: String? = null) : TdLibAuthState()
    data class AwaitingQrScan(val qrLink: String) : TdLibAuthState()
    data class Authenticated(
        val userId: Long,
        val firstName: String,
        val lastName: String,
        val username: String?,
        val phoneNumber: String,
        val isPremium: Boolean = false
    ) : TdLibAuthState()
    data class Error(val message: String) : TdLibAuthState()
}
