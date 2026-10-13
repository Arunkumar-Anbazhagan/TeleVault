# TeleVault Engineering Changes Log

## Task 1: Recents / Back Gesture Unusable While TeleVault is Open

### Root Cause Analysis: Confirmed vs. Ruled Out
1. **Confirmed Root Cause: Notification IPC Flooding & System UI Saturation during Uploads**
   - **Finding**: In `MultiBotUploadEngine.kt` and `UploadNotificationHelper.kt`, every single 64 KB streamed buffer chunk from OkHttp / TDLib was directly invoking `notificationManager.notify(NOTIFICATION_ID, notification)`. On high-speed uploads and multi-bot parallel streams, this resulted in hundreds to thousands of IPC Binder transactions per second directed at Android's `system_server` (`NotificationManagerService`).
   - **Impact**: SystemUI (which hosts Android's `EdgeBackGestureHandler`, `SystemGesturesPointerEventListener`, and `OverviewProxyService` for Recents/QuickStep swipe gestures) became starved of CPU/Binder resources, causing system edge-swipe back gestures and swipe-up to Recents to freeze, lag, or be completely dropped.
   - **Fix**: Implemented synchronized rate-limiting / throttling in `UploadNotificationHelper.updateProgress` with a minimum 500ms time gate between IPC notifications, while guaranteeing immediate dispatches for milestone states (0%, >=100%), pause status toggles, and file transitions.

2. **Confirmed Contributing Cause: Missing Predictive Back Callback & Activity SingleTop Launch Mode**
   - **Finding**: In `AndroidManifest.xml`, `MainActivity` lacked `android:launchMode="singleTop"`, and `<application>` lacked `android:enableOnBackInvokedCallback="true"`. On Android 13+ (API 33-35), absence of the predictive back contract causes system gesture navigation to fail to coordinate smoothly with Jetpack Navigation 2.8+ window transitions. Furthermore, the upload notification lacked a content `PendingIntent`, meaning user taps did not cleanly resume the activity.
   - **Fix**: Added `android:enableOnBackInvokedCallback="true"` to `<application>`, `android:launchMode="singleTop"` to `MainActivity`, and wired a decoupled `contentPendingIntent` in `UploadNotificationHelper`.

3. **Confirmed Contributing Cause: Unbounded Main-Thread List Association on Queue Updates**
   - **Finding**: In `QueueViewModel.kt`, combining Room flows (`queueDao.getAllFlow()`, `mediaFileDao.getAllFlow()`) executed map associations across the entire media database without explicit dispatcher offloading.
   - **Fix**: Added `.flowOn(Dispatchers.Default)` before `stateIn` to guarantee zero main-thread CPU churn during database emissions.

4. **Ruled Out Causes**:
   - `excludeFromRecents`, `autoRemoveFromRecents`, `noHistory`, custom `taskAffinity`: Verified absent from manifest.
   - `FLAG_SECURE`, `immersive` / `sticky immersive` mode, custom `SYSTEM_UI` flags: Ruled out; not present.
   - `setSystemGestureExclusionRects`: Ruled out; zero exclusion rects registered in codebase.
   - `SYSTEM_ALERT_WINDOW` or window overlays: Ruled out; none requested or created.
   - Rogue `BackHandler` / `OnBackPressedCallback`: Ruled out; no custom back callbacks swallowing edge swipes.
   - `foregroundServiceType`: Verified correct as `dataSync` matching `FOREGROUND_SERVICE_DATA_SYNC` manifest permission.

## Task 2: Encrypted GitHub Gist Credential Backup & Restore

### Feasibility & Compliance Architecture (`docs/GIST_BACKUP_FEASIBILITY.md`)
- **Telegram API Terms & Bot API FAQ**: Analyzed risks per `core.telegram.org/api/terms` and `core.telegram.org/bots/faq`. Emphasized that user session strings provide full, unrestricted access to the user's Telegram account and must never be stored in plain text or shared. Clarified that using personal API ID/Hash for backing up personal data complies with personal use terms, while bulk storage uploads risk flood waits (`FLOOD_WAIT_X`) and strict rate limits.
- **GitHub Secret Gist Security Model**: Secret gists are unlisted and accessible to anyone with the generated URL; they are **not private**. Client-side encryption is strictly mandatory prior to upload. Users must use a PAT restricted exclusively to the `gist` scope.

### Cryptographic Engine & Security Implementation
- **AES-256-GCM + PBKDF2-HMAC-SHA256**: Implemented in `GistEncryptionEngine.kt`. Derives a 256-bit key using 600,000 iterations, 16-byte cryptographically secure random salt, and a 12-byte random IV/nonce per backup payload. Outputs versioned JSON structure with authentication tag verification.
- **Android Keystore-backed Local Storage**: Created `SecureCredentialStorage.kt` using `EncryptedSharedPreferences` (AES256_SIV for keys, AES256_GCM for values) to safely store GitHub PAT and active backup Gist ID locally without plain-text leakage.
- **Backup Payload Contract**: `TeleVaultCredentialBackupPayload.kt` packages API ID, API Hash, Bot tokens, MTProto session strings, destination IDs, and application settings.
- **GitHub Gist REST API Client**: `GitHubGistApiClient.kt` provides PAT token validation (`GET /user`), secret gist creation, retrieval, updates, and deletion using `kotlinx.serialization.json`.
- **Orchestration & Verification**: `GistBackupManager.kt` coordinates end-to-end backup creation, passphrase-based restoration, tamper detection (AEAD authentication tag failure), and automatic TDLib session reconnection upon restore.
- **UI & UX**: Added a GitHub Gist Cloud Backup card in `BackupsScreen.kt` with PAT entry, passphrase dialog, security risk warning disclosures, restore flows, and deletion confirmation.
- **Unit Tests**: Added 6 tests in `GistEncryptionEngineTest.kt` (roundtrip, wrong password rejection, ciphertext tampering, salt corruption) and unit tests in `GitHubGistApiClientTest.kt`.

## Task 3: MTProto Session Screen: Selection Controls Disappearing Bug Fix

### Root Cause Analysis
1. **Conditional Hierarchy Tying UI Controls to Ephemeral Memory State**:
   - In `SettingsScreen.kt`, the MTProto storage destination selection controls ("Saved Messages", "TeleVault Cloud (Channel)", "TeleVault Cloud (Supergroup)") were strictly rendered inside a `when (val authState = uiState.tdLibAuthState) { is TdLibAuthState.Authenticated -> ... }` branch.
   - On activity recreation, configuration changes (screen rotation), background-to-foreground transitions, or process death, `tdLibAuthState` in `SettingsViewModel` initialized at `TdLibAuthState.Uninitialized`.
   - Because TDLib initializes asynchronously over multiple seconds (native TDLib client startup and auth state emission), the entire destination selection UI was removed from the composition hierarchy and replaced by the setup form ("Connect MTProto Session").
2. **Missing Eager Auto-Connection Trigger**:
   - `SettingsViewModel` did not trigger `tdLibClientManager.autoConnectIfConfigured()` on initialization. As a result, the session remained uninitialized indefinitely unless the user manually clicked "Connect MTProto Session".
3. **Absence of Single Source of Truth for Session Availability**:
   - The UI state did not distinguish between "session credentials configured in persistent storage" versus "ephemeral TDLib socket connection state".

### Implementation Fixes
1. **Single Source of Truth (`SettingsUiState`)**:
   - Added `hasConfiguredSession` (derived from persisted `telegramApiId > 0 && telegramApiHash.isNotBlank()`) and `isSessionConnecting` (`hasConfiguredSession && tdLibAuthState !is Authenticated && tdLibAuthState !is Error`).
2. **Eager Session Connection & Automatic Destination Defaulting**:
   - In `SettingsViewModel.init`, injected `TdLibClientManager` and eagerly called `tdLibClientManager.autoConnectIfConfigured()`.
   - Added a reactive collector on `tdLibAuthManager.authState`: once reaching `Authenticated`, if `preferences.mtprotoTargetChatId == 0L`, automatically resolves "Saved Messages" chat ID via `channelResolver.getSavedMessagesChatId()` and stores it in persistent preferences.
3. **Decoupled Persistent UI Controls with Skeleton Connecting State**:
   - In `SettingsScreen.kt`, decoupled the destination selection card from `is TdLibAuthState.Authenticated`. It remains visible whenever `uiState.hasConfiguredSession || uiState.tdLibAuthState is TdLibAuthState.Authenticated`.
   - Added a dedicated connecting skeleton state with spinner and "Reconnecting MTProto session..." banner during connection handshakes.
   - Preserved destination selection card and action buttons across all connection lifecycle transitions.
4. **Verification & Testing**:
   - Added 4 unit tests in `SettingsViewModelTest.kt` verifying auto-connect on init, connecting state derivation, automatic Saved Messages chat ID resolution for 0L targets, target ID preservation, and logout teardown.
   - Added verification checklist for rotation, background/foreground, process recreation, session logout, and network transitions.

## Task 4: Supergroup vs. Channel Separation & Basic Group Creation

### Root Cause Analysis: Why "Supergroup" Created a Channel
1. **Flag Mapping in `channels.createChannel` & `CreateNewSupergroupChat`**:
   - In raw MTProto, `channels.createChannel` takes two boolean flags controlling the chat type: `broadcast:flags.0?true` (creates a Broadcast Channel) and `megagroup:flags.1?true` (creates a Supergroup).
   - In TDLib, `CreateNewSupergroupChat(title, isForum, isChannel, ...)` takes `isForum` as argument 2 and `isChannel` as argument 3. If `isChannel` is true, it sets MTProto `broadcast=true, megagroup=false`. If false, it sets `broadcast=false, megagroup=true`.
   - Previously, title matching logic in `getOrCreateBackupSupergroup` was overly broad (matching `"TeleVault Group"` or existing channels named `"TeleVault Cloud"`), and there was zero post-creation assertion verifying whether the returned chat was `isChannel == false` versus `isChannel == true`.
2. **Chat Creation Authorization in Telegram (User Sessions vs. Bots)**:
   - **Telegram API Verification**: Telegram strictly permits chat and channel creation only via MTProto USER sessions. Bot API tokens and bot accounts calling `channels.createChannel` or `messages.createChat` are rejected with `BOT_METHOD_INVALID` (bots cannot create chats or channels). Therefore, channel, supergroup, and group creation is strictly executed using the authenticated MTProto user session.

### Implementation Fixes
1. **Strict Supergroup vs. Broadcast Channel Verification (`TdlibChannelResolver.kt`)**:
   - In `getOrCreateBackupSupergroup`: strictly passes `isChannel = false` (MTProto `megagroup=true`), and explicitly verifies that the created `chat.type` is `TdApi.ChatTypeSupergroup` with `sg.isChannel == false`. If Telegram returns a channel, an error is immediately returned.
   - In `getOrCreateBackupChannel`: strictly passes `isChannel = true` (MTProto `broadcast=true`), and explicitly verifies that `sg.isChannel == true`.
2. **Distinct Basic Group Creation via `messages.createChat` (`TdApi.CreateNewBasicGroupChat`)**:
   - Added `getOrCreateBackupBasicGroup(title, invitedUserId)` in `TdlibChannelResolver.kt`.
   - **2+ Member Requirement & `USERS_TOO_FEW` Handling**: Telegram basic groups require at least 2 participants (the creator + at least 1 other user). If `invitedUserId` is null, the resolver automatically looks up the first available bot in `BotDao` (`bot.id`). If no bot is configured and no ID is provided, it gracefully returns a clear explanation of `USERS_TOO_FEW`.
   - **Bot Administrator Promotion**: Once created, the invited bot is automatically promoted to administrator via `TdApi.SetChatMemberStatus` with `ChatMemberStatusAdministrator` granting upload, message, and pinning rights.
   - **Basic Group to Supergroup Migration (`migrated_to` / `upgradedToSupergroupId`)**: Implemented `checkAndResolveMigration(chatId)`. If Telegram upgrades the basic group to a supergroup, TDLib's `BasicGroup.upgradedToSupergroupId` is detected, resolved to the new supergroup ID via `TdApi.CreateSupergroupChat`, and the stored target chat ID in preferences is automatically updated.
3. **Dedicated UI Actions & Confirmation Dialogs (`SettingsScreen.kt`)**:
   - Created three clearly separated creation actions in the MTProto destination card:
     - **TeleVault Cloud (Channel)**: Broadcast Channel linear stream.
     - **TeleVault Cloud (Supergroup)**: Supergroup with forum topics ('Camera', 'WhatsApp', 'Backups').
     - **TeleVault Group (Basic Group)**: Standard group inviting the configured bot.
     - **Saved Messages**: 0-setup private chat with self.
   - Added interactive Material 3 `AlertDialog` confirmation dialogs for each creation action before invoking MTProto API calls.
   - Displayed the exact resulting chat type on active cards: `Type: Broadcast Channel`, `Type: Supergroup (Forum Topics Enabled)`, `Type: Basic Group (Standard Group)`, and `Type: Private Chat (Saved Messages)`.
4. **Target Topic Suppression in `MultiBotUploadEngine.kt`**:
   - Updated `MultiBotUploadEngine.kt` so that basic groups (`BASIC_GROUP` / `GROUP`) suppress forum topic threads, preventing upload failures on chats without topic support.
5. **Testing & Verification**:
   - Added unit tests in `TdlibChannelResolverTest.kt` verifying:
     - Basic group creation failure when no invitees (`USERS_TOO_FEW`).
     - Basic group creation success with bot invite and admin rights.
     - Migration from basic group to supergroup (`upgradedToSupergroupId`).
   - Added unit tests in `SettingsViewModelTest.kt` for channel, supergroup, and basic group creation actions.
   - All tests passing across all modules.

## Task 5: Image Previews & Thumbnails Upload via MTProto Sessions

### Root Cause Analysis: Bot API vs. MTProto Path Discrepancy
1. **Bot API Upload Pipeline (Working)**:
   - In `TelegramUploadGateway.uploadViaBotPool`, when `task.isUnencryptedImage` and `task.previewBytes != null`, the gateway dispatches `apiClient.sendPhoto` (displaying an inline compressed preview directly in the Telegram chat UI), followed immediately by `apiClient.sendDocument` as a reply carrying the uncompressed original and `thumbnailBytes`.
2. **MTProto Upload Pipeline (Missing Photo Previews & Thumbnails)**:
   - In `TelegramUploadGateway.uploadViaMtproto`, the gateway unconditionally invoked `tdlibUploadEngine.uploadDocument()`.
   - `TdlibUploadEngine` only ever constructed `TdApi.InputMessageDocument`. It lacked support for sending images as native photos (`TdApi.InputMessagePhoto` / `InputMediaUploadedPhoto`) where Telegram's DC generates server-side photo sizes and chat previews.
   - For video files, it did not construct `TdApi.InputMessageVideo` or provide video attributes (`duration`, `width`, `height`, and `supportsStreaming = true`).
   - Thumbnail generation and dimensions decoding was executed directly on the calling coroutine context without explicit offloading to `Dispatchers.IO`.
   - On message completion, `TdlibUploadEngine` exclusively checked `message.content as? TdApi.MessageDocument`, causing `MessagePhoto` and `MessageVideo` responses to fail file ID and size extraction.
   - There was no user-facing preference allowing users to select between original quality preservation and compressed photo previews.

### Implementation Fixes
1. **Media Upload Setting in Preferences & UI**:
   - Added `mediaUploadMode` to `UserPreferences` in `TeleVaultPreferencesDataSource.kt` with default value `"DOCUMENT_WITH_THUMBNAIL"` (`"PHOTO_PREVIEW"` vs. `"DOCUMENT_WITH_THUMBNAIL"`).
   - Wired `mediaUploadMode` into `TeleVaultCredentialBackupPayload` and `GistBackupManager` for encrypted backup and restore.
   - Added `SettingsViewModel.setMediaUploadMode(mode)`.
   - In `SettingsScreen.kt` under "Media Previews & Thumbnails", added Material 3 selection cards with RadioButtons:
     - **Option 1: "Upload as file with thumbnail (original quality)"**: Preserves full original bytes without re-compression, generating and attaching an embedded 320px JPEG thumbnail so previews render in chat.
     - **Option 2: "Upload as photo (compressed preview)"**: Uploads images as native Telegram photos (`InputMessagePhoto`) with automatic server-side previews for instant display in chats.
2. **Thumbnail Size Constraints & Safety (`ThumbnailGenerator.kt`)**:
   - Added `MAX_THUMBNAIL_BYTES = 200 * 1024L` (200 KB per Telegram MTProto specification).
   - In `ThumbnailGenerator.generateThumbnail`: if initial JPEG compression exceeds 200 KB, it automatically re-compresses at lower quality (quality 45) to guarantee the thumbnail file size stays strictly under 200 KB.
   - Wrapped thumbnail generation, image decoding, and video metadata extraction off the main thread using an injectable `ioDispatcher` (defaulting to `Dispatchers.IO`).
3. **Multi-Media Dispatch in `TdlibUploadEngine.kt`**:
   - When `asPhoto && isImage`: constructs `TdApi.InputMessagePhoto(inputFile, inputThumbnail, IntArray(0), photoW, photoH, formattedCaption, false, null, false)`.
   - When `isVideo && uploadPreviewsEnabled`: extracts video metadata (`duration`, `width`, `height` with rotation compensation) and constructs `TdApi.InputMessageVideo(inputFile, inputThumbnail, null, 0, IntArray(0), dur, vidW, vidH, true, formattedCaption, false, null, false)` with `supportsStreaming = true`.
   - Otherwise: constructs `TdApi.InputMessageDocument(inputFile, inputThumbnail, false, formattedCaption)`.
   - Enhanced `extractTargetFileId` and `extractFileInfo` to support `MessageDocument`, `MessagePhoto` (largest photo size), and `MessageVideo`.
   - Guaranteed graceful fallback: if thumbnail extraction fails or throws, upload proceeds as standard document without breaking.
4. **Testing & Verification**:
   - Added unit tests in `TdlibUploadEngineThumbnailTest.kt`:
     - `testUploadAsPhotoConstructsInputMessagePhotoWithThumbnail`: verifies `InputMessagePhoto` creation and successful completion via `MessagePhoto`.
     - `testUploadVideoConstructsInputMessageVideoWithStreamingAndThumbnail`: verifies `InputMessageVideo` creation with `supportsStreaming = true` and `MessageVideo` completion.
     - `testUploadWithPreviewsDisabledDoesNotAttachThumbnail`: verifies `InputMessageDocument` without thumbnail when previews disabled.
     - `testThumbnailCleanedUpOnUploadFailure` & `testThumbnailGeneratorExceptionFallsBackToNullThumbnail`: verified graceful fallback and cleanup.
   - Verified project-wide tests pass (`372 actionable tasks, 0 failures`).


## Task 6: Build Optimized Release APKs (No Giant Universal APK)

### ABI Splits & Configuration (`app/build.gradle.kts`)
- **ABI Targeting**: Configured Gradle ABI splits to restrict release outputs strictly to `arm64-v8a` and `armeabi-v7a`. Universal APK generation is explicitly disabled (`isUniversalApk = false`), and all x86/x86_64 emulator binaries are stripped:
  ```kotlin
  splits {
      abi {
          isEnable = true
          reset()
          include("armeabi-v7a", "arm64-v8a")
          isUniversalApk = false
      }
  }
  ```
- **Native Library Compression**: Added `packaging.jniLibs.useLegacyPackaging = true` to enable zip deflate compression on native libraries (`libtdjni.so`, `libmlkitcommonpipeline.so`). Without this, AGP stores uncompressed `.so` files aligned at 4KB/16KB pages, which inflates APK sizes to > 50-70 MB. With zip deflate packaging, `libtdjni.so` compresses down to ~8-9 MB.
- **Resource & Dependency Hygiene**: Excluded unnecessary metadata files (`/META-INF/{AL2.0,LGPL2.1}`, `META-INF/*.version`, `META-INF/DEPENDENCIES`).

### R8 Minification, Resource Shrinking & ProGuard Rules
- **Enabled Optimization**: Enabled full R8 code shrinking and resource shrinking for the release build:
  ```kotlin
  buildTypes {
      release {
          isMinifyEnabled = true
          isShrinkResources = true
          proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      }
  }
  ```
- **ProGuard Hardening (`app/proguard-rules.pro` & `core/crypto/consumer-rules.pro`)**:
  - **TDLib Native & JNI**: Preserved `org.drinkless.tdlib.**` with native method bindings (`-keepclasseswithmembernames class * { native <methods>; }`) so that JNI calls (`Client.nativeClient*`) are not stripped or mangled.
  - **Cryptographic Primitives**: Preserved `com.televault.core.crypto.**`, `com.google.crypto.tink.**`, `androidx.security.crypto.**`, and Java Security providers to prevent reflection failures or NoSuchAlgorithmException errors on AES-256-GCM / PBKDF2 / Keystore.
  - **Serialization & Models**: Preserved kotlinx.serialization contracts for backup payloads and GitHub Gist responses.
  - **WorkManager & Room**: Preserved `androidx.work.Worker` / `CoroutineWorker` and Room generated implementations.

### Build Automation & Output Artifacts
- Added Gradle task `copyReleaseApksToBuildOutput` hooked to `assembleRelease` to automatically extract, rename, and copy the split release APKs into `/build_output/`:
  - `build_output/TeleVault-v1.0.0-arm64-v8a.apk`
  - `build_output/TeleVault-v1.0.0-armeabi-v7a.apk`

### Artifact Metrics & Verification
- **`TeleVault-v1.0.0-arm64-v8a.apk`**:
  - Size: **20,550,095 bytes (19.60 MB)** (well under the 100 MB target)
  - Native architecture: strictly `lib/arm64-v8a/`
  - Dex footprint: minified across 2 dex files (~3.7 MB compressed)
- **`TeleVault-v1.0.0-armeabi-v7a.apk`**:
  - Size: **18,647,859 bytes (17.78 MB)** (well under the 100 MB target)
  - Native architecture: strictly `lib/armeabi-v7a/`
  - Dex footprint: minified across 2 dex files (~3.7 MB compressed)
- **Unit Test & Release Compilation**:
  - Passed release unit testing across all modules (`730 actionable tasks, 0 failures`).
