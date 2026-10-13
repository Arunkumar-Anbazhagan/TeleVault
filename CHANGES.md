# TeleVault Engineering Changes Log

## Task 1: Recents / Back Gesture Unusable While TeleVault is Open

### Root Cause Analysis: Confirmed vs. Ruled Out
1. **Confirmed Root Cause: Notification IPC Flooding & System UI Saturation during Uploads**
   - **Finding**: In `MultiBotUploadEngine.kt` and `UploadNotificationHelper.kt`, every single 64 KB streamed buffer chunk from OkHttp / TDLib was directly invoking `notificationManager.notify(NOTIFICATION_ID, notification)`. On high-speed uploads and multi-bot parallel streams, this resulted in hundreds to thousands of IPC Binder transactions per second directed at Android's `system_server` (`NotificationManagerService`).
   - **Impact**: SystemUI (which hosts Android's `EdgeBackGestureHandler`, `SystemGesturesPointerEventListener`, and `OverviewProxyService` for Recents/QuickStep swipe gestures) became starved of CPU/Binder resources, causing system edge-swipe back gestures and swipe-up to Recents to freeze, lag, or be completely dropped.
   - **Fix**: Implemented synchronized rate-limiting / throttling in `UploadNotificationHelper.updateProgress` with a minimum 500ms time gate between IPC notifications, while guaranteeing immediate dispatches for milestone states (0%, >=100%), pause status toggles, and file transitions.

2. **Confirmed Contributing Cause: Missing Predictive Back Callback & Activity SingleTop Launch Mode**
   - **Finding**: In `AndroidManifest.xml`, `MainActivity` lacked `android:launchMode="singleTop"`, and `<application>` lacked `android:enableOnBackInvokedCallback="true"`. On Android 13+ (API 33-35), absence of the predictive back contract causes system gesture navigation to fail to coordinate smoothly with Jetpack Navigation 2.8+ window transitions. Furthermore, the upload notification lacked a content `PendingIntent`, meaning user taps did not cleanly resume the activity.
   - **Fix**: Added `android:enableOnBackInvokedCallback="true"` to `<application>`, `android:launchMode="singleTop"` to `MainActivity`, and wired a decoupled `contentPendingIntent` in `UploadNotificationHelper`.

3. **Confirmed Contributing Cause: Unbounded Main-Thread List Association on Queue Updates**
   - **Finding**: In `QueueViewModel.kt`, combining Room flows (`queueDao.getAllFlow()`, `mediaFileDao.getAllFlow()`) executed map associations across the entire media database without explicit dispatcher offloading.
   - **Fix**: Added `.flowOn(Dispatchers.Default)` before `stateIn` to guarantee zero main-thread CPU churn during database emissions.

4. **Ruled Out Causes**:
   - `excludeFromRecents`, `autoRemoveFromRecents`, `noHistory`, custom `taskAffinity`: Verified absent from manifest.
   - `FLAG_SECURE`, `immersive` / `sticky immersive` mode, custom `SYSTEM_UI` flags: Ruled out; not present.
   - `setSystemGestureExclusionRects`: Ruled out; zero exclusion rects registered in codebase.
   - `SYSTEM_ALERT_WINDOW` or window overlays: Ruled out; none requested or created.
   - Rogue `BackHandler` / `OnBackPressedCallback`: Ruled out; no custom back callbacks swallowing edge swipes.
   - `foregroundServiceType`: Verified correct as `dataSync` matching `FOREGROUND_SERVICE_DATA_SYNC` manifest permission.
