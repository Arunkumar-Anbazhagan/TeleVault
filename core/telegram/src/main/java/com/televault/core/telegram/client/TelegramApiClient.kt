package com.televault.core.telegram.client

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.telegram.model.ForumTopic
import com.televault.core.telegram.model.TelegramChatMember
import com.televault.core.telegram.model.TelegramMessage
import com.televault.core.telegram.model.TelegramResponse
import com.televault.core.telegram.model.TelegramUser
import com.televault.core.telegram.util.StreamingRequestBody
import kotlinx.serialization.json.Json
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TelegramApiClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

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
        val base = customBaseUrl ?: "https://api.telegram.org"
        return "$base/bot$botToken/$method"
    }

    suspend fun getMe(botToken: String): AppResult<TelegramUser> {
        val url = getEndpoint(botToken, "getMe")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<TelegramUser>>(body).result
                ?: throw IllegalStateException("Empty user result")
        }
    }

    suspend fun getChatMember(botToken: String, chatId: String, userId: Long): AppResult<TelegramChatMember> {
        val url = getEndpoint(botToken, "getChatMember?chat_id=$chatId&user_id=$userId")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<TelegramChatMember>>(body).result
                ?: throw IllegalStateException("Empty chat member result")
        }
    }

    suspend fun getChatAdministrators(botToken: String, chatId: String): AppResult<List<TelegramChatMember>> {
        val url = getEndpoint(botToken, "getChatAdministrators?chat_id=$chatId")
        val request = Request.Builder().url(url).get().build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<List<TelegramChatMember>>>(body).result
                ?: emptyList()
        }
    }

    suspend fun createForumTopic(botToken: String, chatId: String, name: String): AppResult<ForumTopic> {
        val url = getEndpoint(botToken, "createForumTopic")
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("name", name)
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<ForumTopic>>(body).result
                ?: throw IllegalStateException("Empty forum topic result")
        }
    }

    suspend fun sendDocument(
        botToken: String,
        chatId: String,
        messageThreadId: Long?,
        inputStreamProvider: () -> InputStream,
        contentLength: Long,
        fileName: String,
        mimeType: String,
        caption: String?,
        replyToMessageId: Long? = null,
        onProgress: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TelegramMessage> {
        val url = getEndpoint(botToken, "sendDocument")
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)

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
            contentTypeString = mimeType,
            contentLengthBytes = contentLength,
            inputStreamProvider = inputStreamProvider,
            onProgress = onProgress
        )

        multipartBuilder.addFormDataPart("document", fileName, streamingBody)

        val request = Request.Builder().url(url).post(multipartBuilder.build()).build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<TelegramMessage>>(body).result
                ?: throw IllegalStateException("Empty sendDocument result")
        }
    }

    suspend fun sendPhoto(
        botToken: String,
        chatId: String,
        messageThreadId: Long?,
        inputStreamProvider: () -> InputStream,
        contentLength: Long,
        fileName: String,
        caption: String?,
        onProgress: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TelegramMessage> {
        val url = getEndpoint(botToken, "sendPhoto")
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)

        if (messageThreadId != null && messageThreadId > 0) {
            multipartBuilder.addFormDataPart("message_thread_id", messageThreadId.toString())
        }

        if (!caption.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("caption", caption)
            multipartBuilder.addFormDataPart("parse_mode", "HTML")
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
            json.decodeFromString<TelegramResponse<TelegramMessage>>(body).result
                ?: throw IllegalStateException("Empty sendPhoto result")
        }
    }

    suspend fun pinChatMessage(
        botToken: String,
        chatId: String,
        messageId: Long,
        disableNotification: Boolean = true
    ): AppResult<Boolean> {
        val url = getEndpoint(botToken, "pinChatMessage")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("message_id", messageId.toString())
            .addFormDataPart("disable_notification", disableNotification.toString())
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<Boolean>>(body).result ?: true
        }
    }

    suspend fun unpinChatMessage(
        botToken: String,
        chatId: String,
        messageId: Long
    ): AppResult<Boolean> {
        val url = getEndpoint(botToken, "unpinChatMessage")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("message_id", messageId.toString())
            .build()

        val request = Request.Builder().url(url).post(multipart).build()
        return executeCall(request) { body ->
            json.decodeFromString<TelegramResponse<Boolean>>(body).result ?: true
        }
    }

    private fun <T> executeCall(request: Request, parser: (String) -> T): AppResult<T> {
        return try {
            val response = okHttpClient.newCall(request).execute()
            val body = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                if (response.code == 429) {
                    val parsed = runCatching { json.decodeFromString<TelegramResponse<Unit>>(body) }.getOrNull()
                    val retryAfter = parsed?.parameters?.retryAfterSeconds ?: 5
                    StructuredLogger.w("TelegramApiClient", "Rate limited (429). Retry after: $retryAfter s")
                    return AppResult.Error(
                        TelegramRateLimitException(retryAfter),
                        "Rate limited by Telegram. Retry after $retryAfter seconds."
                    )
                }
                val errorDesc = runCatching {
                    json.decodeFromString<TelegramResponse<Unit>>(body).description
                }.getOrNull() ?: response.message
                StructuredLogger.e("TelegramApiClient", "HTTP ${response.code}: $errorDesc")
                return AppResult.Error(
                    TelegramApiException(response.code, errorDesc),
                    "Telegram error (${response.code}): $errorDesc"
                )
            }

            AppResult.Success(parser(body))
        } catch (e: Exception) {
            StructuredLogger.e("TelegramApiClient", "Network failure calling Telegram", e)
            AppResult.Error(e, e.localizedMessage ?: "Network error")
        }
    }
}

class TelegramApiException(val code: Int, message: String) : Exception("Telegram API error $code: $message")
class TelegramRateLimitException(val retryAfterSeconds: Int) : Exception("Rate limit: Retry after $retryAfterSeconds seconds")
