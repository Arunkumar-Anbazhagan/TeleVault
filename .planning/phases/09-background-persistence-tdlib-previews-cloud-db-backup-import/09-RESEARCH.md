# Phase 9: Background Persistence, TDLib Previews, Cloud DB Backup & Import Wizard - Research

**Researched:** 2026-10-12  
**Domain:** Android Power Management (Doze & Battery Exemption), Telegram MTProto / TDLib Lifecycle & Media Pipelines, Room WAL SQLite Snapshots, Google Tink Streaming AEAD, Jetpack Compose VFS Directory Navigation  
**Confidence:** HIGH  

---

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions

1. **Battery Optimization Exemption Prompt**:
   - Provide in-app prompt/dialog on startup (or when initiating first backup) and an actionable toggle/status card in `SettingsScreen.kt` to request battery optimization exemption (`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` / `PowerManager.isIgnoringBatteryOptimizations(packageName)`).
   - Prevents OEM battery savers (Xiaomi HyperOS, Samsung One UI, Huawei EMUI, OnePlus OxygenOS) from abruptly killing `UploadForegroundService` or deferring `UploadWorker` and `ScheduledBackupWorker` during Doze mode when screen turns off.
   - Manifest permission: `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

2. **TDLib Background Persistence & Auto-Reconnection**:
   - **Problem**: When the app process is terminated or loses network, the connection to TDLib drops. Upon restarting, the user previously had to manually navigate to Settings and re-select the channel in the UI to initiate or resume transfers.
   - **Solution**:
     - Persist `selectedChannelId` (Long) and `selectedChannelTitle` (String) in `TeleVaultPreferencesDataSource` (`mtprotoTargetChatId` and `mtprotoTargetTitle`) so the chosen channel is never lost across sessions.
     - Automatically start `TdLibClientManager` and reconnect the MTProto session in `TeleVaultApplication.onCreate()` or in `UploadForegroundService` / `UploadWorker` before dispatching uploads.
     - Automatically resume pending upload queue items without requiring manual user interaction or re-opening the channel selector.

3. **Rich Preview & Thumbnail for TDLib Uploads**:
   - **Problem**: Files uploaded via TDLib currently lack thumbnails/previews in Telegram channels and in the app library, rendering as generic document icons.
   - **Solution**:
     - Implement `ThumbnailGenerator` utility to generate compressed JPEG thumbnails (max 320x320) for images and videos using `MediaMetadataRetriever` / `BitmapFactory` with `inSampleSize`.
     - In `TdlibUploadEngine`, supply `TdApi.InputThumbnail` containing `TdApi.InputFileLocal(thumbPath)` and width/height in `TdApi.InputMessageDocument`.
     - Guarantee proper temporary file cleanup from cache directory after upload completion or failure.

4. **Encrypted Cloud Database Backup**:
   - Export regular snapshots of the Room database (`televault.db`) + preferences encrypted with Google Tink AEAD to Telegram cloud (Saved Messages or dedicated backup chat/topic).
   - Periodic execution via WorkManager (`ScheduledBackupWorker` / `DatabaseBackupWorker` every 6 to 24 hours).
   - Support both MTProto mode (uploading to Saved Messages / `TeleVault Cloud`) and Bot API mode (uploading to "Backups" topic and pinning).
   - Standardized caption schema: `#televault_backup_v1 timestamp={epochMs} size={bytes} dbVersion={version} device={model}`.
   - Manual "Backup Database to Telegram Now" button in `SettingsScreen.kt` and `BackupsScreen.kt` with live status indicator (last backup timestamp, backup size).

5. **Multi-Device Import & Directory Restore Wizard**:
   - Provide a dedicated "Import / Restore Wizard" screen (`/import-wizard` or `ImportWizardDestination`):
     - Discovers the latest cloud database backup from Telegram Saved Messages / chat (by querying `#televault_backup_v1`) or allows local file picker import (`.db.enc`).
     - Decrypts the backup with Google Tink AEAD (or passphrase-derived key).
     - Safely inspects and restores/merges Room database entities (`MediaFileEntity`, `QueueItemEntity`, `RuleEntity`, `FolderEntity`).
     - Reconstructs the original folder directory hierarchy from restored `relativePath` strings into an interactive Virtual File System (VFS) tree.
     - Enables users to browse remote files by directory and on-demand or batch download files to their original directories on the new device.

