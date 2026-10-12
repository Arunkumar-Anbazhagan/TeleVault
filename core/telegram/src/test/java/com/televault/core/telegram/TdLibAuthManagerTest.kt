package com.televault.core.telegram

import com.televault.core.common.model.AppResult
import com.televault.core.telegram.tdlib.TdLibAuthManager
import com.televault.core.telegram.tdlib.TdLibAuthState
import com.televault.core.telegram.tdlib.TdLibClientManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TdLibAuthManagerTest {

    private lateinit var mockClientManager: TdLibClientManager
    private lateinit var authManager: TdLibAuthManager

    @Before
    fun setUp() {
        mockClientManager = object : TdLibClientManager() {
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.SetAuthenticationPhoneNumber.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                    TdApi.CheckAuthenticationCode.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                    TdApi.GetMe.CONSTRUCTOR -> {
                        val mockUser = TdApi.User().apply {
                            id = 123456789L
                            firstName = "John"
                            lastName = "Doe"
                            phoneNumber = "+1234567890"
                            isPremium = true
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(mockUser as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }

        authManager = TdLibAuthManager(mockClientManager)
    }

    @Test
    fun testInitialStateIsUninitialized() = runTest {
        assertEquals(TdLibAuthState.Uninitialized, authManager.authState.value)
    }

    @Test
    fun testTransitionToAwaitingPhoneNumber() = runTest {
        authManager.onAuthorizationState(TdApi.AuthorizationStateWaitPhoneNumber())
        assertEquals(TdLibAuthState.AwaitingPhoneNumber, authManager.authState.value)
    }

    @Test
    fun testTransitionToAwaitingCode() = runTest {
        authManager.onAuthorizationState(TdApi.AuthorizationStateWaitCode())
        assertTrue(authManager.authState.value is TdLibAuthState.AwaitingCode)
    }

    @Test
    fun testTransitionToAwaitingPassword() = runTest {
        val state = TdApi.AuthorizationStateWaitPassword().apply {
            passwordHint = "My hint"
        }
        authManager.onAuthorizationState(state)
        val current = authManager.authState.value
        assertTrue(current is TdLibAuthState.AwaitingPassword)
        assertEquals("My hint", (current as TdLibAuthState.AwaitingPassword).passwordHint)
    }

    @Test
    fun testTransitionToAwaitingQrScan() = runTest {
        val state = TdApi.AuthorizationStateWaitOtherDeviceConfirmation().apply {
            link = "tg://login?token=abc"
        }
        authManager.onAuthorizationState(state)
        val current = authManager.authState.value
        assertTrue(current is TdLibAuthState.AwaitingQrScan)
        assertEquals("tg://login?token=abc", (current as TdLibAuthState.AwaitingQrScan).qrLink)
    }

    @Test
    fun testSendPhoneNumberSuccess() = runTest {
        val result = authManager.sendPhoneNumber("+1234567890")
        assertTrue(result is AppResult.Success)
        assertTrue(authManager.authState.value is TdLibAuthState.AwaitingCode)
    }
}
