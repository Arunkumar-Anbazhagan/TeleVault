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
- [ ] **DNS-01**: OkHttpClient configured with custom resilient DNS resolver (System DNS with DoH fallback to Cloudflare `1.1.1.1` and Google `8.8.8.8`) to eliminate `UnknownHostException` / api.telegram.org resolve errors.
- [ ] **DNS-02**: In-app HTTP/SOCKS5 proxy settings configuration for users in network-restricted regions.
- [ ] **DNS-03**: Improved error diagnostics displaying network connectivity/DNS resolution status and retry suggestions.

### MTProto / TDLib Integration (TeleDrive Approach)
- [ ] **MTPROTO-01**: Add TDLib native client dependency (`com.github.tdlibx:td`) to Gradle build configuration.
- [ ] **MTPROTO-02**: Secure storage for user `api_id` and `api_hash` in Keystore-backed DataStore.
- [ ] **MTPROTO-03**: TDLib authentication workflow (Phone number input, auth code verification, 2FA cloud password, and QR code login support).
- [ ] **MTPROTO-04**: Direct MTProto streaming upload engine supporting files up to 2GB (4GB for Telegram Premium) with zero Bot API size limits.
- [ ] **MTPROTO-05**: Destination target resolution for MTProto mode: Private Channel or "Saved Messages" chat with topic/forum support where enabled.

### Dual-Engine User Choice & Upload Gateway
- [ ] **DUAL-01**: Connection mode selector in Onboarding and Settings allowing the user to select between "Bot Token Pool Mode" and "User Account (MTProto / TDLib) Mode".
- [ ] **DUAL-02**: Unified `TelegramUploadEngine` repository interface abstracting both upload pathways so queue workers execute transparently.
- [ ] **DUAL-03**: Dynamic UI adapting to selected mode (hiding bot pool settings when in MTProto mode; displaying account info, profile photo, and cloud storage destination).

## Traceability

| Requirement | Phase | Status |
|-------------|-------|--------|
| CORE-01 - CORE-07 | Phases 1–7 | Completed |
| DNS-01 | Phase 8 | Pending |
| DNS-02 | Phase 8 | Pending |
| DNS-03 | Phase 8 | Pending |
| MTPROTO-01 | Phase 8 | Pending |
| MTPROTO-02 | Phase 8 | Pending |
| MTPROTO-03 | Phase 8 | Pending |
| MTPROTO-04 | Phase 8 | Pending |
| MTPROTO-05 | Phase 8 | Pending |
| DUAL-01 | Phase 8 | Pending |
| DUAL-02 | Phase 8 | Pending |
| DUAL-03 | Phase 8 | Pending |

**Coverage:**
- v2 requirements: 11 total
- Mapped to phases: 11 (Phase 8)
- Unmapped: 0
