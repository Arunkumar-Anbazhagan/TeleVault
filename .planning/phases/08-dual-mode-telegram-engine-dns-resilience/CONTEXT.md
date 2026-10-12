# Phase 8: Dual-Mode Telegram Engine & DNS Resilience — Context

## User Problem Statement
1. **Bot Uploads Issue**: When uploading files via Telegram Bot API, user encounters Telegram API resolve errors (`java.net.UnknownHostException: No internet connection or cannot resolve api.telegram.org`), caused by device/ISP DNS failures or blocking of `api.telegram.org`.
2. **New Approach (TeleDrive-style)**: User wants an alternative approach using Telegram App ID and Hash (`api_id` and `api_hash`), modeled after [TeleDrive](https://github.com/Mahmud0808/TeleDrive).
3. **User Choice**: The user must be given a clear choice in the app (Onboarding & Settings) on how they want to proceed:
   - **Mode A: Bot Token Pool Mode**: Uses bot tokens from @BotFather + supergroup forum topics. Lightweight setup, no phone number needed, but subject to Telegram's 50MB Bot API file size limits.
   - **Mode B: Telegram User Account (MTProto / TDLib) Mode**: Uses `api_id` and `api_hash` from my.telegram.org. User logs in with phone number/OTP or QR code. **Zero file size limits** (up to 2GB per file, or 4GB for Telegram Premium) and direct MTProto connection to Telegram DC IP addresses, avoiding `api.telegram.org` HTTP domain resolve errors entirely.

## Technical Architecture Decisions

### 1. Bot Upload DNS Resolution Fix
- **OkHttp Custom DNS with DoH Fallback**:
  - Implement custom `ResilientDns : Dns` in OkHttpClient.
  - Tries standard Android system DNS first.
  - If system DNS throws `UnknownHostException` or times out, immediately falls back to DNS-over-HTTPS (DoH) via Cloudflare (`https://cloudflare-dns.com/dns-query` / `1.1.1.1`) and Google (`https://dns.google/dns-query` / `8.8.8.8`).
  - Caches successfully resolved IP addresses in-memory.
- **Proxy Configuration**:
  - Add optional HTTP/SOCKS5 proxy settings in `SettingsRepository` and `OkHttpClient` builder for users in regions where Telegram is completely blocked.
- **Upload Timeout Tuning**:
  - Increase read/write/call timeouts in OkHttpClient for multi-megabyte streaming multipart uploads to avoid spurious disconnects.

### 2. MTProto / TDLib Integration (TeleDrive Approach)
- **Dependency**:
  - Add `com.github.tdlibx:td:1.8.56` (or latest stable AAR) via JitPack in `core/telegram/build.gradle.kts`.
- **TDLib Session Manager**:
  - Initialize TDLib (`TdApi`) with application directory, database encryption key (derived via Android Keystore), system language, device model, and user's `api_id` and `api_hash`.
  - Handle TDLib authorization lifecycle:
    - `authorizationStateWaitTdlibParameters` -> send parameters
    - `authorizationStateWaitPhoneNumber` -> prompt phone number
    - `authorizationStateWaitCode` -> prompt OTP code sent to Telegram
    - `authorizationStateWaitPassword` -> prompt 2FA cloud password if set
    - `authorizationStateWaitOtherDeviceConfirmation` -> QR code login display
    - `authorizationStateReady` -> authenticated
- **Storage Target**:
  - In User Account mode, destination can be a dedicated Private Channel (created or selected by the user, e.g., "TeleVault Cloud") or user's "Saved Messages" (`me`), with forum topic support if channel has topics enabled.
- **No Limit Upload Engine**:
  - Utilize TDLib's native streaming file upload (`TdApi.SendMessage` with `InputMessageDocument`), which streams large files (up to 2GB / 4GB) in chunks directly to Telegram's MTProto Data Centers.

### 3. Dual-Engine Upload Gateway
- **Interface**:
  - Define `TelegramUploadEngine`:
    - `suspend fun uploadFile(task: UploadTask, onProgress: (Long, Long) -> Unit): AppResult<UploadResult>`
    - `suspend fun testConnection(): AppResult<ConnectionStatus>`
- **Implementations**:
  - `BotApiUploadEngine`: Delegates to `TelegramApiClient`, `BotPoolManager`, and forum topics.
  - `TdlibUploadEngine`: Delegates to TDLib client and channel/chat targets.
- **Gateway**:
  - `TelegramUploadGateway`: Injected into `UploadWorker` and `UploadForegroundService`. Queries `DataStore` for `ActiveConnectionMode` and routes upload jobs to the selected engine.

### 4. UI & Flow
- **OnboardingScreen**:
  - Add "Choose Connection Method" screen:
    - Card 1: "Telegram Bot Mode" (Quick setup with bot tokens, 50MB limit)
    - Card 2: "User Account (MTProto) Mode" (Login with Telegram account, No limits up to 2GB/4GB)
- **SettingsScreen**:
  - Add Connection Mode switcher section:
    - Switch active mode.
    - If Bot Mode: configure bot pool, supergroup ID, DoH DNS toggle, proxy settings.
    - If MTProto Mode: configure `api_id`/`api_hash`, account status (name, phone, avatar), logout button, target channel selector.
- **DashboardScreen**:
  - Display active mode badge ("Bot Pool (N bots active)" vs "MTProto Account (@username)").
