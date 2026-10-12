# Plan 09-01 Summary: Battery Optimization Exemption Prompt & TDLib Auto-Reconnect with Channel Persistence

## Overview
Implemented background resilience enhancements to prevent background uploads from being terminated by Android OEM battery optimization managers, ensured persistent auto-reconnection of TDLib MTProto sessions on app reboot without manual user intervention, and bound transfers to persistently configured channel destinations.

## Key Changes
1. **Battery Optimization Handling (`BatteryOptimizationHelper.kt` & Manifest)**
   - Declared `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` in `app/src/main/AndroidManifest.xml`.
   - Implemented `BatteryOptimizationHelper` in `core:common` providing:
     - `isIgnoringBatteryOptimizations(context: Context): Boolean`
     - `createExemptionRequestIntent(context: Context): Intent` targeting `package:${context.packageName}`
     - `createGenericBatterySettingsIntent(): Intent` fallback targeting `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`
   - Added unit test suite `BatteryOptimizationHelperTest.kt` verifying status checks and intent creation.

2. **Persistent Channel & MTProto Preference Memory (`TeleVaultPreferencesDataSource.kt`)**
   - Ensured `mtprotoTargetChatId` and `mtprotoTargetTitle` are backed by DataStore keys (`mtproto_target_chat_id`, `mtproto_target_title`) and exposed synchronously through `currentPreferences`.
   - Made `preferencesStateFlow` lazy in `TeleVaultPreferencesDataSource` to eliminate initialization race conditions.
   - Added unit test `TeleVaultPreferencesDataSourceTest.kt` verifying persistence snapshots and default values.

3. **TDLib Auto-Reconnect & Destination Persistence (`TdLibClientManager.kt`, `TelegramUploadGateway.kt`, `MultiBotUploadEngine.kt`)**
   - Implemented `autoConnectIfConfigured()` in `TdLibClientManager` to eagerly re-initialize TDLib client parameters on app launch whenever MTProto User Account mode is configured with saved API credentials.
   - Added `ensureReady()` in `TelegramUploadGateway` to guarantee TDLib client readiness before dispatching MTProto upload requests.
   - Initialized TDLib auto-reconnect on startup in `TeleVaultApplication.onCreate()`, `UploadWorker.doWork()`, and `UploadForegroundService.onStartCommand()`.
   - Wired `MultiBotUploadEngine` to pass `prefs.mtprotoTargetChatId` as the default destination channel for MTProto transfers, falling back to Saved Messages only when no custom channel is selected.

4. **UI Integration (`SettingsScreen.kt`, `SettingsViewModel.kt`, `MainActivity.kt`)**
   - Added a dedicated "Battery Optimization" status card under "Network & Battery Constraints" in `SettingsScreen.kt` featuring:
     - Real-time status badge ("Unrestricted" in Green vs. "Restricted" in Amber)
     - Actionable "Fix" button launching the exemption request flow
     - Lifecycle resume effect to automatically refresh status upon return from system settings.
   - Added non-blocking initial prompt dialog in `MainActivity.kt` if the app is launched while battery optimizations are restricting background performance.

## Verification
- Unit Tests:
  - `./gradlew :core:common:testDebugUnitTest --tests "com.televault.core.common.BatteryOptimizationHelperTest"` (PASSED)
  - `./gradlew :core:data:testDebugUnitTest` (PASSED)
  - `./gradlew :core:telegram:testDebugUnitTest` (PASSED)
  - `./gradlew testDebugUnitTest` across all modules (PASSED)
- Compilation:
  - `./gradlew :core:work:compileDebugKotlin :feature:settings:compileDebugKotlin :app:compileDebugKotlin` (BUILD SUCCESSFUL)
