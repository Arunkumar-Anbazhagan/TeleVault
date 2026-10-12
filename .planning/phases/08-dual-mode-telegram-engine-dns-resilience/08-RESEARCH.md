# Phase 8: Dual-Mode Telegram Engine & DNS Resilience - Research

**Researched:** 2026-10-12
**Domain:** Android Networking, Telegram Bot API (HTTP Multipart), Telegram MTProto / TDLib, Jetpack Compose UI
**Confidence:** HIGH

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions
- **Fix Telegram API Resolve Error**: The existing Bot API upload pipeline fails when the device/network cannot resolve `api.telegram.org` (UnknownHostException). Must fix Bot API DNS resolution by implementing resilient DNS with DoH fallback (Cloudflare & Google) and proxy support.
- **Implement TeleDrive-style Approach**: Implement Telegram MTProto user client using `api_id` and `api_hash` inspired by [Mahmud0808/TeleDrive](https://github.com/Mahmud0808/TeleDrive).
- **User Choice**: In Onboarding and Settings, the user can choose how they want to proceed (Bot Token Pool vs User MTProto Account).
- **Zero Limits in User Account Mode**: If the user chooses `api_id` and `api_hash` without bot tokens, uploads must have no Bot API restrictions (uploading files up to 2GB standard, 4GB for Telegram Premium directly to personal channel or Saved Messages).

### the agent's Discretion
- Library selection for MTProto: Use prebuilt TDLib AAR (`com.github.tdlibx:td:1.8.56` via JitPack) as proven in TeleDrive.
- OkHttp DoH implementation: Use `okhttp3.dnsoverhttps.DnsOverHttps` or custom DNS resolver chained with system DNS.
- Storage targets: Private channel or Saved Messages chat.
- UI design: Material 3 Expressive cards for engine selection with clear indicator badges.
</user_constraints>

<architectural_responsibility_map>
## Architectural Responsibility Map

| Capability | Primary Tier | Secondary Tier | Rationale |
|------------|-------------|----------------|-----------|
| DNS Resolution & OkHttp DoH | `core:telegram` / `client` | `core:datastore` | Network layer owns OkHttp DNS configuration and fallback mechanism |
| TDLib Lifecycle & Auth Manager | `core:telegram` / `tdlib` | `core:crypto` | Native TDLib initialization, Keystore-backed database encryption key |
| MTProto File Streaming & Target Resolver | `core:telegram` / `tdlib` | `core:media` | Direct MTProto document messaging to Telegram DC servers |
| Dual-Engine Upload Gateway | `core:telegram` / `gateway` | `core:work` | Common abstraction contract (`TelegramUploadEngine`) consumed by background workers |
| Connection Mode Selector & Auth UI | `feature:onboarding`, `feature:settings` | `core:datastore` | Material 3 UI for mode toggle, phone/QR auth, channel selection |
</architectural_responsibility_map>

<research_summary>
## Summary

Investigation of TeleVault's upload errors revealed that `TelegramApiClient.kt` relies on default OkHttp `Dns.SYSTEM`. When cellular carriers or regional ISPs hijack, throttle, or fail to resolve `api.telegram.org`, `java.net.UnknownHostException` is thrown. Additionally, Telegram's Bot API enforces an unyielding 50MB file size ceiling for cloud bots, leading to upload failures on videos or high-resolution photos.

To solve both issues permanently, TeleVault implements a **Dual-Engine Architecture**:
1. **Engine 1: Resilient Bot API**: Enhances `OkHttpClient` with `ResilientDns`, attempting system DNS before failing over to Cloudflare (`1.1.1.1`) and Google (`8.8.8.8`) DNS-over-HTTPS (DoH), coupled with configurable HTTP/SOCKS5 proxy support.
2. **Engine 2: MTProto User Account (TeleDrive-style)**: Integrates TDLib (`tdlibx:td`), enabling authentication using the user's `api_id` and `api_hash` via phone OTP or QR code. Uploads communicate directly with Telegram Data Centers (DCs) over MTProto TCP/HTTP, bypassing `api.telegram.org` entirely, eliminating the 50MB limit (up to 2GB/4GB), and utilizing user private channels or Saved Messages.

**Primary recommendation:** Build a unified `TelegramUploadEngine` gateway interface, fix OkHttp DNS with DoH in the Bot engine, and integrate TDLib with a clean Compose authentication flow.
</research_summary>

<standard_stack>
## Standard Stack

### Core
| Library | Version | Purpose | Why Standard |
|---------|---------|---------|--------------|
| `com.github.tdlibx:td` | `1.8.56` | Telegram Database Library (TDLib) prebuilt for Android | Official Telegram core library with prebuilt native binaries for Android arm64/v7a/x86; same as used by TeleDrive |
| `com.squareup.okhttp3:okhttp-dnsoverhttps` | `4.12.0` | DNS-over-HTTPS implementation for OkHttp | Secure, encrypted DNS querying to Cloudflare/Google when system DNS fails |
| `androidx.datastore:datastore-preferences` | Current | Encrypted storage of `api_id`, `api_hash`, connection mode | Existing SSOT in TeleVault for preferences |

### Alternatives Considered
| Instead of | Could Use | Tradeoff |
|------------|-----------|----------|
| `com.github.tdlibx:td` | Manual TDLib C++ JNI compilation | Extremely slow to compile (hours), requires extensive C++ toolchain; prebuilt AAR is identical and immediate |
| OkHttp DoH | Custom UDP DNS client | DoH traverses firewalls and ISP DNS blockers over HTTPS (port 443), whereas raw UDP port 53 is easily blocked |
</standard_stack>

<architecture_patterns>
## Architecture Patterns

```mermaid
flowchart TD
    subgraph UI["UI Layer"]
        Onboarding[Onboarding Mode Selector]
        Settings[Settings Connection Screen]
        AuthSheet[TDLib Phone / QR Login Sheet]
    end

    subgraph Config["Configuration & State"]
        DataStore[(DataStore Preferences)]
        Keystore[Android Keystore]
    end

    subgraph Gateway["Telegram Upload Gateway"]
        UnifiedEngine[TelegramUploadGateway]
    end

    subgraph BotEngine["Engine A: Bot API (HTTP)"]
        OkHttp[OkHttpClient + ResilientDns DoH]
        BotPool[BotPoolManager]
        BotAPI[Telegram Bot API: 50MB limit]
    end

    subgraph MTProtoEngine["Engine B: User Account (MTProto)"]
        TDLibMgr[TdLibManager]
        NativeTDLib[TDLib Native AAR]
        MTProtoDC[Telegram MTProto DCs: 2GB-4GB limit]
    end

    UI --> DataStore
    UnifiedEngine --> DataStore
    UnifiedEngine --> BotEngine
    UnifiedEngine --> MTProtoEngine
    BotEngine --> BotAPI
    MTProtoEngine --> MTProtoDC
```

### Authentication Lifecycle for TDLib:
1. `TdApi.SetTdlibParameters`: pass database directory, use_message_database = true, use_chat_info_database = true, api_id, api_hash, device_model = "Android", system_version = Build.VERSION.RELEASE.
2. `TdApi.CheckDatabaseEncryptionKey`: pass key from Keystore.
3. Observe `UpdateAuthorizationState`:
   - `AuthorizationStateWaitPhoneNumber` -> call `SetAuthenticationPhoneNumber(phone)`
   - `AuthorizationStateWaitCode` -> call `CheckAuthenticationCode(code)`
   - `AuthorizationStateWaitPassword` -> call `CheckAuthenticationPassword(password)`
   - `AuthorizationStateWaitOtherDeviceConfirmation` -> read QR link and render QR code in Compose
   - `AuthorizationStateReady` -> update status to LOGGED_IN, fetch `GetMe`, display username & avatar.
</architecture_patterns>

<verification_strategy>
## Verification Strategy

1. **Bot API DNS Resilience**:
   - Unit test `ResilientDns` with mock system DNS failure to ensure automatic failover to DoH.
   - Test OkHttp connectivity to Telegram Bot API with simulated DNS timeouts.
2. **TDLib Integration**:
   - Verify Gradle build resolves `com.github.tdlibx:td:1.8.56` via JitPack.
   - Verify initialization of TDLib native library without `UnsatisfiedLinkError`.
   - Unit test `TdLibAuthManager` state machine transitions.
3. **Dual-Engine Upload Gateway**:
   - Verify `TelegramUploadGateway` routes upload tasks correctly based on `DataStore` setting.
   - Verify file upload progress callbacks stream properly in both modes.
4. **End-to-End Build**:
   - Run `./gradlew assembleDebug test` to ensure clean compilation across all modules.
</verification_strategy>
