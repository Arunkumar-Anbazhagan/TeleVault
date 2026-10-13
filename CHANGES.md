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
