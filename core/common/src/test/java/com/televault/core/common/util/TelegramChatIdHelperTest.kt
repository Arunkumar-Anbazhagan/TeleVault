package com.televault.core.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramChatIdHelperTest {

    @Test
    fun testSanitizeChatIdVariations() {
        // Standard supergroup ID
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId("-1002458921820"))

        // Raw positive number (common copy paste)
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId("2458921820"))

        // Negative number missing 100
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId("-2458921820"))

        // Web Telegram private link format
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId("https://t.me/c/2458921820/42"))
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId("t.me/c/2458921820"))

        // Public username
        assertEquals("@mygroup", TelegramChatIdHelper.sanitizeChatId("@mygroup"))
        assertEquals("@mygroup", TelegramChatIdHelper.sanitizeChatId("https://t.me/mygroup"))

        // Whitespace and quotes
        assertEquals("-1002458921820", TelegramChatIdHelper.sanitizeChatId(" \" -1002458921820 \" \n"))
    }

    @Test
    fun testIsValidSupergroupId() {
        assertTrue(TelegramChatIdHelper.isValidSupergroupId("-1002458921820"))
        assertTrue(TelegramChatIdHelper.isValidSupergroupId("2458921820"))
        assertTrue(TelegramChatIdHelper.isValidSupergroupId("@mychannel"))
        assertTrue(!TelegramChatIdHelper.isValidSupergroupId(""))
    }
}
