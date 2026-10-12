package com.televault.core.telegram.pool

import com.televault.core.common.model.AppResult
import com.televault.core.common.model.BotStatus
import com.televault.core.common.util.StructuredLogger
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.client.TelegramApiException
import com.televault.core.telegram.client.TelegramRateLimitException
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class BotPoolManager @Inject constructor(
    private val botDao: BotDao,
    private val apiClient: TelegramApiClient,
    private val rateLimiter: BotRateLimiter
) {

    private val roundRobinIndex = AtomicInteger(0)

    val allBotsFlow: Flow<List<BotEntity>> = botDao.getAllFlow()
    val activeBotCountFlow: Flow<Int> = botDao.getActiveBotCountFlow()

    /**
     * Sends a real test message to the supergroup to verify bot admin posting rights and Chat ID accuracy.
     */
    suspend fun testGroupConnection(token: String, targetSupergroupId: String): AppResult<String> {
        val cleanToken = TelegramApiClient.sanitizeToken(token)
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(targetSupergroupId)

        if (cleanToken.isBlank()) {
            return AppResult.Error(IllegalArgumentException("Bot token is empty"), "Please enter a bot token")
        }
        if (cleanChatId.isBlank()) {
            return AppResult.Error(IllegalArgumentException("Chat ID is empty"), "Please enter a supergroup chat ID (starts with -100)")
        }

        val meResult = apiClient.getMe(cleanToken)
        if (meResult !is AppResult.Success) {
            val err = (meResult as AppResult.Error).message
            return AppResult.Error(IllegalArgumentException(err), "Failed to connect bot: $err")
        }

        val botUser = meResult.data
        val testText = "🚀 <b>TeleVault Connected!</b>\n\n" +
                "Successfully linked supergroup <code>$cleanChatId</code> to TeleVault.\n" +
                "Bot: @${botUser.username ?: botUser.firstName}\n" +
                "Status: Active & ready for parallel uploads."

        val sendResult = apiClient.sendMessage(cleanToken, cleanChatId, testText)
        return when (sendResult) {
            is AppResult.Success -> {
                StructuredLogger.i("BotPoolManager", "Test message successfully posted to $cleanChatId")
                AppResult.Success("Test message delivered to group! (Msg ID: ${sendResult.data.messageId})")
            }
            is AppResult.Error -> {
                StructuredLogger.e("BotPoolManager", "Test message failed: ${sendResult.message}")
                AppResult.Error(
                    sendResult.exception,
                    "Failed to send test message: ${sendResult.message}. Ensure the bot is added as an Administrator with 'Post Messages' rights and Chat ID begins with -100."
                )
            }
            is AppResult.Loading -> AppResult.Loading
        }
    }

    /**
     * Validates a bot token with getMe and verifies admin rights in the target supergroup.
     */
    suspend fun validateAndAddBot(token: String, targetSupergroupId: String): AppResult<BotEntity> {
        val cleanToken = TelegramApiClient.sanitizeToken(token)
        val cleanSupergroup = TelegramChatIdHelper.sanitizeChatId(targetSupergroupId)

        val meResult = apiClient.getMe(cleanToken)
        if (meResult !is AppResult.Success) {
            val err = (meResult as AppResult.Error).message
            return AppResult.Error(IllegalArgumentException(err), err)
        }

        val user = meResult.data
        var canPost = false
        var canManageTopics = false
        var canPin = false

        if (cleanSupergroup.isNotBlank()) {
            val memberResult = apiClient.getChatMember(cleanToken, cleanSupergroup, user.id)
            if (memberResult is AppResult.Success) {
                val member = memberResult.data
                canPost = member.hasPostPermission
                canManageTopics = member.hasTopicPermission
                canPin = member.hasPinPermission
            } else {
                StructuredLogger.w("BotPoolManager", "Could not verify admin status for bot ${user.id} in group $cleanSupergroup")
            }
        }

        val entity = BotEntity(
            id = user.id,
            token = cleanToken,
            username = user.username ?: user.firstName,
            botName = user.firstName,
            status = BotStatus.ACTIVE,
            canPostMessages = canPost,
            canManageTopics = canManageTopics,
            canPinMessages = canPin
        )

        botDao.insertOrUpdate(entity)
        StructuredLogger.i("BotPoolManager", "Successfully registered bot @${entity.username} (ID: ${entity.id})")
        return AppResult.Success(entity)
    }

    /**
     * Re-verifies permissions for all registered bots in the supergroup.
     */
    suspend fun refreshBotRights(supergroupId: String) {
        if (supergroupId.isBlank()) return
        val bots = botDao.getAvailableBots()
        for (bot in bots) {
            val memberResult = apiClient.getChatMember(bot.token, supergroupId, bot.id)
            if (memberResult is AppResult.Success) {
                val member = memberResult.data
                botDao.insertOrUpdate(
                    bot.copy(
                        canPostMessages = member.hasPostPermission,
                        canManageTopics = member.hasTopicPermission,
                        canPinMessages = member.hasPinPermission
                    )
                )
            }
        }
    }

    /**
     * Obtains an available active bot token, balancing across the pool and skipping rate-limited bots.
     */
    open suspend fun getAvailableBot(): BotEntity? {
        val activeBots = botDao.getAvailableBots().filter { it.status == BotStatus.ACTIVE }
        if (activeBots.isEmpty()) return null

        // Filter out currently rate-limited bots
        val nonRateLimited = activeBots.filter { !rateLimiter.isRateLimited(it.token) }
        val candidates = if (nonRateLimited.isNotEmpty()) nonRateLimited else activeBots

        val index = Math.abs(roundRobinIndex.getAndIncrement() % candidates.size)
        return candidates[index]
    }

    /**
     * Reports an execution failure for a bot. Disables the bot if it suffered a 401/403 auth error.
     */
    suspend fun handleBotError(botId: Long, token: String, throwable: Throwable) {
        when (throwable) {
            is TelegramRateLimitException -> {
                rateLimiter.recordRateLimit(token, throwable.retryAfterSeconds)
                botDao.updateStatus(
                    id = botId,
                    status = BotStatus.RATE_LIMITED,
                    retryUntil = System.currentTimeMillis() + (throwable.retryAfterSeconds * 1000L)
                )
                StructuredLogger.w("BotPoolManager", "Bot $botId rate-limited for ${throwable.retryAfterSeconds}s")
            }
            is TelegramApiException -> {
                if (throwable.code == 401 || throwable.code == 403) {
                    botDao.updateStatus(botId, BotStatus.DISABLED_AUTH_ERROR)
                    StructuredLogger.e("BotPoolManager", "Bot $botId disabled due to auth error: ${throwable.message}")
                } else {
                    botDao.incrementFailure(botId)
                }
            }
            else -> {
                botDao.incrementFailure(botId)
            }
        }
    }

    suspend fun removeBot(botId: Long) {
        botDao.deleteById(botId)
    }
}
