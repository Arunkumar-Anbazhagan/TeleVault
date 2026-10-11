# TeleVault — Architectural Blueprint & Implementation Plan

TeleVault is a high-performance native Android application engineered in Kotlin and Jetpack Compose (Material 3 Expressive). It automates the ingestion, classification, and parallel uploading of photos, screenshots, and videos to Telegram supergroup forum topics using a pool of bot tokens, with end-to-end streaming encryption, rich metadata captions, and resilient backup facilities.

---

## 1. System Architecture & Design Principles

### 1.1 Architectural Pattern
- **Unidirectional Data Flow (UDF) & MVVM**:
  - UI emits user Intents/Events to ViewModels.
  - ViewModels update immutable `StateFlow<UiState>`.
  - Jetpack Compose renders states reactively.
- **Single Source of Truth (SSOT)**:
  - Local database (Room SQLite) acts as the authority for upload queue items, file hashes, routing rules, bot tokens, and topic thread IDs.
  - DataStore (Preferences) stores system settings, network constraints, template captions, and privacy toggles.
- **Zero-Memory Streaming I/O**:
  - File reading, SHA-256 calculation, AES-256-GCM encryption, and HTTP multipart uploads stream chunk-by-chunk through `InputStream` / `BufferedSource`. Files (up to 2 GB) are never loaded into RAM in whole.
- **Actor/Channel-based Worker Pool**:
  - A coroutine `Channel<UploadTask>` backed by bounded concurrency distributes jobs among an active pool of Telegram bots.
  - Independent rate limiters per bot (max 30 req/sec globally, 1 req/sec per chat topic) and automated HTTP 429 `retry_after` backoff.

```mermaid
flowchart TD
    subgraph Ingestion["1. Ingestion Layer"]
        MS[MediaStore Scanner] --> Scanner[Scan Coordinator]
        SAF[Storage Access Framework] --> Scanner
        CO[ContentObserver] --> Scanner
        Scanner --> Hash[Streaming SHA-256 Engine]
    end

    subgraph Decision["2. Classification & Routing"]
        Hash --> Dedupe{Known SHA-256?}
        Dedupe -- Yes --> Skip[Mark Synced / Skip]
        Dedupe -- No --> Rules[Rules Engine]
        Rules --> MLKit[On-Device ML Kit Fallback]
        MLKit --> TopicResolver[Topic & Forum Resolver]
    end

    subgraph State["3. Persistence"]
        TopicResolver --> Room[(Room Database Queue)]
    end

    subgraph Execution["4. Upload Pipeline"]
        Room --> WorkMgr[WorkManager / Foreground Service]
        WorkMgr --> BotPool[Multi-Bot Worker Pool]
        BotPool --> Crypto[Tink AES-256-GCM Streaming]
        Crypto --> OkHttp[OkHttp Streaming Multipart Client]
        OkHttp --> TG[Telegram Bot API Supergroup Topics]
    end
```

---

## 2. Multi-Module Project Structure

The project is structured into modular layers adhering to clean architecture separation of concerns:

```
TeleVault/
├── app/                          # Main Application entry, Hilt root, NavHost, MainActivity
├── core/
│   ├── common/                   # Core models, dispatchers, Result wrappers, Structured Logger
│   ├── database/                 # Room DB, Entities, DAOs, TypeConverters, Checkpoint/Vacuum
│   ├── datastore/                # Jetpack DataStore preferences, Settings repository
│   ├── crypto/                   # Google Tink Streaming AEAD, Keystore manager, Passphrase KDF
│   ├── telegram/                 # Telegram Bot API client, OkHttp streaming body, Rate limiters, Bot Pool
│   ├── media/                    # MediaStore & SAF scanning, SHA-256 streaming, EXIF, ContentObserver
│   ├── classifier/               # Regex/Glob rule matching engine, ML Kit labeling fallback
│   └── work/                     # WorkManager workers, Foreground Service, Progress notifications
└── feature/
    ├── onboarding/               # Setup wizard (Permissions, Group ID, Bot token test)
    ├── dashboard/                # Ingestion stats, sync speed, bot chips, quick toggles
    ├── folders/                  # Folder management, SAF picker, live rule tester
    ├── bots/                     # Bot pool manager, validation, rights inspection
    ├── queue/                    # Queue list, filters, retry, pause/resume, cancel
    ├── library/                  # Uploaded items gallery, metadata inspector, Telegram deep links
    ├── backups/                  # SQLite vacuum, cloud topic backup, restore wizard
    └── settings/                 # Caption template editor, live preview, network rules, theme
```

