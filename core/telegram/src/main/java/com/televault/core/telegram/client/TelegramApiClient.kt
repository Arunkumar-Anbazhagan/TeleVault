package com.televault.core.telegram.client

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.telegram.model.ForumTopic
import com.televault.core.telegram.model.TelegramChatMember
import com.televault.core.telegram.model.TelegramErrorResponse
import com.televault.core.telegram.model.TelegramMessage
import com.televault.core.telegram.model.TelegramResponse
import com.televault.core.telegram.model.TelegramUser
import com.televault.core.telegram.util.StreamingRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TelegramApiClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    companion object {
        fun sanitizeToken(token: String): String {
            var clean = token.trim()
                .replace("\"", "")
                .replace("'", "")
                .replace("\u00A0", "")
                .replace("\r", "")
                .replace("\n", "")
                .trim()

            // If user pasted full endpoint e.g. https://api.telegram.org/bot<token>/getMe
            if (clean.contains("/bot")) {
                clean = clean.substringAfter("/bot").substringBefore("/").substringBefore("?")
            }

            // If user prefixed with 'bot' e.g. bot123456:ABC...
            if (clean.startsWith("bot", ignoreCase = true) && clean.length > 3 && clean[3].isDigit()) {
                clean = clean.substring(3)
            }

            if (clean.startsWith("@")) {
                clean = clean.substring(1)
            }

            return clean.trim()
        }

        fun isValidTokenFormat(token: String): Boolean {
            val clean = sanitizeToken(token)
            val parts = clean.split(":")
            return parts.size == 2 && parts[0].isNotEmpty() && parts[0].all { it.isDigit() } && parts[1].length >= 5
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private var customBaseUrl: String? = null

    fun setCustomBaseUrl(url: String?) {
        customBaseUrl = if (!url.isNullOrBlank()) url.trimEnd('/') else null
    }

    private fun getEndpoint(botToken: String, method: String): String {
        val clean = sanitizeToken(botToken)
        val base = customBaseUrl ?: "https://api.telegram.org"
        return "$base/bot$clean/$method"
    }

    open suspend fun getMe(botToken: String): AppResult<TelegramUser> {
        val cleanToken = sanitizeToken(botToken)
        if (!isValidTokenFormat(cleanToken)) {
            return AppResult.Error(
                IllegalArgumentException("Invalid token format"),
                "Invalid bot token format. Tokens from @BotFather look like '123456789:ABCdefGhIJKlmNoPQRsTUVwxyZ'"
            )
        }
        val url = getEndpoint(cleanToken, "getMe")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<TelegramUser>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(
                    parsed.errorCode ?: 400,
                    parsed.description ?: "Empty user result"
                )
            }
            parsed.result
        }
    }

    suspend fun getChatMember(botToken: String, chatId: String, userId: Long): AppResult<TelegramChatMember> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "getChatMember?chat_id=$cleanChatId&user_id=$userId")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<TelegramChatMember>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Empty chat member result")
            }
            parsed.result
        }
    }

    suspend fun getChatAdministrators(botToken: String, chatId: String): AppResult<List<TelegramChatMember>> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "getChatAdministrators?chat_id=$cleanChatId")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<List<TelegramChatMember>>>(body)
            if (!parsed.ok) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Failed to get administrators")
            }
            parsed.result ?: emptyList()
        }
    }

    suspend fun sendMessage(
        botToken: String,
        chatId: String,
        text: String,
        messageThreadId: Long? = null,
        parseMode: String? = "HTML"
    ): AppResult<TelegramMessage> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "sendMessage")
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)
            .addFormDataPart("text", text)

        if (messageThreadId != null && messageThreadId > 0) {
            multipartBuilder.addFormDataPart("message_thread_id", messageThreadId.toString())
        }

        if (!parseMode.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("parse_mode", parseMode)
        }

        val request = Request.Builder().url(url).post(multipartBuilder.build()).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<TelegramMessage>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Empty sendMessage result")
            }
            parsed.result
        }
    }

    suspend fun createForumTopic(botToken: String, chatId: String, name: String): AppResult<ForumTopic> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "createForumTopic")
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)
            .addFormDataPart("name", name)
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<ForumTopic>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Empty forum topic result")
            }
            parsed.result
        }
    }

    open suspend fun sendDocument(
        botToken: String,
        chatId: String,
        messageThreadId: Long?,
        inputStreamProvider: () -> InputStream,
        contentLength: Long,
        fileName: String,
        mimeType: String,
        caption: String?,
        replyToMessageId: Long? = null,
        thumbnailBytes: ByteArray? = null,
        onProgress: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TelegramMessage> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "sendDocument")
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)

        if (messageThreadId != null && messageThreadId > 0) {
            multipartBuilder.addFormDataPart("message_thread_id", messageThreadId.toString())
        }

        if (!caption.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("caption", caption)
            multipartBuilder.addFormDataPart("parse_mode", "HTML")
        }

        if (replyToMessageId != null && replyToMessageId > 0) {
            multipartBuilder.addFormDataPart("reply_to_message_id", replyToMessageId.toString())
        }

        if (thumbnailBytes != null && thumbnailBytes.isNotEmpty()) {
            val thumbBody = thumbnailBytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
            multipartBuilder.addFormDataPart("thumbnail", "thumb.jpg", thumbBody)
        }

        val streamingBody = StreamingRequestBody(
            contentTypeString = mimeType,
            contentLengthBytes = contentLength,
            inputStreamProvider = inputStreamProvider,
            onProgress = onProgress
        )

        multipartBuilder.addFormDataPart("document", fileName, streamingBody)

        val request = Request.Builder().url(url).post(multipartBuilder.build()).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<TelegramMessage>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Empty sendDocument result")
            }
            parsed.result
        }
    }

    open suspend fun sendPhoto(
        botToken: String,
        chatId: String,
        messageThreadId: Long?,
        inputStreamProvider: () -> InputStream,
        contentLength: Long,
        fileName: String,
        caption: String?,
        replyToMessageId: Long? = null,
        onProgress: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TelegramMessage> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "sendPhoto")
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)

        if (messageThreadId != null && messageThreadId > 0) {
            multipartBuilder.addFormDataPart("message_thread_id", messageThreadId.toString())
        }

        if (!caption.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("caption", caption)
            multipartBuilder.addFormDataPart("parse_mode", "HTML")
        }

        if (replyToMessageId != null && replyToMessageId > 0) {
            multipartBuilder.addFormDataPart("reply_to_message_id", replyToMessageId.toString())
        }

        val streamingBody = StreamingRequestBody(
            contentTypeString = "image/jpeg",
            contentLengthBytes = contentLength,
            inputStreamProvider = inputStreamProvider,
            onProgress = onProgress
        )

        multipartBuilder.addFormDataPart("photo", fileName, streamingBody)

        val request = Request.Builder().url(url).post(multipartBuilder.build()).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<TelegramMessage>>(body)
            if (!parsed.ok || parsed.result == null) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Empty sendPhoto result")
            }
            parsed.result
        }
    }

    suspend fun pinChatMessage(
        botToken: String,
        chatId: String,
        messageId: Long,
        disableNotification: Boolean = true
    ): AppResult<Boolean> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "pinChatMessage")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)
            .addFormDataPart("message_id", messageId.toString())
            .addFormDataPart("disable_notification", disableNotification.toString())
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<Boolean>>(body)
            if (!parsed.ok) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Failed to pin message")
            }
            parsed.result ?: true
        }
    }

    suspend fun unpinChatMessage(
        botToken: String,
        chatId: String,
        messageId: Long
    ): AppResult<Boolean> {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(chatId)
        val url = getEndpoint(botToken, "unpinChatMessage")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", cleanChatId)
            .addFormDataPart("message_id", messageId.toString())
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            val parsed = json.decodeFromString<TelegramResponse<Boolean>>(body)
            if (!parsed.ok) {
                throw TelegramApiException(parsed.errorCode ?: 400, parsed.description ?: "Failed to unpin message")
            }
            parsed.result ?: true
        }
    }

    private suspend fun <T> executeCall(request: Request, parser: (String) -> T): AppResult<T> = withContext(Dispatchers.IO) {
        try {
            val response = okHttpClient.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                if (response.code == 429) {
                    val errorParsed = runCatching { json.decodeFromString<TelegramErrorResponse>(body) }.getOrNull()
                    val retryAfter = errorParsed?.parameters?.retryAfterSeconds ?: 5
                    StructuredLogger.w("TelegramApiClient", "Rate limited (429). Retry after: $retryAfter s")
                    return@withContext AppResult.Error(
                        TelegramRateLimitException(retryAfter),
                        "Rate limited by Telegram. Retry after $retryAfter seconds."
                    )
                }
                val errorParsed = runCatching {
                    json.decodeFromString<TelegramErrorResponse>(body)
                }.getOrNull()

                val rawDesc = errorParsed?.description ?: response.message
                val userFriendlyMessage = when (response.code) {
                    401 -> "Unauthorized (401): Invalid bot token. Please check that you copied the complete token from @BotFather."
                    404 -> "Not Found (404): Telegram endpoint or bot not found."
                    403 -> "Forbidden (403): Bot was blocked by the user or lacks permissions."
                    else -> "Telegram error (${response.code}): ${if (rawDesc.isNotBlank()) rawDesc else "Request failed"}"
                }

                StructuredLogger.e("TelegramApiClient", "HTTP ${response.code}: $rawDesc")
                return@withContext AppResult.Error(
                    TelegramApiException(response.code, rawDesc),
                    userFriendlyMessage
                )
            }

            AppResult.Success(parser(body))
        } catch (e: Exception) {
            StructuredLogger.e("TelegramApiClient", "Network failure calling Telegram", e)
            val msg = when {
                e is java.net.UnknownHostException -> "DNS resolve error: Unable to resolve api.telegram.org. Please verify your connection, enable Proxy in Settings, or switch to MTProto User Account mode."
                e is java.net.SocketTimeoutException -> "Connection timed out connecting to Telegram. Check network speed or switch to MTProto mode for resilient background transfers."
                e.localizedMessage.isNullOrBlank() -> "Network error: ${e.javaClass.simpleName}"
                else -> e.localizedMessage ?: "Network error"
            }
            AppResult.Error(e, msg)
        }
    }
}

class TelegramApiException(val code: Int, message: String) : Exception("Telegram API error $code: $message")
class TelegramRateLimitException(val retryAfterSeconds: Int) : Exception("Rate limit: Retry after $retryAfterSeconds seconds")
