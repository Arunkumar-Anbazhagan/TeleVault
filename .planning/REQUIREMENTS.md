# Requirements: TeleVault

**Defined:** 2026-10-12
**Core Value:** Zero-loss, privacy-first, automated backup and synchronization of personal device media to private Telegram storage without file size restrictions or network resolve failures.

## v1 Requirements (Phases 1–7)

- [x] **CORE-01**: Multi-module Gradle configuration and dependency injection with Hilt
- [x] **CORE-02**: Room database for upload queue, hash index, bot pool, topic cache
- [x] **CORE-03**: Google Tink AES-256-GCM streaming encryption
- [x] **CORE-04**: MediaStore and SAF recursive folder ingestion
- [x] **CORE-05**: Foreground service and WorkManager background upload pipeline
- [x] **CORE-06**: Bot token pool manager with 429 rate limiter and chat member rights inspection
- [x] **CORE-07**: Jetpack Compose Material 3 UI screens

## v2 Requirements (Phase 8: Dual-Mode Engine & DNS Resilience)

### DNS Resilience & Bot Upload Fixes
- [x] **DNS-01**: OkHttpClient configured with custom resilient DNS resolver (System DNS with DoH fallback to Cloudflare `1.1.1.1` and Google `8.8.8.8`) to eliminate `UnknownHostException` / api.telegram.org resolve errors.
- [x] **DNS-02**: In-app HTTP/SOCKS5 proxy settings configuration for users in network-restricted regions.
- [x] **DNS-03**: Improved error diagnostics displaying network connectivity/DNS resolution status and retry suggestions.

### MTProto / TDLib Integration (TeleDrive Approach)
- [x] **MTPROTO-01**: Add TDLib native client dependency (`com.github.tdlibx:td`) to Gradle build configuration.
- [x] **MTPROTO-02**: Secure storage for user `api_id` and `api_hash` in Keystore-backed DataStore.
- [x] **MTPROTO-03**: TDLib authentication workflow (Phone number input, auth code verification, 2FA cloud password, and QR code login support).
- [x] **MTPROTO-04**: Direct MTProto streaming upload engine supporting files up to 2GB (4GB for Telegram Premium) with zero Bot API size limits.
- [x] **MTPROTO-05**: Destination target resolution for MTProto mode: Private Channel or "Saved Messages" chat with topic/forum support where enabled.

### Dual-Engine User Choice & Upload Gateway
- [x] **DUAL-01**: Connection mode selector in Onboarding and Settings allowing the user to select between "Bot Token Pool Mode" and "User Account (MTProto / TDLib) Mode".
- [x] **DUAL-02**: Unified `TelegramUploadEngine` repository interface abstracting both upload pathways so queue workers execute transparently.
- [x] **DUAL-03**: Dynamic UI adapting to selected mode (hiding bot pool settings when in MTProto mode; displaying account info, profile photo, and cloud storage destination).

## v3 Requirements (Phase 9: Background Persistence, Previews, DB Cloud Backup & Import Wizard)

### Battery Exemption & Background Persistence
- [ ] **BATT-01**: Prompt user for battery optimization exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) on launch and in Settings so background services and WorkManager run uninterrupted.
- [ ] **PERSIST-01**: TDLib persistent connection and auto-recovery: automatically reconnect TDLib session on app startup/worker execution, preserve active target channel ID, and auto-resume pending transfers without manual channel re-selection.

### Media Preview for TDLib Uploads
- [ ] **PREVIEW-01**: Automatic local thumbnail generation for images and videos and upload as `InputThumbnail` in TDLib documents/media so Telegram displays visual previews.

### Automated Cloud Database Backup & Multi-Device Restore Wizard
- [ ] **BACKUP-01**: Automated periodic encrypted Room database backup (`tele_vault.db` snapshot encrypted via Tink AEAD) to Telegram Saved Messages/dedicated channel, with manual export/backup trigger.
- [ ] **RESTORE-01**: Multi-device Import & Restore Wizard: parse cloud/exported backup, decrypt, restore database, and reconstruct directory structures for browsing and downloading files to original folder paths on any device.

## Traceability

| Requirement | Phase | Status |
|-------------|-------|--------|
| CORE-01 - CORE-07 | Phases 1–7 | Completed |
| DNS-01 - DNS-03 | Phase 8 | Completed |
| MTPROTO-01 - MTPROTO-05 | Phase 8 | Completed |
| DUAL-01 - DUAL-03 | Phase 8 | Completed |
| BATT-01 | Phase 9 | Pending |
| PERSIST-01 | Phase 9 | Pending |
| PREVIEW-01 | Phase 9 | Pending |
| BACKUP-01 | Phase 9 | Pending |
| RESTORE-01 | Phase 9 | Pending |

**Coverage:**
- Total requirements: 23 total
- Completed: 18
- Pending: 5 (Phase 9)