### the agent's Discretion

- **Battery Exemption Architecture**: Implement `BatteryOptimizationHelper` in `core:common` or `core:work` with `isIgnoringBatteryOptimizations()` and intent launcher builder with fallback to generic optimization settings.
- **Thumbnail Cache Location**: Store temporary thumbnails in `context.cacheDir/thumbnails/` and clean up immediately after dispatch.
- **Snapshot Integrity**: Execute `database.checkpoint()` (PRAGMA wal_checkpoint(FULL)) followed by `database.vacuumInto(tempFile)` for atomic, uncorrupted SQLite snapshot extraction.
- **Restore Architecture**: Stage decrypted SQLite snapshot in cache, inspect tables using read-only `SQLiteDatabase.openDatabase`, offer User Choice (Merge vs Overwrite), and commit in a Room database transaction.
</user_constraints>

---

<architectural_responsibility_map>
## Architectural Responsibility Map

| Capability | Primary Module / Package | Secondary Module / Package | Rationale |
|------------|--------------------------|----------------------------|-----------|
| **Battery Exemption Helper & Prompt** | `core:common/util` & `feature:settings` | `app` (Dashboard & Manifest) | Android `PowerManager` checks, permission declaration, and user-facing dialog/status tile |
| **TDLib Eager Lifecycle & Auto-Reconnect** | `core:telegram/tdlib` (`TdLibClientManager`, `TdLibAuthManager`) | `app` (`TeleVaultApplication`) & `core:work` | Auto-initializes TDLib with stored credentials on process startup, background workers, and service starts |
| **Channel Memory & Preferences SSOT** | `core:data/datastore` (`TeleVaultPreferencesDataSource`) | `feature:settings` | Persists `mtprotoTargetChatId` and `mtprotoTargetTitle` without data loss across reboots |
| **Thumbnail & Video Frame Generation** | `core:media/preview` (`ThumbnailGenerator`) | `core:telegram/tdlib` (`TdlibUploadEngine`) | Decodes bitmap bounds, downsamples with `inSampleSize`, extracts video keyframes, generates 320x320 JPEG |
| **TDLib Thumbnail Pipeline** | `core:telegram/tdlib` (`TdlibUploadEngine`) | `core:telegram/gateway` (`TelegramUploadGateway`) | Wraps `TdApi.InputThumbnail`, pipes to `InputMessageDocument`, cleans up cache files |
| **WAL Checkpoint & VACUUM Snapshot** | `core:data/database` (`TeleVaultDatabase`) | `core:crypto` (`CryptoManager`) | Flushes WAL buffers, runs `VACUUM INTO`, streams through Tink AES-256-GCM |
| **Scheduled Dual-Engine Cloud Backup** | `core:work/worker` (`ScheduledBackupWorker`) | `core:work/scheduler` (`WorkScheduler`) | Dual-mode upload to Saved Messages (MTProto) or supergroup "Backups" topic (Bot API) |
| **Cloud Backup Discovery & Decryption** | `core:telegram/tdlib` (`TdlibBackupResolver`) | `core:crypto` (`CryptoManager`) | Searches Telegram messages by `#televault_backup_v1`, downloads document, decrypts stream |
| **VFS Directory Hierarchy & Restore Wizard** | `feature:backups/wizard` (`ImportWizardScreen`, `ImportWizardViewModel`) | `app/navigation` & `core:data` | Builds hierarchical folder tree from `MediaFileEntity.relativePath`, handles batch downloads |
</architectural_responsibility_map>

---

<research_summary>
## Research Summary