---

## 3. Storage & Android Permission Strategy

### 3.1 Permission Matrix across Android API Levels
| Capability | API 26–32 | API 33 (Tiramisu) | API 34+ (Upside Down Cake) |
|---|---|---|---|
| Photos & Screenshots | `READ_EXTERNAL_STORAGE` | `READ_MEDIA_IMAGES` | `READ_MEDIA_IMAGES`, `READ_MEDIA_VISUAL_USER_SELECTED` |
| Videos | `READ_EXTERNAL_STORAGE` | `READ_MEDIA_VIDEO` | `READ_MEDIA_VIDEO` |
| Arbitrary / Custom Folders | Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) with persisted URI permission | Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) with persisted URI permission | Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) with persisted URI permission |
| Upload Progress Notification | Not required at runtime | `POST_NOTIFICATIONS` | `POST_NOTIFICATIONS` |
| Background Service | `FOREGROUND_SERVICE` | `FOREGROUND_SERVICE` | `FOREGROUND_SERVICE_DATA_SYNC` |

### 3.2 Granular Access & Avoiding `MANAGE_EXTERNAL_STORAGE`
1. **Primary Ingestion via MediaStore**:
   - `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` and `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` provide performant, indexed access to DCIM, Camera, Screenshots, and WhatsApp Media folders without requiring broad storage access.
2. **Arbitrary Folders via SAF**:
   - For custom folders outside standard media directories, TeleVault triggers `Intent.ACTION_OPEN_DOCUMENT_TREE`.
   - On result, `contentResolver.takePersistableUriPermission(uri, flags)` ensures long-term access across device reboots.
   - `DocumentFile.fromTreeUri()` provides recursive traversal.
3. **`MANAGE_EXTERNAL_STORAGE` Policy & Defense**:
   - Google Play strictly rejects apps requesting `MANAGE_EXTERNAL_STORAGE` unless they are file managers or antivirus. TeleVault operates 100% reliably using MediaStore + SAF persisted tree URIs.
   - The onboarding screen documents this architecture clearly, reassuring the user of security and zero invasive permissions.
4. **Real-Time Detection**:
   - `ContentObserver` registers on `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` and `MediaStore.Video.Media.EXTERNAL_CONTENT_URI`.
   - Debounced triggers queue new media automatically when the "Auto-upload new files" setting is active.

---

## 4. Multi-Bot Parallel Upload Pipeline

### 4.1 Bot Pool & Token Lifecycle
- Bot tokens are stored securely in Keystore-backed DataStore/EncryptedSharedPreferences.
- **Verification on Entry**:
  - Calls `getMe`: verifies bot identity and username.
  - Calls `getChatMember(chat_id, bot_id)` / `getChatAdministrators(chat_id)`: validates permissions:
    - `can_post_messages` / `can_send_messages`
    - `can_manage_topics` (required to call `createForumTopic`)
    - `can_pin_messages` (required for automated backups)
- **Error Handling & Circuit Breaker**:
  - `401 Unauthorized` / `403 Forbidden`: Bot marked as `DISABLED_AUTH_ERROR`. Active tasks are reassigned to other healthy bots.
  - `429 Too Many Requests`: Extract `parameters.retry_after` (seconds) from the JSON response. Pause that specific bot worker for `retry_after + 1s` without affecting other workers.
  - Exponential backoff (1s, 2s, 4s, 8s, up to 60s) for transient network timeouts.

### 4.2 Rate Limiting
- Telegram Bot API enforces two main limits:
  1. Maximum ~30 messages per second globally per bot across all chats.
  2. Maximum 1 message per second to a single chat/topic to avoid spam blocks.
- TeleVault implements a per-bot token bucket rate limiter and a per-chat mutex queue to guarantee compliance.

### 4.3 Streaming OkHttp Request Body
- Telegram Bot API requires `multipart/form-data`.
- Instead of reading the entire file into a `ByteArray`, a custom `StreamingRequestBody` wraps `ContentResolver.openInputStream(uri)`.
- Emits chunks of 64 KB, reporting upload progress bytes to a coroutine Flow for real-time notification updates.

### 4.4 Large File & Custom Bot API Server
- Standard Telegram Bot API caps uploads at 50 MB.
- When a file exceeds 49.5 MB:
  - If a custom self-hosted Bot API server URL (`https://my-bot-server.example.com`) is configured, TeleVault routes requests to that endpoint (supporting files up to 2 GB).
  - Otherwise, marks the file as `FAILED_SIZE_LIMIT` with an informative warning in the UI advising the user to enable a local Bot API server or compress the file.

