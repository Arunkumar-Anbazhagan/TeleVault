package com.televault.core.telegram.pool

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BotRateLimiter @Inject constructor() {

    private val botCooldownMap = ConcurrentHashMap<String, Long>()
    private val lastBotRequestTime = ConcurrentHashMap<String, Long>()
    private val lastChatRequestTime = ConcurrentHashMap<String, Long>()

    private val rateLimitMutex = Mutex()

    /**
     * Records a 429 Too Many Requests response for a bot token.
     */
    fun recordRateLimit(botToken: String, retryAfterSeconds: Int) {
        val cooldownUntil = System.currentTimeMillis() + (retryAfterSeconds * 1000L) + 500L
        botCooldownMap[botToken] = cooldownUntil
    }

    /**
     * Checks if a bot is currently under a rate-limit cooldown.
     */
    fun isRateLimited(botToken: String): Boolean {
        val cooldownUntil = botCooldownMap[botToken] ?: return false
        return if (System.currentTimeMillis() < cooldownUntil) {
            true
        } else {
            botCooldownMap.remove(botToken)
            false
        }
    }

    fun getRemainingCooldownSeconds(botToken: String): Int {
        val cooldownUntil = botCooldownMap[botToken] ?: return 0
        val remaining = (cooldownUntil - System.currentTimeMillis()) / 1000L
        return remaining.coerceAtLeast(0).toInt()
    }

    /**
     * Suspends if necessary to enforce Telegram Bot API rate limits:
     * - Minimum 35ms between requests per bot (~28 req/sec global per bot)
     * - Minimum 1000ms between requests per chat/topic
     */
    suspend fun acquirePermission(botToken: String, chatId: String) {
        rateLimitMutex.withLock {
            val now = System.currentTimeMillis()

            // 1. Check active 429 cooldown
            val cooldownUntil = botCooldownMap[botToken] ?: 0L
            if (now < cooldownUntil) {
                delay(cooldownUntil - now)
            }

            // 2. Enforce per-chat limit (1 req/sec)
            val lastChatTime = lastChatRequestTime[chatId] ?: 0L
            val elapsedChat = System.currentTimeMillis() - lastChatTime
            if (elapsedChat < 1000L) {
                delay(1000L - elapsedChat)
            }

            // 3. Enforce per-bot limit (~35ms between requests)
            val lastBotTime = lastBotRequestTime[botToken] ?: 0L
            val elapsedBot = System.currentTimeMillis() - lastBotTime
            if (elapsedBot < 35L) {
                delay(35L - elapsedBot)
            }

            val timestamp = System.currentTimeMillis()
            lastBotRequestTime[botToken] = timestamp
            lastChatRequestTime[chatId] = timestamp
        }
    }
}