### 1. Battery Optimization Exemption
Android's Doze Mode and aggressive OEM battery managers (such as MIUI/HyperOS, Samsung One UI, Huawei EMUI, and OnePlus OxygenOS) aggressively throttle background CPU cycles, close open TCP sockets, and terminate background services when the device screen is turned off for more than a few minutes. 
- Even though `UploadForegroundService` runs as a foreground service with `FOREGROUND_SERVICE_TYPE_DATA_SYNC`, without battery exemption, OEM task killers kill the service process or prevent `WorkManager` workers (`UploadWorker`, `ScheduledBackupWorker`) from triggering on time.
- By requesting `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and querying `PowerManager.isIgnoringBatteryOptimizations(packageName)`, TeleVault can detect restrictions.
- An actionable status card in `SettingsScreen.kt` and an onboarding/upload prompt allow users to whitelist TeleVault directly via `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, with fallback to `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.

### 2. TDLib Background Persistence & Channel Memory
- **Root Cause**: In the current codebase, `TdLibClientManager` is a `@Singleton`, but its internal TDLib client instance (`Client.create(...)`) is only created when the user opens `SettingsScreen` and clicks "Connect MTProto Session" (`SettingsViewModel.startTdLibAuth`). When the process dies, the C++ client instance is freed. On next process launch (whether from `UploadWorker`, `UploadForegroundService`, or normal app launch), `TdLibClientManager.client` is `null`. Any attempt by `TelegramUploadGateway.uploadViaMtproto` to upload files immediately throws `IllegalStateException: TDLib not initialized`.
- **Solution**: TDLib persists its internal session state, authentication keys, and database files in `context.filesDir/tdlib/db`. Once authenticated, it does *not* need SMS or 2FA again—it only needs `SetTdlibParameters` with the stored `apiId` and `apiHash`.
- Implementing `autoConnectIfConfigured()` in `TdLibClientManager` and invoking it eagerly in:
  1. `TeleVaultApplication.onCreate()`
  2. `UploadWorker.doWork()`
  3. `UploadForegroundService.onCreate()`
  4. `TelegramUploadGateway.uploadViaMtproto()` (as a safety fallback)
- Persisting `mtprotoTargetChatId` and `mtprotoTargetTitle` in `TeleVaultPreferencesDataSource` guarantees that the user never needs to re-enter settings or re-select a channel after a reboot. Pending queue items resume automatically without manual intervention.

### 3. Rich Previews & Thumbnails for TDLib Uploads
- Currently, `TdlibUploadEngine.kt` sends documents with `null` thumbnail:
  ```kotlin
  val content = TdApi.InputMessageDocument(inputFile, null, false, formattedCaption)
  ```
  Consequently, photos, videos, and media appear as blank/generic document icons in Telegram.
- A new `ThumbnailGenerator` utility handles:
  - Images: `BitmapFactory` decode bounds -> calculate `inSampleSize` -> decode sampled bitmap -> scale to max 320x320 -> JPEG 75% compression.
  - Videos: `MediaMetadataRetriever.getFrameAtTime(1_000_000L, OPTION_CLOSEST_SYNC)` -> scale to max 320x320 -> JPEG 75% compression.
- Passing `TdApi.InputThumbnail(TdApi.InputFileLocal(thumbFile.absolutePath), width, height)` into `TdApi.InputMessageDocument` instructs TDLib to attach the thumbnail.
- Temporary thumbnail files in `cacheDir/thumbnails/` are automatically deleted in `finally` blocks after the message is dispatched.

### 4. Automated Encrypted Cloud Database Backups
- Room operates with Write-Ahead Logging (WAL). Simply copying `televault.db` from disk risks copying an inconsistent state if WAL pages are not flushed.
- `TeleVaultDatabase` already defines:
  ```kotlin
  fun checkpoint() { openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close() }
  fun vacuumInto(destinationFile: File) { openHelper.writableDatabase.execSQL("VACUUM INTO '${destinationFile.absolutePath}'") }
  ```
- The snapshot is encrypted with Google Tink (`CryptoManager.encryptStream(...)` using AES-256-GCM Streaming AEAD).
- `ScheduledBackupWorker` is upgraded to support both MTProto mode (uploading directly to Saved Messages or `TeleVault Cloud`) and Bot API mode (uploading to supergroup "Backups" topic).
- The file is tagged with caption: `#televault_backup_v1 timestamp={epochMs} size={bytes} dbVersion=1 device={model}`.
- Manual trigger: "Backup Database to Telegram Now" button in `SettingsScreen.kt` and `BackupsScreen.kt`.

