# Roadmap: TeleVault

## Overview

TeleVault delivers high-performance Android backup to Telegram. Milestone 1 delivered core multi-module architecture, bot pooling, encryption, rules classification, foreground services, and Material 3 UI. Milestone 2 (Phase 8) solves DNS resolution failures on Bot API uploads and implements the alternative TeleDrive-style MTProto / TDLib user account architecture (`api_id` + `api_hash`), giving users the choice of mode and eliminating the 50MB file size limit.

## Phases

- [x] **Phase 1: Project Setup & Multi-Module Configuration** - Gradle build files, Hilt, SDK 35 config
- [x] **Phase 2: Core Data, Database, DataStore** - Room DB, entities, preferences
- [x] **Phase 3: Core Crypto & Core Telegram** - Tink AEAD, Bot API client, rate limiter
- [x] **Phase 4: Core Media & Classifier** - MediaStore, SAF, streaming SHA-256, rules engine
- [x] **Phase 5: Core Work & Background Services** - UploadWorker, foreground service, notification channel
- [x] **Phase 6: UI & Jetpack Compose Screens** - 9 M3 screens, navigation, ViewModels
- [x] **Phase 7: Verification & Build** - Sample rules, documentation, release build
- [x] **Phase 8: Dual-Mode Telegram Engine & DNS Resilience** - Fix bot DNS resolve errors with DoH fallback, integrate TDLib MTProto (`api_id`/`api_hash`) for no-limit user account uploads, and add mode switcher UI

## Phase Details

### Phase 1: Project Setup & Multi-Module Configuration

**Goal**: Multi-module Gradle configuration and dependency setup.
**Depends on**: Nothing
**Requirements**: [CORE-01]
**Success Criteria**: Multi-module project compiles cleanly.
**Plans**: 1 plan

Plans:
- [x] 01-01: Multi-module Gradle configuration and dependency setup

### Phase 2: Core Data, Database, DataStore

**Goal**: Room DB entities, DAOs, and DataStore preferences.
**Depends on**: Phase 1
**Requirements**: [CORE-02]
**Success Criteria**: Database queue and preferences work with tests passing.
**Plans**: 1 plan

Plans:
- [x] 02-01: Room DB entities, DAOs, and DataStore preferences

### Phase 3: Core Crypto & Core Telegram

**Goal**: Google Tink AES-256-GCM and Telegram Bot API client.
**Depends on**: Phase 2
**Requirements**: [CORE-03, CORE-06]
**Success Criteria**: Streaming encryption and bot pool work.
**Plans**: 1 plan

Plans:
- [x] 03-01: Google Tink AES-256-GCM and Telegram Bot API client

### Phase 4: Core Media & Classifier

**Goal**: MediaStore/SAF scanning and rules engine.
**Depends on**: Phase 3
**Requirements**: [CORE-04]
**Success Criteria**: File indexing and rule matching function reliably.
**Plans**: 1 plan

Plans:
- [x] 04-01: MediaStore/SAF scanning and rules engine

### Phase 5: Core Work & Background Services

**Goal**: WorkManager and Foreground Service upload queue.
**Depends on**: Phase 4
**Requirements**: [CORE-05]
**Success Criteria**: Background uploads run with notifications.
**Plans**: 1 plan

Plans:
- [x] 05-01: WorkManager and Foreground Service upload queue

### Phase 6: UI & Jetpack Compose Screens

**Goal**: Jetpack Compose Material 3 screens and navigation graph.
**Depends on**: Phase 5
**Requirements**: [CORE-07]
**Success Criteria**: All 9 screens render and navigate cleanly.
**Plans**: 1 plan

Plans:
- [x] 06-01: Jetpack Compose Material 3 screens and navigation graph

### Phase 7: Verification & Build

**Goal**: Final verification, sample rules, and release APK build.
**Depends on**: Phase 6
**Requirements**: [CORE-01]
**Success Criteria**: Production release build passes.
**Plans**: 1 plan

Plans:
- [x] 07-01: Final verification, sample rules, and release APK build

### Phase 8: Dual-Mode Telegram Engine & DNS Resilience