---

## 5. Classification & Rules Engine

### 5.1 Rule Matching Strategy
Every scanned file is evaluated against an ordered priority list of user-defined rules. A rule defines:
1. `pathPattern` (Regex or glob matching the folder path, e.g. `.*/Screenshots/Tech.*`).
2. `filenamePattern` (Glob or regex, e.g. `Screenshot_.*`, `IMG_.*_Instagram.*`).
3. `mimeType` (e.g. `image/png`, `video/mp4`, `image/*`).
4. `sourceApp` (extracted from Android MediaStore owner package when available, or path heuristics).
5. `dateRange` (min / max timestamp).
6. `sizeRange` (min / max bytes).
7. `destinationTopic` (Title of the Telegram forum topic, e.g. "Screenshots · Tech").
8. `isEncrypted` (Boolean override).
9. `destinationType` (`TELEGRAM_TOPIC` or `WHATSAPP_SHARE_SHEET`).

### 5.2 Topic Creation & Caching
- When a destination topic is determined:
  - Query Room database `TopicCacheEntity(topicName, supergroupId)` for existing `message_thread_id`.
  - If absent:
    - Invoke Telegram API `createForumTopic(chat_id, name = topicName)`.
    - Persist the returned `message_thread_id` into Room.
    - Future uploads to this topic use the cached ID directly.

### 5.3 On-Device ML Kit Fallback
- If no user rule matches and "Smart Tagging" is enabled:
  - On-device Google ML Kit `ImageLabeler` processes a downsampled bitmap.
  - Detects labels (e.g. `Document`, `Receipt`, `Food`, `Receipt`, `Text`, `Vehicle`).
  - Routes to topic `"Smart · " + topLabel` (confidence > 0.70).
  - 100% on-device inference; zero telemetry.

### 5.4 WhatsApp Share-Sheet Fallback
- WhatsApp Channels offer no public bot or posting API.
- A rule targeting WhatsApp generates a system `ACTION_SEND` Intent with the media URI and rich caption, letting the user manually pick WhatsApp.
- Clearly badged in the UI: *"WhatsApp destination uses system share sheet (no automated posting API exists; unofficial bots violate WhatsApp ToS)"*.

---

## 6. Rich Captions Engine

Captions strictly adhere to the required format in Telegram HTML parse mode (`max 1024 chars`, entities `< > &` escaped):

```html
📁 File:
{name}

📍 Path:
{path}

💾 Size: {size} · 🖼️ Res: {w}×{h}
━━━━━━━━━━━━━━━━━━
Date taken:
{dd.MM.yyyy HH:mm:ss}

Date added:
{dd.MM.yyyy HH:mm:ss}

━━━━━━━━━━━━━━━━━━
#{ext} #{topic} #{year} #{year_month}

━━━━━━━━━━━━━━━━━━
#device: {short id} ({manufacturer model})
#hash: {sha256}
```

### 6.1 Metadata Resolution Hierarchy
1. **Date Taken**:
   - Primary: `ExifInterface.TAG_DATETIME_ORIGINAL` / `TAG_DATETIME`.
   - Secondary: Regex timestamp extraction from filename (e.g. `Screenshot_20261012_025110.png` or `VID_20261012_...`).
   - Fallback: `MediaStore.MediaColumns.DATE_MODIFIED` / File mtime.
2. **Resolution**: `ExifInterface.TAG_IMAGE_WIDTH` / `TAG_IMAGE_LENGTH`, or `BitmapFactory.Options.outWidth/outHeight` with `inJustDecodeBounds = true`.
3. **Privacy Controls**:
   - Setting toggles: "Hide relative path" (displays filename only) and "Hide device ID".
4. **HTML Escaping**: All dynamic variables pass through `HtmlEscaper.escapeHtml()` to prevent broken entities from invalidating the Telegram API request.

---

## 7. Cryptographic Architecture (Google Tink)

### 7.1 Streaming AEAD (AES-256-GCM-HKDF-4KB)
- Telegram bot chats are standard cloud chats (not end-to-end encrypted).
- TeleVault integrates Google Tink `StreamingAead` with `AesGcmHkdfStreamingParameters`:
  - 256-bit encryption key.
  - HKDF-SHA256 key derivation.
  - 4096-byte ciphertext segments with authenticated sequence numbers and payload binding.
