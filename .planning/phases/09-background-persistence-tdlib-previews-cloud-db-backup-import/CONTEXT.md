# Phase 9 Context: Background Persistence, TDLib Previews, Cloud DB Backup & Import Wizard

## User Requirements

1. **Battery Optimization Exemption Prompt**:
   - Provide in-app prompt/dialog on startup (or when initiating first backup) and an actionable toggle/status card in Settings to request battery optimization exemption (`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` / `PowerManager.isIgnoringBatteryOptimizations(packageName)`).
   - Prevents OEM battery savers (Xiaomi, Samsung, Huawei, etc.) from abruptly killing `UploadForegroundService` or deferring `UploadWorker` when screen turns off.

2. **TDLib Background Persistence & Auto-Reconnection**:
   - Problem: When the app is killed or loses network, the connection to TDLib drops. Upon restarting, the user previously had to click on the channel again in the UI to initiate the transfer.
   - Solution:
     - Save `selectedChannelId` (and channel title) persistently in `TeleVaultPreferencesDataSource`.
     - Automatically start `TdLibClientManager` and reconnect session on application launch / worker execution when MTProto mode is active.
     - Automatically resume pending upload queue items without requiring manual user interaction or re-opening the channel selector.

3. **Rich Preview & Thumbnail for TDLib Uploads**:
   - Problem: Files uploaded via TDLib currently lack thumbnails/previews in Telegram channels and in the app library.
   - Solution:
     - Implement `ThumbnailGenerator` utility to generate compressed JPEG thumbnails (e.g. max 320x320) for images and videos using `MediaMetadataRetriever` / `BitmapFactory` / `ThumbnailUtils`.
     - In `TdlibUploadEngine`, supply `TdApi.InputThumbnail` containing `TdApi.InputFileLocal(thumbPath)` and width/height in `TdApi.InputMessageDocument` (or send as photo/video where appropriate).

4. **Encrypted Cloud Database Backup**:
   - Export regular snapshots of the Room database (`tele_vault.db`) + preferences encrypted with Google Tink AEAD to Telegram cloud (Saved Messages or a dedicated backup chat).
   - Periodic execution via WorkManager (`DatabaseBackupWorker` e.g. every 12 or 24 hours).
   - Manual "Backup Database to Telegram Now" button in Settings & Backup screen with status indicator (last backed up timestamp, backup size).

5. **Multi-Device Import & Restore Wizard**:
   - When a user logs in on a new device with TDLib or connects an existing Supergroup, or imports exported credentials:
   - Provide a dedicated "Import / Restore Wizard" screen (`/import-wizard`):
     - Discovers the latest cloud database backup from Telegram Saved Messages (or allows file picker import).
     - Decrypts the backup with the user's password / encryption key.
     - Restores Room database entities (`QueueItemEntity`, `SyncRuleEntity`, etc.).
     - Reconstructs the original folder hierarchy (e.g. `/DCIM/Camera/...`, `/Download/...`).
     - Allows users to browse remote files by original folder structure and download them locally on-demand or in batch to their device.

## Architectural Decisions

- **Battery Exemption**: Add `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission in `AndroidManifest.xml`. Create `BatteryOptimizationHelper` in `core:common` or `core:work` with `isIgnoringBatteryOptimizations()` and intent launch helper.
- **TDLib Reconnection**: In `TeleVaultApplication`, if MTProto mode is enabled and credentials exist, invoke `TdLibClientManager.initialize()` eagerly in background coroutine scope. In `UploadForegroundService` and `UploadWorker`, ensure `TelegramUploadGateway.ensureReady()` verifies TDLib authorization before processing queue.
- **Thumbnails**: Cache generated thumbnails in `context.cacheDir/thumbnails/` and clean up after successful upload.
- **Database Backup**: Use SQLite `VACUUM INTO` or Room checkpoint + stream to temp file, encrypt with Tink AEAD, and upload via `TelegramUploadGateway` with caption `#televault_backup_v1 timestamp={epoch}`.
- **Restore Wizard**: Stream download backup document from Telegram, decrypt with Tink AEAD, inspect and merge or replace Room database, and invalidate Room queries so UI instantly populates.