### 5. Multi-Device Import & Directory Restore Wizard
- Provides a new screen: `ImportWizardScreen` (`/import-wizard` / `ImportWizardDestination`).
- **Discovery**: Queries Telegram Saved Messages or the backup channel for messages matching `#televault_backup_v1` using TDLib message search (`TdApi.SearchChatMessages` with `SearchMessagesFilterDocument`). Also provides a local SAF file picker.
- **Decryption & DB Inspection**: Decrypts the backup snapshot with Tink AEAD to a temporary SQLite staging file. Inspects tables (`media_files`, `upload_queue`, `classification_rules`, `source_folders`) using read-only `SQLiteDatabase`. Allows the user to choose **Merge** (preserving existing local records) or **Full Overwrite**.
- **Virtual File System (VFS) Tree Reconstruction**: Reconstructs the complete directory tree hierarchy using the restored `MediaFileEntity.relativePath` strings (e.g., `DCIM/Camera/`, `Pictures/Wallpapers/`, `Download/`).
- **On-Demand & Batch Remote File Download**: Users can browse the folder tree and trigger downloads. Files are retrieved from Telegram via TDLib `DownloadFile` (or Bot API `getFile`), decrypted if `.enc`, and restored to their exact original folder paths on the new device.
</research_summary>

---

<standard_stack>
## Standard Stack

### Core Technologies
| Component | Library / API | Version | Purpose |
|-----------|---------------|---------|---------|
| **Power Management** | `android.os.PowerManager` | Android Framework (API 23+) | Query `isIgnoringBatteryOptimizations` and launch exemption intent |
| **Telegram MTProto Client** | `com.github.tdlibx:td` | `1.8.56` | Telegram Database Library native client |
| **Database & Snapshots** | `androidx.room:room-runtime`, SQLite | Android Jetpack Room v2.6.1 | `PRAGMA wal_checkpoint(FULL)` and `VACUUM INTO` |
| **Streaming Cryptography** | `com.google.crypto.tink:tink-android` | `1.15.0` | AES-256-GCM Streaming AEAD encryption for database snapshots and media |
| **Media Thumbnails** | `android.graphics.BitmapFactory`, `android.media.MediaMetadataRetriever` | Android Framework | Frame extraction and scaled JPEG preview generation |
| **Background Scheduling** | `androidx.work:work-runtime-ktx` | Android Jetpack WorkManager v2.9.0 | Periodic background execution for sync and database backups |
| **UI & Navigation** | `androidx.compose.material3`, `androidx.navigation:navigation-compose` | Material 3 / Type-Safe Nav | Status tiles, dialogs, folder tree, and Import Wizard screen |

### Architecture Tradeoffs
| Selected Approach | Alternative Considered | Tradeoff Analysis |
|-------------------|------------------------|-------------------|
| **`VACUUM INTO` snapshot** | Direct file copy of `televault.db` + `-wal` + `-shm` | Raw file copy while database is open can lead to corruption or partial reads; `VACUUM INTO` is atomic, compacts the database, and produces a single clean SQLite file. |
| **Tink Streaming AEAD** | Zip archive with password (ZipCrypto / AES) | Tink Streaming AEAD provides authenticated encryption with integrity checks (detects bit rot or tampering) and integrates with Android Keystore. |
| **TDLib `SearchChatMessages`** | Manual chat message pagination loop | `SearchChatMessages` with query `#televault_backup_v1` and filter `SearchMessagesFilterDocument` delegates searching to TDLib's indexed message database, executing in milliseconds. |
| **In-Memory VFS Tree** | Flat list of restored files with search filter | Folders with thousands of photos are overwhelming in a flat list. An interactive collapsible folder tree replicates standard file manager navigation (`DCIM/Camera/...`). |
</standard_stack>

---

<architecture_patterns>
## Architecture Patterns

### 1. Battery Optimization Exemption Flow

