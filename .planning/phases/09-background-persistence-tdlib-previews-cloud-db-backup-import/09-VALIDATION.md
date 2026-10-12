---
phase: "09"
slug: "background-persistence-tdlib-previews-cloud-db-backup-import"
status: draft
nyquist_compliant: true
wave_0_complete: false
created: "2026-10-12"
---

# Phase 09 — Validation Strategy

> Per-phase validation contract for feedback sampling during execution.

---

## Test Infrastructure

| Property | Value |
|----------|-------|
| **Framework** | JUnit 4, Kotlin Coroutines Test, MockK, AndroidX Test |
| **Config file** | Gradle build files (`build.gradle.kts` across core and feature modules) |
| **Quick run command** | `./gradlew testDebugUnitTest` |
| **Full suite command** | `./gradlew testDebugUnitTest assembleDebug` |
| **Estimated runtime** | ~45 seconds |

---

## Sampling Rate

- **After every task commit:** Run `./gradlew testDebugUnitTest` on affected module
- **After every plan wave:** Run `./gradlew testDebugUnitTest`
- **Before `/gsd-verify-work`:** Full suite must be green
- **Max feedback latency:** 60 seconds

---

## Per-Task Verification Map

| Task ID | Plan | Wave | Requirement | Threat Ref | Secure Behavior | Test Type | Automated Command | File Exists | Status |
|---------|------|------|-------------|------------|-----------------|-----------|-------------------|-------------|--------|
| 09-01-01 | 01 | 1 | BATT-01 | T-09-01 | Permission & intent safe formatting | unit | `./gradlew :core:common:testDebugUnitTest --tests "com.televault.core.common.BatteryOptimizationHelperTest"` | ❌ W0 | ⬜ pending |
| 09-01-02 | 01 | 1 | PERSIST-01 | T-09-02 | Channel ID stored safely in Keystore/DataStore | unit | `./gradlew :core:data:testDebugUnitTest --tests "com.televault.core.data.datastore.TeleVaultPreferencesDataSourceTest"` | ✅ | ⬜ pending |
| 09-01-03 | 01 | 1 | PERSIST-01 | T-09-03 | Auto-reconnect TDLib client idempotency | unit | `./gradlew :core:telegram:testDebugUnitTest --tests "com.televault.core.telegram.TdLibClientManagerTest"` | ✅ | ⬜ pending |
| 09-02-01 | 02 | 1 | PREVIEW-01 | T-09-04 | Media preview bounds safe downsampling | unit | `./gradlew :core:media:testDebugUnitTest --tests "com.televault.core.media.preview.ThumbnailGeneratorTest"` | ❌ W0 | ⬜ pending |
| 09-02-02 | 02 | 1 | PREVIEW-01 | T-09-05 | InputThumbnail attached to TDLib documents | unit | `./gradlew :core:telegram:testDebugUnitTest --tests "com.televault.core.telegram.TdlibUploadEngineThumbnailTest"` | ❌ W0 | ⬜ pending |
| 09-03-01 | 03 | 1 | BACKUP-01 | T-09-06 | Atomic WAL checkpoint + Tink AEAD backup | unit | `./gradlew :core:work:testDebugUnitTest --tests "com.televault.core.work.backup.DatabaseBackupEncryptionTest"` | ❌ W0 | ⬜ pending |
| 09-03-02 | 03 | 1 | RESTORE-01 | T-09-07 | VFS directory hierarchy reconstruction | unit | `./gradlew :feature:backups:testDebugUnitTest --tests "com.televault.feature.backups.wizard.VfsDirectoryTreeTest"` | ❌ W0 | ⬜ pending |
| 09-03-03 | 03 | 2 | RESTORE-01 | T-09-08 | Import wizard merge conflict handling | unit | `./gradlew :feature:backups:testDebugUnitTest --tests "com.televault.feature.backups.wizard.RestoreMergeLogicTest"` | ❌ W0 | ⬜ pending |

*Status: ⬜ pending · ✅ green · ❌ red · ⚠️ flaky*

---

## Wave 0 Requirements

- [ ] `core/common/src/test/java/com/televault/core/common/BatteryOptimizationHelperTest.kt`
- [ ] `core/media/src/test/java/com/televault/core/media/preview/ThumbnailGeneratorTest.kt`
- [ ] `core/telegram/src/test/java/com/televault/core/telegram/TdlibUploadEngineThumbnailTest.kt`
- [ ] `core/work/src/test/java/com/televault/core/work/backup/DatabaseBackupEncryptionTest.kt`
- [ ] `feature/backups/src/test/java/com/televault/feature/backups/wizard/VfsDirectoryTreeTest.kt`
- [ ] `feature/backups/src/test/java/com/televault/feature/backups/wizard/RestoreMergeLogicTest.kt`

---

## Manual-Only Verifications

| Behavior | Requirement | Why Manual | Test Instructions |
|----------|-------------|------------|-------------------|
| Battery Exemption System Dialog | BATT-01 | Requires interaction with Android OS system intent | Tap battery card in Settings, verify system prompt appears, grant exemption, check status card updates to Unrestricted |
| Background Kill & Auto-Resume | PERSIST-01 | Involves OS process termination | Start MTProto upload queue, force stop app in system settings, relaunch app or trigger worker, confirm upload resumes without re-selecting channel |
| Telegram Client Media Thumbnail | PREVIEW-01 | Requires external Telegram client UI check | Upload video/photo via TDLib, inspect in official Telegram app on another device, verify inline thumbnail is visible |
| Multi-Device Folder Restoration | RESTORE-01 | Requires cross-device download to storage | Complete Import Wizard, restore folder, check physical filesystem using device Files app to confirm original directory structure |

---

## Validation Sign-Off

- [x] All tasks have `<automated>` verify or Wave 0 dependencies
- [x] Sampling continuity: no 3 consecutive tasks without automated verify
- [x] Wave 0 covers all MISSING references
- [x] No watch-mode flags
- [x] Feedback latency < 60s
- [x] `nyquist_compliant: true` set in frontmatter

**Approval:** approved 2026-10-12