- Keys are wrapped and stored in Android Keystore (`AndroidKeysetManager`).
- Optional custom passphrase derives a secondary keyset using Argon2/scrypt.
- Encrypted files are uploaded with the `.enc` extension as raw binary documents.
- Includes a built-in "Decrypt and Save" flow with preview rendering in the Library tab.

---

## 8. Backup & Disaster Recovery Architecture

### 8.1 Local SQLite Backup
- Uses SQLite `VACUUM INTO ?` command on Room's underlying database instance or Room WAL checkpoint.
- Produces a consistent snapshot without blocking ongoing reads.
- Compresses to `.db.gz` with SHA-256 integrity validation and rotates the last $N$ (default: 5) copies.

### 8.2 Cloud Topic Backup
- TeleVault auto-creates a dedicated `"Backups"` forum topic in the supergroup.
- Uploads the compressed, timestamped, optionally encrypted backup database as a document.
- Calls `pinChatMessage(chat_id, message_id, disable_notification = true)`.
- Queries previous pinned backup record and calls `unpinChatMessage` to ensure only the latest backup remains pinned.
- Restore screen enables downloading the latest pinned backup or restoring from a local file.

---

## 9. Jetpack Compose UI & Material 3 Expressive

TeleVault implements an expressive, modern interface adhering to Android 15 / Material 3 guidelines:
- **Design Tokens**: Material 3 Expressive components, dynamic color (Material You), edge-to-edge layout (`enableEdgeToEdge()`), predictive back navigation.
- **Adaptive Layouts**: Support for phones, foldables, and tablets using `WindowWidthSizeClass`.
- **9 Core Screens**:
  1. `OnboardingScreen`: Permission explanations, supergroup setup guide, bot token tester.
  2. `DashboardScreen`: Upload progress ring, transfer speed, active bot chips, deduplication savings counter, dry-run switch.
  3. `FoldersScreen`: Folder cards with SAF picker, recursive depth, ignore rules, scan trigger, and interactive "Which topic would this file go to?" tester.
  4. `BotsScreen`: Bot health cards, rate limit status, admin rights badges (Post, Manage Topics, Pin), add/remove dialog.
  5. `QueueScreen`: Filterable queue (All, Pending, Uploading, Done, Failed), batch actions (Retry Failed, Pause, Resume, Clear Done).
  6. `LibraryScreen`: Responsive grid of uploaded media, preview thumbnails, rich caption viewer, "Open in Telegram" deep links, Decrypt action.
  7. `BackupsScreen`: Backup history, instant local backup, upload to Telegram backup topic, restore from local/cloud.
  8. `SettingsScreen`: Interactive caption template editor with live preview, encryption master key management, network constraints (Wi-Fi only, charging only), custom Bot API URL.
  9. `RuleEditorSheet/Screen`: Detailed rule builder (regex, MIME, date, size, destination topic).

---

## 10. Implementation Phases & Verification Strategy

| Phase | Description | Deliverables | Verification Strategy |
|---|---|---|---|
| **Phase 1** | Project Setup & Gradle Multi-Module Configuration | `settings.gradle.kts`, root `build.gradle.kts`, module build files, Gradle wrapper, Android SDK configuration | Clean build of empty modules with Gradle |
| **Phase 2** | Core Data, Common, Database, DataStore | Entities, Room DB, DAOs, TypeConverters, DataStore preferences, Repositories | Unit tests for Room DAOs, DataStore serialization |
| **Phase 3** | Core Crypto & Core Telegram | Tink Streaming AEAD, Keystore manager, OkHttp streaming client, Rate Limiter, Multi-Bot pool | Tink roundtrip encryption/decryption tests, MockWebServer Telegram API tests |
| **Phase 4** | Core Media & Classifier | MediaStore scanner, SAF tree scanner, Streaming SHA-256, EXIF parser, Rules engine, ML Kit fallback | Unit tests for rule matchers, EXIF extractor, SHA-256 dedupe |
| **Phase 5** | Core Work & Background Services | WorkManager `UploadWorker`, `UploadForegroundService`, Progress notification channel, ContentObserver | Service lifecycle & worker queue tests |
| **Phase 6** | UI & Jetpack Compose Screens | All 9 Material 3 Expressive screens, Navigation graph, ViewModels, Hilt injection | Compose UI unit tests, preview verification |
| **Phase 7** | Verification, Build, Documentation | Sample rules, README setup guide, Debug APK generation | Full `./gradlew assembleDebug test` verification |

---
*Ready to begin execution of Phase 1.*
