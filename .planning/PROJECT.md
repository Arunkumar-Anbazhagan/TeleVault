# TeleVault

## What This Is

TeleVault is a high-performance native Android application engineered in Kotlin and Jetpack Compose (Material 3 Expressive). It automates the ingestion, classification, and parallel uploading of photos, screenshots, and videos to Telegram as personal cloud storage with zero-memory streaming I/O, end-to-end Tink AES-256-GCM encryption, rich metadata captions, and resilient backup facilities.

## Core Value

Zero-loss, privacy-first, automated backup and synchronization of personal device media to private Telegram storage without file size restrictions or network resolve failures.

## Requirements

### Validated

- [x] Multi-module clean architecture (`app`, `core:common`, `core:database`, `core:datastore`, `core:crypto`, `core:telegram`, `core:media`, `core:classifier`, `core:work`, `feature:*`)
- [x] MediaStore & Storage Access Framework (SAF) scoped storage media scanning with real-time ContentObserver
- [x] Streaming SHA-256 deduplication and Google Tink AES-256-GCM streaming encryption
- [x] Bot token pool manager with rate limiting and OkHttp streaming multipart uploads
- [x] Rules classification engine with regex/MIME/date/size matching and on-device ML Kit image labeling
- [x] Foreground Service & WorkManager upload pipeline with real-time notification progress
- [x] 9 Material 3 Expressive Jetpack Compose screens and navigation graph
- [x] Pinned cloud database backups to Telegram supergroup topic

### Active

- [ ] **Dual-Engine Architecture**: User can choose between **Bot API Mode** (Bot Token Pool + Supergroup Forum Topics) and **User Account Mode** (MTProto / TDLib via Telegram `api_id` and `api_hash`).
- [ ] **Bot API DNS Resilience**: Resolve `api.telegram.org` UnknownHostException errors via OkHttp custom DNS fallback (Cloudflare `1.1.1.1` & Google `8.8.8.8` DNS-over-HTTPS) and custom HTTP/SOCKS5 proxy support.
- [ ] **TDLib / MTProto Integration**: Full TDLib client integration (`com.github.tdlibx:td`) enabling direct connection to Telegram Data Centers with zero 50MB Bot API limit (up to 2GB standard, 4GB Premium) and no bot tokens needed.
- [ ] **User MTProto Authentication Flow**: In-app authentication using `api_id` + `api_hash`, phone number OTP login and QR code login, session persistence in encrypted storage.
- [ ] **Unified Upload Gateway & Selection UI**: Clean abstraction layer (`TelegramUploadEngine`) allowing WorkManager and Foreground Services to dispatch uploads transparently through the user's chosen mode, complete with mode toggle in Onboarding and Settings.

## Constraints

- **Platform**: Android 8.0+ (API 26+)
- **Architecture**: Kotlin Coroutines, Flow, Jetpack Compose Material 3, Hilt DI, Room SQLite, DataStore
- **Privacy & Security**: Zero telemetry, on-device encryption, user credentials stored only in Android Keystore / Encrypted Preferences

## Key Decisions

| Decision | Rationale | Outcome |
|----------|-----------|---------|
| Dual-Engine (Bot API vs MTProto) | Bot API is lightweight with no phone login; MTProto via TDLib lifts all 50MB file size limits and bypasses HTTP DNS resolve issues | Active |
| DNS-over-HTTPS (DoH) for Bot API | Fixes `api.telegram.org` resolve failures caused by ISP DNS blocking or mobile network timeouts | Active |
| TDLib AAR via JitPack (`tdlibx:td`) | Battle-tested precompiled MTProto engine used by TeleDrive and unofficial Telegram clients | Active |

---
*Last updated: 2026-10-12 after Phase 8 initiation*