```mermaid
flowchart TD
    AppLaunch[App Launch / First Upload Initiation] --> CheckBattery[PowerManager.isIgnoringBatteryOptimizations]
    CheckBattery -->|True - Whitelisted| Whitelisted[Exemption Active: Safe for Background Sync]
    CheckBattery -->|False - Restricted| ShowDialog[Show Battery Exemption Compose Dialog]
    
    ShowDialog -->|User Clicks Allow| LaunchIntent[Launch Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS]
    ShowDialog -->|User Dismisses| Dismiss[Keep Restricted State & Show Alert Card in Settings]
    
    LaunchIntent --> SystemPrompt[Android System Whitelist Dialog]
    SystemPrompt -->|Granted| Whitelisted
    SystemPrompt -->|Denied| FallbackSettings[Link to Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS]
```

### 2. TDLib Eager Lifecycle & Connection Persistence

```mermaid
sequenceDiagram
    autonumber
    participant App as TeleVaultApplication / WorkManager
    participant Prefs as TeleVaultPreferencesDataSource
    participant TDLibMgr as TdLibClientManager
    participant TDLib as TDLib Native C++ Engine
    participant Gateway as TelegramUploadGateway

    App->>Prefs: preferencesFlow.first()
    Note over App,Prefs: Check activeConnectionMode == "USER_ACCOUNT"<br/>and telegramApiId > 0
    App->>TDLibMgr: autoConnectIfConfigured(apiId, apiHash)
    TDLibMgr->>TDLib: Client.create(...)
    TDLib-->>TDLibMgr: UpdateAuthorizationState(WaitTdlibParameters)
    TDLibMgr->>TDLib: SetTdlibParameters(dbDir, filesDir, apiId, apiHash)
    Note over TDLib: Reads local filesDir/tdlib/db/
    TDLib-->>TDLibMgr: UpdateAuthorizationState(AuthorizationStateReady)
    
    Note over Gateway: Upload job triggered in background
    Gateway->>TDLibMgr: ensureReady()
    TDLibMgr-->>Gateway: Ready confirmed
    Gateway->>TDLib: SendMessage(chatId = mtprotoTargetChatId)
```

### 3. Rich Preview & Thumbnail Generation Pipeline

```mermaid
flowchart LR
    File[Source Image / Video] --> MimeCheck{MIME Type Check}
    
    MimeCheck -->|image/*| BitmapDecode[BitmapFactory: inJustDecodeBounds -> inSampleSize]
    MimeCheck -->|video/*| FrameExtract[MediaMetadataRetriever.getFrameAtTime]
    
    BitmapDecode --> Scale[Scale to max 320x320 & compress JPEG 75%]
    FrameExtract --> Scale
    
    Scale --> CacheFile[Save to cacheDir/thumbnails/thumb_*.jpg]
    CacheFile --> InputThumb[TdApi.InputThumbnail: InputFileLocal + width + height]
    InputThumb --> InputDoc[TdApi.InputMessageDocument: file + thumbnail + caption]
    InputDoc --> Dispatch[TdlibUploadEngine: SendMessage]
    Dispatch --> Cleanup[Finally: delete temp thumbnail file]
```

### 4. Encrypted Cloud Database Backup Flow

```mermaid
flowchart TD
    Trigger[Periodic Worker or Manual Button] --> Checkpoint[TeleVaultDatabase.checkpoint: PRAGMA wal_checkpoint]
    Checkpoint --> Vacuum[TeleVaultDatabase.vacuumInto: televault_snapshot.db]
    Vacuum --> Encrypt[CryptoManager.encryptStream: Tink AES-256-GCM]
    Encrypt --> EncryptedFile[televault_backup_{timestamp}.db.enc]
    
    EncryptedFile --> ModeCheck{Active Connection Mode?}
    ModeCheck -->|USER_ACCOUNT| MTProtoUpload[Upload via TDLib to Saved Messages / Cloud Channel]
    ModeCheck -->|BOT_POOL| BotUpload[Upload via Bot API to Supergroup 'Backups' Topic]
    
    MTProtoUpload --> TagCaption[Caption: #televault_backup_v1 timestamp=... size=... dbVersion=1]
    BotUpload --> TagCaption
    TagCaption --> RecordDB[BackupDao.insert: Record ID & telegramMessageId]
    RecordDB --> Prune[Prune local snapshots: retain last 5]
```

### 5. Multi-Device Import & Directory Restore Wizard Flow

