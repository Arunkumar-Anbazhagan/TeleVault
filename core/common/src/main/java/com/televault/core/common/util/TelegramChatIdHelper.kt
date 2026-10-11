package com.televault.core.common.util

object TelegramChatIdHelper {

    /**
     * Sanitizes and normalizes a Telegram supergroup chat ID.
     *
     * Handles:
     * - Web Telegram URLs: https://t.me/c/2458921820/123 -> -1002458921820
     * - Public usernames: @mygroup or https://t.me/mygroup -> @mygroup
     * - Standard supergroup ID: -1002458921820 -> -1002458921820
     * - Negative ID missing 100: -2458921820 -> -1002458921820
     * - Positive raw integer: 2458921820 -> -1002458921820
     * - Trims whitespace, quotes, and newlines.
     */
    fun sanitizeChatId(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var clean = input.trim()
            .replace("\"", "")
            .replace("'", "")
            .replace(" ", "")
            .replace("\r", "")
            .replace("\n", "")

        // Handle Telegram private group URL e.g. https://t.me/c/2458921820/123 or t.me/c/2458921820
        if (clean.contains("t.me/c/")) {
            val segment = clean.substringAfter("t.me/c/").substringBefore("/").substringBefore("?")
            clean = segment
        } else if (clean.contains("t.me/")) {
            val username = clean.substringAfter("t.me/").substringBefore("/").substringBefore("?")
            return if (username.startsWith("@")) username else "@$username"
        }

        // Public group username e.g. @myvault
        if (clean.startsWith("@")) {
            return clean
        }

        // Already correct supergroup format e.g. -1002458921820
        if (clean.startsWith("-100")) {
            return clean
        }

        // Negative ID missing the 100 prefix e.g. -2458921820 -> -1002458921820
        if (clean.startsWith("-")) {
            val digits = clean.substring(1)
            if (digits.all { it.isDigit() } && digits.length >= 8 && !digits.startsWith("100")) {
                return "-100$digits"
            }
            return clean
        }

        // Purely digits from Web Telegram or raw ID e.g. 2458921820 -> -1002458921820
        if (clean.all { it.isDigit() } && clean.length >= 8) {
            return "-100$clean"
        }

        return clean
    }

    /**
     * Checks if the given chat ID appears to be a valid Telegram Supergroup ID.
     */
    fun isValidSupergroupId(chatId: String?): Boolean {
        if (chatId.isNullOrBlank()) return false
        val sanitized = sanitizeChatId(chatId)
        return sanitized.startsWith("-100") || (sanitized.startsWith("@") && sanitized.length >= 5)
    }
}