**Goal**: Fix Bot API DNS resolution errors with DoH fallback/proxy support, and implement TeleDrive-style MTProto user account mode (`api_id` + `api_hash`) with TDLib so users can choose their connection mode and upload files without 50MB limits.
**Depends on**: Phase 7
**Requirements**: [DNS-01, DNS-02, DNS-03, MTPROTO-01, MTPROTO-02, MTPROTO-03, MTPROTO-04, MTPROTO-05, DUAL-01, DUAL-02, DUAL-03]
**Success Criteria** (what must be TRUE):
  1. Bot API upload requests succeed without `api.telegram.org` UnknownHostException errors by leveraging resilient DoH fallback (Cloudflare & Google DNS) in OkHttp.
  2. Users can choose between "Bot Token Pool" mode and "User Account (MTProto)" mode during Onboarding or in Settings.
  3. When choosing User Account mode, users can input their `api_id` and `api_hash` from my.telegram.org and sign in via phone OTP or QR code using TDLib.
  4. User Account mode uploads files up to 2GB (4GB for Premium) directly to their private channel or Saved Messages over MTProto with zero 50MB bot limits.
  5. The background upload pipeline (`UploadWorker` / `UploadForegroundService`) dispatches uploads seamlessly through the active engine abstraction without code duplication.

**Plans**: 4 plans

Plans:
- [x] 08-01: Bot API DNS Resilience, DoH Fallback, and Proxy Support
- [x] 08-02: TDLib MTProto Native Integration and User Account Auth Flow
- [x] 08-03: MTProto Direct Streaming Uploader & Channel Resolver
- [x] 08-04: Dual-Engine Gateway, Mode Switcher UI (Onboarding/Settings), and Worker Integration

## Progress

| Phase | Plans Complete | Status | Completed |
|-------|----------------|--------|-----------|
| 1. Project Setup | 1/1 | Complete | 2026-10-12 |
| 2. Core Data | 1/1 | Complete | 2026-10-12 |
| 3. Core Crypto & Telegram | 1/1 | Complete | 2026-10-12 |
| 4. Core Media & Classifier | 1/1 | Complete | 2026-10-12 |
| 5. Core Work | 1/1 | Complete | 2026-10-12 |
| 6. UI & Compose | 1/1 | Complete | 2026-10-12 |
| 7. Verification & Build | 1/1 | Complete | 2026-10-12 |
| 8. Dual-Mode Telegram Engine & DNS Resilience | 4/4 | Complete | 2026-10-12 |
| 9. Background Persistence, Previews, DB Cloud Backup & Import | 3/3 | Complete | 2026-10-12 |

### Phase 9: Background Persistence, TDLib Previews, Cloud DB Backup & Import Wizard

**Goal:** Ensure seamless long-running background transfers through battery exemption prompts and TDLib auto-reconnection with channel persistence, generate rich media thumbnails for TDLib uploads, automate encrypted database backups to Telegram cloud, and provide a dedicated multi-device import/restore wizard.
**Depends on:** Phase 8
**Requirements**: [BATT-01, PERSIST-01, PREVIEW-01, BACKUP-01, RESTORE-01]
**Success Criteria** (what must be TRUE):
  1. App checks battery optimization status and presents an exemption request dialog/banner on launch and in Settings so OEM battery savers do not terminate background uploads.
  2. When the app is killed or loses network, restarting the app or triggering background work automatically re-establishes the TDLib connection, preserves the selected channel ID in DataStore, and resumes pending transfers without requiring manual channel re-selection.
  3. Uploading images and videos via TDLib automatically generates JPEG thumbnails locally and attaches `InputThumbnail` so media previews render properly in Telegram chats and the in-app library.
  4. Encrypted Room database snapshots (`tele_vault.db` encrypted with Tink AEAD) are exported periodically to Telegram (Saved Messages or dedicated backup topic) via WorkManager, with a manual "Backup Now" option in Settings.
  5. Users logging in on a new device or importing an exported backup can use a dedicated Import Wizard to fetch/decrypt the cloud database, reconstruct original directory structures, and download files to their device matching original paths.

**Plans**: 3 plans

Plans:
- [x] 09-01: Battery Optimization Exemption Prompt & TDLib Auto-Reconnect with Channel Persistence
- [x] 09-02: Local Thumbnail Generation & Rich Previews for TDLib Uploads
- [x] 09-03: Encrypted Database Cloud Backup Engine & Multi-Device Directory Restore Wizard

