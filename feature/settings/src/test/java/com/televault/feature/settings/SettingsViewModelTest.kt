package com.televault.feature.settings

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.telegram.tdlib.TdLibAuthManager
import com.televault.core.telegram.tdlib.TdLibAuthState
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context = mockk(relaxed = true)
    private val preferencesDataSource: TeleVaultPreferencesDataSource = mockk(relaxed = true)
    private val tdLibAuthManager: TdLibAuthManager = mockk(relaxed = true)
    private val tdLibClientManager: TdLibClientManager = mockk(relaxed = true)
    private val channelResolver: TdlibChannelResolver = mockk(relaxed = true)

    private val prefsFlow = MutableStateFlow(
        UserPreferences(
            telegramApiId = 123456,
            telegramApiHash = "test_hash_abcdef",
            activeConnectionMode = "USER_ACCOUNT",
            mtprotoTargetChatId = 0L,
            mtprotoTargetTitle = "Saved Messages",
            mtprotoTargetType = "SAVED_MESSAGES"
        )
    )

    private val authStateFlow = MutableStateFlow<TdLibAuthState>(TdLibAuthState.Uninitialized)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { preferencesDataSource.preferencesFlow } returns prefsFlow
        every { preferencesDataSource.currentPreferences } answers { prefsFlow.value }
        every { tdLibAuthManager.authState } returns authStateFlow
        every { tdLibAuthManager.refreshAuthState() } returns Unit
        coEvery { tdLibClientManager.autoConnectIfConfigured() } returns true
        coEvery { channelResolver.getSavedMessagesChatId() } returns AppResult.Success(998877L)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInit_autoConnectsAndDerivesConnectingSessionState() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        testScheduler.advanceUntilIdle()

        // Eager auto-connect should have been called
        coVerify { tdLibClientManager.autoConnectIfConfigured() }

        val state = viewModel.uiState.value
        assertTrue("hasConfiguredSession should be true when API ID & hash exist", state.hasConfiguredSession)
        assertTrue("isSessionConnecting should be true when auth state is Uninitialized with credentials", state.isSessionConnecting)
    }

    @Test
    fun testAuthSuccess_autoRestoresSavedMessagesIfTargetChatIsZero() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        testScheduler.advanceUntilIdle()

        // TDLib finishes auth and becomes Authenticated
        authStateFlow.value = TdLibAuthState.Authenticated(
            userId = 12345L,
            firstName = "John",
            lastName = "Doe",
            username = "johndoe",
            phoneNumber = "+1234567890",
            isPremium = true
        )

        testScheduler.advanceUntilIdle()

        // Should automatically resolve Saved Messages and persist
        coVerify { channelResolver.getSavedMessagesChatId() }
        coVerify { preferencesDataSource.setMtprotoTargetChat(998877L, "Saved Messages") }
        coVerify { preferencesDataSource.setMtprotoTargetType("SAVED_MESSAGES") }

        val state = viewModel.uiState.value
        assertTrue(state.hasConfiguredSession)
        assertFalse(state.isSessionConnecting)
        assertTrue(state.tdLibAuthState is TdLibAuthState.Authenticated)
    }

    @Test
    fun testAuthSuccess_preservesExistingCustomTargetChatId() = runTest(testDispatcher) {
        prefsFlow.value = prefsFlow.value.copy(
            mtprotoTargetChatId = -1001999999999L,
            mtprotoTargetTitle = "TeleVault Cloud (Channel)",
            mtprotoTargetType = "CHANNEL"
        )

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        testScheduler.advanceUntilIdle()

        authStateFlow.value = TdLibAuthState.Authenticated(
            userId = 12345L,
            firstName = "John",
            lastName = "Doe",
            username = "johndoe",
            phoneNumber = "+1234567890",
            isPremium = false
        )

        testScheduler.advanceUntilIdle()

        // Should NOT overwrite custom destination
        coVerify(exactly = 0) { channelResolver.getSavedMessagesChatId() }
        coVerify(exactly = 0) { preferencesDataSource.setMtprotoTargetChat(any(), any()) }
    }

    @Test
    fun testLogOut_clearsStoredCredentialsAndDestination() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        testScheduler.advanceUntilIdle()

        viewModel.logOutTdLib()
        testScheduler.advanceUntilIdle()

        coVerify { tdLibAuthManager.logOut() }
        coVerify { preferencesDataSource.setTelegramApiCredentials(0, "") }
        coVerify { preferencesDataSource.setMtprotoTargetChat(0L, "Saved Messages") }
        coVerify { preferencesDataSource.setMtprotoTargetType("SAVED_MESSAGES") }
    }

    @Test
    fun testCreateTeleVaultCloudChannel_updatesPreferencesWithChannelType() = runTest(testDispatcher) {
        coEvery { channelResolver.getOrCreateBackupChannel(any(), any()) } returns AppResult.Success(112233L)

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        testScheduler.advanceUntilIdle()

        viewModel.createTeleVaultCloudChannel()
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setMtprotoTargetChat(112233L, "TeleVault Cloud (Channel)") }
        coVerify { preferencesDataSource.setMtprotoTargetType("CHANNEL") }
    }

    @Test
    fun testCreateTeleVaultCloudSupergroup_updatesPreferencesWithSupergroupType() = runTest(testDispatcher) {
        coEvery { channelResolver.getOrCreateBackupSupergroup(any(), any(), any()) } returns AppResult.Success(445566L)

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        testScheduler.advanceUntilIdle()

        viewModel.createTeleVaultCloudSupergroup()
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setMtprotoTargetChat(445566L, "TeleVault Cloud (Supergroup)") }
        coVerify { preferencesDataSource.setMtprotoTargetType("SUPERGROUP") }
    }

    @Test
    fun testCreateTeleVaultBasicGroup_updatesPreferencesWithBasicGroupType() = runTest(testDispatcher) {
        coEvery { channelResolver.getOrCreateBackupBasicGroup(any(), any()) } returns AppResult.Success(778899L)

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        testScheduler.advanceUntilIdle()

        viewModel.createTeleVaultBasicGroup("TeleVault Group", 9999L)
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setMtprotoTargetChat(778899L, "TeleVault Group") }
        coVerify { preferencesDataSource.setMtprotoTargetType("BASIC_GROUP") }
    }

    @Test
    fun testSetPreviewResolution_updatesPreference() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        viewModel.setPreviewResolution("HIGH")
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setPreviewResolution("HIGH") }
    }

    @Test
    fun testSetBackupScheduleMode_updatesPreference() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        viewModel.setBackupScheduleMode("SCHEDULED")
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setBackupScheduleMode("SCHEDULED") }
    }

    @Test
    fun testSetScheduledBackupTime_updatesPreference() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        viewModel.setScheduledBackupTime(23, 45)
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setScheduledBackupTime(23, 45) }
    }

    @Test
    fun testCreateRuleTopics_invokesChannelResolverAndSetsStatus() = runTest(testDispatcher) {
        prefsFlow.value = prefsFlow.value.copy(mtprotoTargetChatId = -100123456789L)
        coEvery { channelResolver.createRuleTopics(-100123456789L) } returns AppResult.Success(listOf("Camera", "WhatsApp", "Screenshots"))

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver,
            ioDispatcher = testDispatcher
        )

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        testScheduler.advanceUntilIdle()

        viewModel.createRuleTopics()
        testScheduler.advanceUntilIdle()

        coVerify { channelResolver.createRuleTopics(-100123456789L) }
        assertTrue(viewModel.uiState.value.channelActionStatus?.contains("Created 3 rule topics") == true)
    }

    @Test
    fun testRunBackupNow_triggersWorkScheduler() = runTest(testDispatcher) {
        val mockWorkScheduler: com.televault.core.work.scheduler.WorkScheduler = mockk(relaxed = true)

        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver,
            workScheduler = mockWorkScheduler
        )

        viewModel.runBackupNow()
        testScheduler.advanceUntilIdle()

        io.mockk.verify { mockWorkScheduler.triggerUploadWork(any()) }
    }

    @Test
    fun testSetMaxUploadFileSizeMb_updatesPreference() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        viewModel.setMaxUploadFileSizeMb(150L)
        testScheduler.advanceUntilIdle()

        coVerify { preferencesDataSource.setMaxUploadFileSizeMb(150L) }
    }

    @Test
    fun testExcludedScanFolders_updatesPreference() = runTest(testDispatcher) {
        val viewModel = SettingsViewModel(
            context = context,
            preferencesDataSource = preferencesDataSource,
            tdLibAuthManager = tdLibAuthManager,
            tdLibClientManager = tdLibClientManager,
            channelResolver = channelResolver
        )

        viewModel.setExcludedScanFolders(setOf("Screenshots", "Downloads"))
        testScheduler.advanceUntilIdle()
        coVerify { preferencesDataSource.setExcludedScanFolders(setOf("Screenshots", "Downloads")) }

        viewModel.addExcludedScanFolder("WhatsApp")
        testScheduler.advanceUntilIdle()
        coVerify { preferencesDataSource.addExcludedScanFolder("WhatsApp") }

        viewModel.removeExcludedScanFolder("WhatsApp")
        testScheduler.advanceUntilIdle()
        coVerify { preferencesDataSource.removeExcludedScanFolder("WhatsApp") }
    }
}