```mermaid
flowchart TD
    Start[Open Import Wizard Screen] --> SourceChoice{Select Backup Source}
    
    SourceChoice -->|Cloud Telegram| SearchCloud[TDLib Search: #televault_backup_v1 in Saved Messages]
    SourceChoice -->|Local File| FilePicker[SAF OpenDocument Picker: select .db.enc]
    
    SearchCloud --> DownloadBackup[Download Document from Telegram]
    DownloadBackup --> Decrypt[CryptoManager.decryptStream to staging.db]
    FilePicker --> Decrypt
    
    Decrypt --> Inspect[Open staging.db (Read-Only SQLite): Read entities]
    Inspect --> StrategyChoice{Restoration Strategy}
    StrategyChoice -->|Merge| MergeDB[Insert missing records into Room DB]
    StrategyChoice -->|Replace| ReplaceDB[Overwrite local Room tables with backup]
    
    MergeDB --> BuildVFS[Reconstruct VFS Folder Tree from relativePath]
    ReplaceDB --> BuildVFS
    
    BuildVFS --> BrowseUI[Interactive Directory Tree Browser in Compose]
    BrowseUI --> SelectItems[User selects folders / media files]
    SelectItems --> BatchDownload[Batch Download & Decrypt to Target Local Directory]
```

---

### Detailed Component Implementation Guidance

#### Component 1: `BatteryOptimizationHelper` (`core:common` or `core:work`)
- **Package**: `com.televault.core.common.util`
- **Responsibilities**:
  1. `isIgnoringBatteryOptimizations(context: Context): Boolean`:
     ```kotlin
     val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
     return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
         powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
     } else {
         true
     }
     ```
  2. `createRequestExemptionIntent(context: Context): Intent`:
     ```kotlin
     return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
         data = Uri.parse("package:${context.packageName}")
     }
     ```
  3. `createOpenBatterySettingsIntent(): Intent`:
     ```kotlin
     return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
     ```
- **Manifest Declaration**:
  Add in `app/src/main/AndroidManifest.xml`:
  ```xml
  <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
  ```

#### Component 2: `ThumbnailGenerator` (`core:media`)
- **Package**: `com.televault.core.media.preview`
- **Specifications**:
  - Max dimension: `320px` (standard Telegram document thumbnail constraint).
  - Format: `Bitmap.CompressFormat.JPEG`, Quality `75`.
  - Cache location: `context.cacheDir/thumbnails/`.
- **Implementation Blueprint**:
  ```kotlin
  data class ThumbnailResult(
      val file: File,
      val width: Int,
      val height: Int
  )

  object ThumbnailGenerator {
      fun generateThumbnail(context: Context, uri: Uri, mimeType: String, maxDimension: Int = 320): ThumbnailResult? {
          return try {
              val bitmap = when {
                  mimeType.startsWith("video/") -> extractVideoFrame(context, uri, maxDimension)
                  mimeType.startsWith("image/") -> extractImageBitmap(context, uri, maxDimension)
                  else -> null
              } ?: return null

              val thumbDir = File(context.cacheDir, "thumbnails").apply { if (!exists()) mkdirs() }
              val thumbFile = File(thumbDir, "thumb_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
              
              FileOutputStream(thumbFile).use { out ->
                  bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
              }
              val width = bitmap.width
              val height = bitmap.height
              bitmap.recycle()

              ThumbnailResult(file = thumbFile, width = width, height = height)
          } catch (e: Exception) {
              StructuredLogger.w("ThumbnailGenerator", "Failed to generate thumbnail: ${e.message}")
              null
          }
      }
      
      private fun extractImageBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
          val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
          if (options.outWidth <= 0 || options.outHeight <= 0) return null

          var sampleSize = 1
          val maxSide = maxOf(options.outWidth, options.outHeight)
          while (maxSide / (sampleSize * 2) >= maxDimension) {
              sampleSize *= 2
          }

          val decodeOptions = BitmapFactory.Options().apply {
              inSampleSize = sampleSize
              inPreferredConfig = Bitmap.Config.RGB_565 // Low memory footprint for thumbs
          }
          val sampled = context.contentResolver.openInputStream(uri)?.use { 
              BitmapFactory.decodeStream(it, null, decodeOptions) 
          } ?: return null

          val scale = minOf(maxDimension.toFloat() / sampled.width, maxDimension.toFloat() / sampled.height)
          if (scale < 1.0f) {
              val scaled = Bitmap.createScaledBitmap(sampled, (sampled.width * scale).toInt(), (sampled.height * scale).toInt(), true)
              if (scaled != sampled) sampled.recycle()
              return scaled
          }
          return sampled
      }

      private fun extractVideoFrame(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
          val retriever = MediaMetadataRetriever()
          return try {
              retriever.setDataSource(context, uri)
              val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                  ?: retriever.frameAtTime
                  ?: return null
              val scale = minOf(maxDimension.toFloat() / raw.width, maxDimension.toFloat() / raw.height)
              val scaled = Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
              if (scaled != raw) raw.recycle()
              scaled
          } finally {
              retriever.release()
          }
      }
  }
  ```

