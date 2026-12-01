# TeleVault 📱🔒☁️

**TeleVault** is a high-performance native Android application engineered in Kotlin, Jetpack Compose, and Material 3 Expressive. It scans directories of photos, screenshots, videos, and documents on the device, auto-classifies files based on configurable rules and on-device ML, and uploads them directly to Telegram supergroup forum topics using multiple bot tokens in parallel.

---

## 🌟 Key Features

- **Multi-Bot Parallel Worker Pool**: Add multiple Telegram bot tokens (`@BotFather`). Uploads run concurrently across bots using channel-based least-loaded scheduling, per-bot and per-chat rate limiting, automatic backoff on HTTP `429 Too Many Requests`, and graceful fault tolerance with token rotation.
- **Original Document Streaming**: Zero-memory streaming multipart upload via OkHttp (no full files buffered into RAM). Files can be sent as original lossless documents or with thumbnail/photo previews.
- **Auto-Classification & Forum Topic Routing**: Rule engine matches by folder path, filename glob pattern (`Screenshot_*`, `*Instagram*`), MIME type, source app, date range, or file size. Automatically creates forum topics (`createForumTopic`) on the Telegram supergroup if they don't already exist and caches `message_thread_id` values locally.
- **On-Device Smart Tagging**: Optional on-device ML Kit image labeling for tagging photos (receipts, memes, documents, food, code) without sending any image data off-device.
- **Rich Captions**: Formatted in Telegram HTML parse mode with accurate EXIF timestamps, filename regex fallbacks, device identifiers (`Build.MANUFACTURER`/`MODEL`), streaming SHA-256 hashes, and tags. Includes privacy toggles to redact device ID or absolute file paths.
- **Client-Side Streaming Encryption**: Optional client-side AES-256-GCM streaming AEAD powered by Google Tink. Keys are protected by the Android Keystore, with optional master passphrase derivation via PBKDF2. Files are uploaded as `.enc` binaries, decryptable on-demand within the app.
- **Robust SQLite Backups**: Scheduled WorkManager backups. Generates consistent local SQLite snapshots via `VACUUM INTO` and WAL checkpoints, compresses them, and uploads them to a dedicated Telegram "Backups" topic with automatic pinning (`pinChatMessage`) of the latest backup and unpinning of previous ones.
- **Full Offline State & WorkManager Resilience**: Room database tracks every pending, uploading, completed, and failed task. Survives process death and device reboots. Foreground service displays interactive notifications with pause/resume controls.
- **Modern Material 3 Expressive UI**: Adaptive design for phones, foldables, and tablets with dynamic theming (Material You), edge-to-edge support, predictive back navigation, and smooth animations.

---

## 🛠 Tech Stack & Architecture

- **Language & UI**: Kotlin 2.0.21, Jetpack Compose, Material 3 Expressive components, Compose Navigation (type-safe routes).
- **Architecture**: Clean Architecture + MVVM + Unidirectional Data Flow (UDF), 16 Gradle modules:
  - `:app` — Application entrypoint, `MainActivity`, Compose navigation host, theme.
  - `:core:common` — Dispatchers, `CaptionBuilder`, `StructuredLogger`.
  - `:core:data` — Room Database (`TeleVaultDatabase`), DAOs, Entities, DataStore preferences.
  - `:core:crypto` — Google Tink `StreamingAead` (AES256-GCM-HKDF-4KB), Keystore, passphrase derivation.
  - `:core:telegram` — `TelegramApiClient`, streaming multipart body, `BotRateLimiter`, `BotPoolManager`.
  - `:core:media` — Streaming SHA-256 `FileHashUtil`, `ExifMetadataExtractor`, `PreviewGenerator`, `MediaScanner` (MediaStore & SAF), `MediaContentObserver`.
  - `:core:classifier` — `RuleClassifier` with glob matching, `SmartTagger` (ML Kit).
  - `:core:work` — `MultiBotUploadEngine`, `UploadForegroundService`, `UploadWorker`, `ScheduledBackupWorker`.
  - `:feature:*` — 8 feature modules (`onboarding`, `dashboard`, `folders`, `bots`, `queue`, `library`, `backups`, `settings`).
- **Dependency Injection**: Hilt / Dagger.
- **Concurrency & Storage**: Kotlin Coroutines & Flow, Room SQLite with WAL checkpoints, Jetpack DataStore.
- **Networking & Media**: OkHttp 4 streaming, Coil 2, AndroidX ExifInterface.
- **Min SDK**: 26 (Android 8.0 Oreo), **Target SDK**: 35 (Android 15).

---

## 🚀 Telegram Supergroup Setup Guide

Follow these steps to prepare your Telegram supergroup and bots before running TeleVault:

### 1. Create One or More Telegram Bots
1. Open Telegram and search for [@BotFather](https://t.me/BotFather).
2. Send `/newbot` and follow the prompts to choose a display name and username (e.g. `TeleVault_Worker_1_bot`).
3. Copy the HTTP API token provided by BotFather (format: `123456789:ABCdefGhIJKlmNoPQRsTUVwxyZ`).
4. *(Optional but recommended)* Repeat to create 2 or 3 bots to benefit from multi-bot parallel streaming.

### 2. Create a Supergroup & Enable Topics
1. In Telegram, create a new **Group** (e.g. `My TeleVault Storage`).
2. Add all created bots to the group.
3. Open group settings:
   - On Android: Tap group header -> Edit (pencil icon) -> **Permissions** -> ensure bots have permission to send messages.
   - Tap **Topics** (or "Forums") and toggle it **ON**. (Note: If your group is small, Telegram might require converting it to a supergroup or having at least a few members/history enabled).
4. TeleVault requires topics to be enabled so it can automatically sort files into dedicated tabs like `Camera`, `Screenshots · Tech`, `WhatsApp`, etc.

### 3. Grant Administrator Rights to the Bots
In the group settings, go to **Administrators** -> tap each bot -> grant the following permissions:
- ✅ **Post Messages** / **Send Messages** (Upload files and thumbnails)
- ✅ **Manage Topics** (Allows TeleVault to auto-create topics using `createForumTopic`)
- ✅ **Pin Messages** (Allows TeleVault to rotate and pin the latest backup file in the Backups topic)
- ✅ **Delete Messages** (Optional, to clean up old messages if desired)

### 4. Find Your Supergroup Chat ID
Telegram supergroup IDs always start with `-100` (e.g., `-1001987654321`):
- **Method A (Easiest)**: Add [@RawDataBot](https://t.me/RawDataBot) or [@userinfobot](https://t.me/userinfobot) to the group. It will post a JSON message containing `"chat": { "id": -100xxxxxxxxxx }`. Copy that ID and remove the info bot.
- **Method B (Telegram Web)**: Open the supergroup in Telegram Web (web.telegram.org). The URL will look like `https://web.telegram.org/a/#-1001987654321`. The number including the `-100` prefix is your Chat ID.
- **Method C (In-App Verification)**: Enter the ID in TeleVault's Onboarding screen and tap **Test Connection**. TeleVault will execute a `getMe` call and send a test greeting directly to your supergroup!

---

## 📂 Pre-Seeded Classification & Routing Rules

TeleVault includes out-of-the-box routing rules that you can customize or extend in the **Folders & Rules** screen:

| Rule Name | Match Criteria | Destination Topic | Mode |
| :--- | :--- | :--- | :--- |
| **Screenshots · Tech** | Filename: `Screenshot_*`, Path: `*Screenshot*` | `Screenshots · Tech` | Document / Preview |
| **Camera** | Path: `*DCIM*`, MIME: `image/*`, `video/*` | `Camera` | Original Document |
| **WhatsApp Media** | Path: `*WhatsApp*`, `*com.whatsapp*` | `WhatsApp` | Original Document |
| **Documents & Receipts**| MIME: `application/pdf`, `*doc*`, `*sheet*` | `Documents` | Original Document |
| **Downloads** | Path: `*Download*` | `Downloads` | Original Document |
| **Fallback** | All unmatched files | `General` | Original Document |

> **Interactive Tester**: In the **Folders & Rules** tab, use the built-in *Rule Tester* to type any sample filename or path (e.g. `DCIM/Camera/IMG_20261012.jpg`) and verify which Telegram topic it will route to!

---

## 📝 Rich Caption Format

TeleVault auto-generates rich HTML-formatted captions (strictly conforming to Telegram Bot API's 1024-character document caption limit):

```html
📁 File:
IMG_20261012_153000.jpg

📍 Path:
/storage/emulated/0/DCIM/Camera/IMG_20261012_153000.jpg

💾 Size: 4.82 MB · 🖼️ Res: 4032×3024
━━━━━━━━━━━━━━━━━━
Date taken:
12.10.2026 15:30:00

Date added:
12.10.2026 15:35:12

━━━━━━━━━━━━━━━━━━
#jpg #Camera #2026 #2026_10

━━━━━━━━━━━━━━━━━━
#device: Pixel 8 Pro (Google Pixel 8 Pro)
#hash: e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
```

- **Timestamp Resolution**: EXIF `TAG_DATETIME_ORIGINAL` ➔ Filename timestamp regex (`yyyyMMdd_HHmmss`, etc.) ➔ File last modified time.
- **Privacy Controls**: Settings toggle allows instant redaction of absolute file paths or device identifiers.

---

## 🔒 Cryptography & Security

TeleVault provides zero-knowledge client-side encryption:
- **Cipher**: AES-256-GCM streaming AEAD powered by Google Tink (`StreamingAead`).
- **Keystore**: Cryptographic master keys are generated and held inside the hardware-backed Android Keystore.
- **Passphrase Protection**: Users can optionally supply a master passphrase, derived using PBKDF2 with 100,000 rounds and random salt.
- **Encrypted Uploads**: Encrypted files are given a `.enc` extension before upload to Telegram.
- **In-App Decryption**: Files can be downloaded from Telegram and decrypted directly inside TeleVault's Library view.

---

## 💾 Backups & Disaster Recovery

- **Scheduled Worker**: WorkManager schedules database backups every 6 hours (configurable) plus on-demand triggers.
- **Consistent Snapshots**: Executes SQLite WAL checkpoints followed by `VACUUM INTO` to ensure 100% database consistency without blocking concurrent uploads.
- **Telegram Cloud Pinning**: The compressed SQLite database is uploaded to a dedicated `Backups` topic. TeleVault automatically pins (`pinChatMessage`) the newest backup and unpins previous backups, providing instant disaster recovery from any device.

---

## 📦 Building & Installing the Debug APK

### Prerequisites
- JDK 17 or higher
- Android SDK 35 with build-tools 35.0.0
- Android device running Android 8.0 (API 26) or higher

### Build from Command Line
### Environment Configuration (.env)
Copy the `.env.example` template to `.env`:
```bash
cp .env.example .env
```
Configure your optional default bot token, supergroup chat ID, or custom API endpoint:
```ini
TELEGRAM_BOT_TOKEN=123456789:ABCdefGhIJKlmNoPQRsTUVwxyZ
TELEGRAM_SUPERGROUP_ID=-1001234567890
TELEGRAM_CUSTOM_API_URL=https://api.telegram.org
```

### Build from Command Line
```bash
# Clone the repository
git clone https://github.com/your-username/TeleVault.git
cd TeleVault

# Build the Debug APK
./gradlew assembleDebug

# Build the minified and shrunk release APKs
./gradlew assembleRelease
```

Release APKs are generated for `armeabi-v7a`, `arm64-v8a`, `x86`, and `x86_64`:
- `app/build/outputs/apk/release/app-armeabi-v7a-release.apk`
- `app/build/outputs/apk/release/app-arm64-v8a-release.apk`
- `app/build/outputs/apk/release/app-x86-release.apk`
- `app/build/outputs/apk/release/app-x86_64-release.apk`
- **Debug APK**: `app/build/outputs/apk/debug/app-debug.apk`

Release APKs are unsigned unless all of these environment variables are set: `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`. Never commit the keystore or its passwords.
When unsigned, Gradle adds `-unsigned` to each release APK filename.

### Install via ADB
Connect your Android device with USB debugging enabled, then run:
```bash
adb install -r app/build/outputs/apk/release/app-arm64-v8a-release-unsigned.apk
```
Choose the APK matching your device architecture; signed builds omit `-unsigned` from the filename.

---

## 🚀 GitHub Actions APK Builds and Releases

A GitHub Actions workflow at [`.github/workflows/release.yml`](.github/workflows/release.yml) runs tests and builds all four ABI APKs on every branch push. Download the APKs, `SHA256SUMS.txt`, and `SIGNING_CERTIFICATES.txt` from the workflow run's **Artifacts**.

To sign builds, add these repository Actions secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`. Encode the keystore file as Base64 for the first secret. Keep the keystore private and backed up; losing it prevents updates signed with that key. If signing secrets are absent, branch pushes still upload unsigned APKs and mark them as unsigned; tagged GitHub releases require signing secrets.

To release a new version of TeleVault:
1. Create and push a Git version tag (e.g., `v1.0.0`):
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
2. GitHub Actions will automatically:
   - Run the full unit test suite.
   - Compile and shrink the four ABI-specific APKs using R8.
   - Generate SHA-256 checksums and signing-certificate fingerprints.
   - Publish the APKs and metadata to a GitHub Release.

You can also trigger a release manually from the GitHub Actions tab via **Run workflow**.

---

## 🧪 Testing

TeleVault includes unit tests covering the core business logic, cryptographic roundtrips, rate limiting, and Telegram API client interactions:

```bash
# Run unit test suite
./gradlew test
```

### Test Coverage Highlights
- **`CaptionBuilderTest`**: Validates HTML entity escaping, tag sanitization, timestamp formatting, and privacy redaction.
- **`CryptoManagerTest`**: Verifies full streaming encryption/decryption roundtrips, chunk boundary integrity, and authentication tags.
- **`RuleClassifierTest`**: Tests glob pattern matching, priority ordering, and fallback routing.
- **`TelegramApiClientTest`**: Uses OkHttp `MockWebServer` to test `getMe`, `createForumTopic`, `pinChatMessage`, streaming multipart document upload, and exponential backoff on HTTP 429 `retry_after`.

---

## 📄 License

TeleVault is open-source software licensed under the [Apache License, Version 2.0](LICENSE).
