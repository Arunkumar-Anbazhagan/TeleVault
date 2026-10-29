package com.televault.core.telegram.tdlib

import android.content.Context
import android.os.Build
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import javax.inject.Inject
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import kotlinx.coroutines.flow.first
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
open class TdLibClientManager internal constructor(
    private val context: Context?,
    private val preferencesDataSource: TeleVaultPreferencesDataSource?,
    @Suppress("UNUSED_PARAMETER") dummy: Any?
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferencesDataSource: TeleVaultPreferencesDataSource
    ) : this(context, preferencesDataSource, null)

    constructor(context: Context) : this(context, null, null)

    constructor() : this(null, null, null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var client: Client? = null
    private val _updates = MutableSharedFlow<TdApi.Object>(replay = 1, extraBufferCapacity = 64)
    open val updates: SharedFlow<TdApi.Object> = _updates.asSharedFlow()

    fun emitUpdate(update: TdApi.Object) {
        _updates.tryEmit(update)
    }

    private var currentApiId: Int = 0
    private var currentApiHash: String = ""

    open val isRunning: Boolean
        get() = client != null

    open suspend fun autoConnectIfConfigured(): Boolean {
        if (isRunning) {
            StructuredLogger.d("TdLibClientManager", "autoConnect: TDLib client is already running")
            return true
        }

        val prefs = preferencesDataSource?.currentPreferences
            ?: preferencesDataSource?.preferencesFlow?.first()
            ?: return false

        val isMtproto = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)

        if (!isMtproto) {
            StructuredLogger.d("TdLibClientManager", "autoConnect: active connection mode is ${prefs.activeConnectionMode}, skipping MTProto auto-connect")
            return false
        }

        if (prefs.telegramApiId != 0 && prefs.telegramApiHash.isNotBlank()) {
            StructuredLogger.i("TdLibClientManager", "autoConnect: Initializing TDLib with stored credentials (API ID: ${prefs.telegramApiId})")
            return try {
                initialize(prefs.telegramApiId, prefs.telegramApiHash)
                true
            } catch (e: Exception) {
                StructuredLogger.e("TdLibClientManager", "autoConnect: Failed to initialize TDLib: ${e.message}", e)
                false
            }
        } else {
            StructuredLogger.d("TdLibClientManager", "autoConnect: Telegram API credentials not configured, skipping")
            return false
        }
    }

    @Synchronized
    fun initialize(apiId: Int, apiHash: String) {
        if (client != null && currentApiId == apiId && currentApiHash == apiHash) {
            StructuredLogger.d("TdLibClientManager", "Client already initialized with matching credentials")
            return
        }

        currentApiId = apiId
        currentApiHash = apiHash

        // Ensure directories exist
        val baseDir = context?.filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val tdlibDir = File(baseDir, "tdlib").apply { mkdirs() }

        client?.send(TdApi.Close(), null)

        val resultHandler = Client.ResultHandler { `object` ->
            handleUpdate(`object`)
        }

        client = Client.create(
            resultHandler,
            { e -> StructuredLogger.e("TdLibClientManager", "Update exception", e) },
            { e -> StructuredLogger.e("TdLibClientManager", "Default exception", e) }
        )

        StructuredLogger.i("TdLibClientManager", "TDLib client instance created")
    }

    private fun handleUpdate(`object`: TdApi.Object) {
        scope.launch {
            _updates.emit(`object`)
        }

        when (`object`.constructor) {
            TdApi.UpdateAuthorizationState.CONSTRUCTOR -> {
                val authState = (`object` as TdApi.UpdateAuthorizationState).authorizationState
                onAuthorizationStateUpdated(authState)
            }
        }
    }

    private fun onAuthorizationStateUpdated(authState: TdApi.AuthorizationState) {
        when (authState.constructor) {
            TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR -> {
                sendParameters()
            }
        }
    }

    private fun sendParameters() {
        val baseDir = context?.filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val tdlibDir = File(baseDir, "tdlib").absolutePath
        val databaseDir = File(tdlibDir, "db").absolutePath
        val filesDir = File(tdlibDir, "files").absolutePath

        val parameters = TdApi.SetTdlibParameters().apply {
            databaseDirectory = databaseDir
            filesDirectory = filesDir
            databaseEncryptionKey = ByteArray(0) // Default unencrypted or keystore key
            useMessageDatabase = true
            useChatInfoDatabase = true
            useFileDatabase = true
            useSecretChats = false
            apiId = currentApiId
            apiHash = currentApiHash
            systemLanguageCode = "en"
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
            systemVersion = Build.VERSION.RELEASE ?: "Android"
            applicationVersion = "1.0.0"
        }

        send(parameters) { result ->
            when (result) {
                is AppResult.Success -> {
                    StructuredLogger.i("TdLibClientManager", "TDLib parameters successfully applied")
                }
                is AppResult.Error -> {
                    StructuredLogger.e("TdLibClientManager", "Failed to set TDLib parameters: ${result.message}")
                }
                else -> Unit
            }
        }
    }

    open fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)? = null) {
        val current = client
        if (current == null) {
            callback?.invoke(AppResult.Error(IllegalStateException("TDLib client not initialized"), "TDLib not initialized"))
            return
        }

        current.send(query) { `object` ->
            if (`object` is TdApi.Error) {
                val err = AppResult.Error(
                    RuntimeException("TDLib error ${`object`.code}: ${`object`.message}"),
                    `object`.message ?: "TDLib error ${`object`.code}"
                )
                callback?.invoke(err)
            } else {
                @Suppress("UNCHECKED_CAST")
                callback?.invoke(AppResult.Success(`object` as T))
            }
        }
    }

    suspend fun <T : TdApi.Object> executeSuspend(query: TdApi.Function<T>): AppResult<T> =
        suspendCancellableCoroutine { continuation ->
            send(query) { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }
        }

    fun close() {
        client?.send(TdApi.Close(), null)
        client = null
        StructuredLogger.i("TdLibClientManager", "TDLib client closed")
    }
}