#### Component 3: TDLib Auto-Reconnect & Channel SSOT
- **In `TdLibClientManager.kt`**:
  Add `autoConnectIfConfigured(apiId: Int, apiHash: String)`:
  - If `client != null` and credentials match, no-op.
  - If not initialized, calls `initialize(apiId, apiHash)`.
  - When `UpdateAuthorizationState(AuthorizationStateWaitTdlibParameters)` fires, TDLib automatically passes existing credentials and unlocks the database without requiring user re-authentication.
- **In `TeleVaultApplication.kt`**:
  ```kotlin
  override fun onCreate() {
      super.onCreate()
      appScope.launch {
          val prefs = preferencesDataSource.preferencesFlow.first()
          if (prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) &&
              prefs.telegramApiId > 0 && prefs.telegramApiHash.isNotBlank()
          ) {
              tdLibAuthManager.start(prefs.telegramApiId, prefs.telegramApiHash)
              StructuredLogger.i("TeleVaultApplication", "Eagerly reconnected TDLib user session on app start")
          }
      }
  }
  ```
- **In `MultiBotUploadEngine.kt`**:
  Before starting the worker loops, ensure TDLib is ready if `isUserAccount` is true. If `destinationChatId` is 0 or null, fallback cleanly to `prefs.mtprotoTargetChatId`.

#### Component 4: Cloud Database Backup & Restore System
- **Worker**: `ScheduledBackupWorker.kt` (or `DatabaseBackupWorker`)
  - Snapshot creation:
    ```kotlin
    database.checkpoint()
    val rawSnapshot = File(backupsDir, "televault_snapshot_${System.currentTimeMillis()}.db")
    database.vacuumInto(rawSnapshot)
    ```
  - Encryption:
    ```kotlin
    val encryptedFile = File(backupsDir, "televault_backup_${timestamp}.db.enc")
    FileInputStream(rawSnapshot).use { rawIn ->
        FileOutputStream(encryptedFile).use { encOut ->
            cryptoManager.encryptStream(rawIn, encOut)
        }
    }
    rawSnapshot.delete()
    ```
  - Caption formatting:
    ```
    #televault_backup_v1 timestamp=1728723600000 size=4194304 dbVersion=1 device=Pixel_9_Pro
    ```
- **Discovery Service**: `TdlibBackupResolver.kt` in `core:telegram/tdlib`
  - Searches messages in target chat for `#televault_backup_v1`.
  - Returns `List<CloudBackupItem>` with `messageId`, `fileId`, `timestamp`, `fileSizeBytes`, `device`.

#### Component 5: Directory Tree VFS & Restore Wizard
- **Data Model**:
  ```kotlin
  data class VirtualDirectoryNode(
      val name: String,
      val fullPath: String,
      val subdirectories: MutableMap<String, VirtualDirectoryNode> = mutableMapOf(),
      val files: MutableList<MediaFileEntity> = mutableListOf(),
      var isExpanded: Boolean = false,
      var isSelected: Boolean = false
  )
  ```
