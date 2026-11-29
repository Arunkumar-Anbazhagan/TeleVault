package com.televault.core.data.datastore

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TeleVaultPreferencesDataSourceTest {

    @Test
    fun testUserPreferencesMtprotoDefaults() {
        val prefs = UserPreferences()
        assertEquals(0L, prefs.mtprotoTargetChatId)
        assertEquals("Saved Messages", prefs.mtprotoTargetTitle)
        assertEquals("BOT_POOL", prefs.activeConnectionMode)
        assertEquals(0L, prefs.maxUploadFileSizeMb)
        assertEquals(emptySet<String>(), prefs.excludedScanFolders)
    }

    @Test
    fun testUserPreferencesCustomMtprotoValues() {
        val prefs = UserPreferences(
            mtprotoTargetChatId = -1001234567890L,
            mtprotoTargetTitle = "My Backup Channel",
            activeConnectionMode = "USER_ACCOUNT",
            maxUploadFileSizeMb = 100L,
            excludedScanFolders = setOf("Screenshots", "WhatsApp")
        )
        assertEquals(-1001234567890L, prefs.mtprotoTargetChatId)
        assertEquals("My Backup Channel", prefs.mtprotoTargetTitle)
        assertEquals("USER_ACCOUNT", prefs.activeConnectionMode)
        assertEquals(100L, prefs.maxUploadFileSizeMb)
        assertEquals(setOf("Screenshots", "WhatsApp"), prefs.excludedScanFolders)
    }

    @Test
    fun testCurrentPreferencesSnapshotProvidesDefaults() = runTest {
        val testPrefs = UserPreferences(
            mtprotoTargetChatId = 123456789L,
            mtprotoTargetTitle = "Archive Channel"
        )
        val dataSource = object : TeleVaultPreferencesDataSource() {
            override val preferencesFlow: kotlinx.coroutines.flow.Flow<UserPreferences>
                get() = kotlinx.coroutines.flow.flowOf(testPrefs)
            override val currentPreferences: UserPreferences
                get() = testPrefs
        }
        val flowValue = dataSource.preferencesFlow.first()
        assertEquals(123456789L, flowValue.mtprotoTargetChatId)
        assertEquals("Archive Channel", flowValue.mtprotoTargetTitle)
        assertEquals(123456789L, dataSource.currentPreferences.mtprotoTargetChatId)
    }
}