- **VFS Construction Algorithm**:
  ```kotlin
  fun buildVfsTree(mediaFiles: List<MediaFileEntity>): VirtualDirectoryNode {
      val root = VirtualDirectoryNode(name = "Root", fullPath = "")
      for (file in mediaFiles) {
          val parts = file.relativePath.trim('/').split('/')
          var currentNode = root
          for (i in 0 until parts.size - 1) {
              val dirName = parts[i]
              val currentPath = (if (currentNode.fullPath.isEmpty()) "" else "${currentNode.fullPath}/") + dirName
              currentNode = currentNode.subdirectories.getOrPut(dirName) {
                  VirtualDirectoryNode(name = dirName, fullPath = currentPath)
              }
          }
          currentNode.files.add(file)
      }
      return root
  }
  ```
- **Restoration Modes**:
  1. **Merge**:
     - `mediaFileDao.insertAll(restoredFiles.filter { !localHashes.contains(it.sha256Hash) })`
     - Inserts missing rules and source folders.
  2. **Replace**:
     - Clears existing records and inserts all restored items.
</architecture_patterns>

---

<validation_architecture>
## Validation Architecture

### 1. Test Matrix

| Test Suite | Class Name | Location | Coverage Goals |
|------------|------------|----------|----------------|
| **Battery Optimization Helper Tests** | `BatteryOptimizationHelperTest` | `core/common/src/test/java/...` | Verifies intent URI structure and API level checks |
| **Thumbnail Generator Unit Tests** | `ThumbnailGeneratorTest` | `core/media/src/test/java/...` | Verifies image downsampling calculations, inSampleSize, and temporary file output |
| **TDLib Thumbnail Input Tests** | `TdlibUploadEngineThumbnailTest` | `core/telegram/src/test/java/...` | Tests that `TdApi.InputThumbnail` is correctly constructed and passed to `InputMessageDocument` |
| **TDLib Auto-Reconnect State Tests** | `TdLibClientManagerLifecycleTest` | `core/telegram/src/test/java/...` | Tests that repeated `autoConnectIfConfigured` calls are idempotent and trigger parameter submission |
| **Encrypted Database Backup Tests** | `DatabaseBackupEncryptionTest` | `core/work/src/test/java/...` | Verifies `vacuumInto` file generation, Tink encryption, and round-trip decryption match original SQLite content |
| **VFS Directory Tree Builder Tests** | `VfsDirectoryTreeTest` | `feature/backups/src/test/java/...` | Verifies hierarchy generation from various path formats (nested, root-level, empty folders) |
| **Restore Wizard Merge Logic Tests** | `RestoreMergeLogicTest` | `feature/backups/src/test/java/...` | Tests that merge conflict resolution properly handles duplicate file hashes and existing rule priorities |

### 2. Manual Verification Protocol

1. **Battery Exemption**:
   - Install build on physical Android device (or emulator API 34).
   - Verify that the persistent card in Settings shows "Restricted".
   - Tap the card; verify system dialog appears.
   - Grant exemption; verify the card immediately updates to "Unrestricted (Optimized for background sync)".
2. **Background Persistence**:
   - In Settings, switch to User Account mode and link a channel.
   - Queue 10 media uploads.
   - Force kill the application via Android App Info / Task Manager.
   - Trigger `UploadWorker` or relaunch app; verify that uploads resume without prompting for channel selection or OTP.
3. **Rich Previews & Thumbnails**:
   - Upload an image and a video via TDLib MTProto engine.
   - Open Telegram official app on another device/desktop.
   - Verify that both the photo and video display clear 320x320 thumbnails inline before downloading full document.
4. **Cloud Database Backup**:
   - Navigate to Backups screen, click "Backup Now".
   - Confirm upload appears in Saved Messages / Supergroup with `#televault_backup_v1`.
   - Verify backup record is saved in Room database.
5. **Import Wizard**:
   - Uninstall and reinstall the app (or clear app data).
   - In Onboarding or Settings, launch the "Import / Restore Wizard".
   - Log into Telegram account; verify latest `#televault_backup_v1` is detected.
   - Enter passphrase / decrypt backup; verify folder directory tree displays original folders (`DCIM/Camera`, etc.).
   - Select a folder and click "Restore"; verify files are downloaded and saved to disk.
</validation_architecture>
