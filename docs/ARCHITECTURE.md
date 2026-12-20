# Architecture — iRemindMe

## Current Implementation (Phase 0 Baseline)
Single-module Android app (`:app`, package `off.kys.backtalk`), Kotlin + Jetpack Compose + MVVM.

- **Build**: Gradle 9.6.0, AGP 9.3.1, Kotlin 2.4.10, KSP 2.3.9, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 23`, core library desugaring enabled.
- **Flavors**: `github` (`IS_FDROID = false`) and `fdroid` (`IS_FDROID = true`).
- **DI**: Koin (`di/Module.kt`) wiring database, repositories, use cases, ViewModels, system helpers, and Lua plugin engine.
- **Navigation**: Voyager (`voyager-navigator`, `voyager-koin`, `voyager-transitions`). *(Target spec prefers Navigation Compose — evaluate migration vs retention in Phase 1.)*
- **Persistence**: Room 2.8.4 (`MessagesDatabase`, v8, `msgs_db`) with `exportSchema = true` and explicit migrations `1 -> 8`.
- **Preferences**: Custom `BacktalkPreferences` wrapper over `SharedPreferences`. *(Target spec prefers Jetpack DataStore.)*
- **Background work**: WorkManager 2.11.2 (`AutoExportWorker`, `ReminderWorker`, `UpdateWorker`) + `AlarmManager` (`AlarmScheduler`, `AlarmReceiver`, `BootReceiver`).
- **Media**: CameraX 1.6.1, Coil 2.7.0 (`compose`, `svg`, `gif`), custom `AudioRecorder`/`AudioPlayer`.
- **Extras in upstream**:
  - Local LAN sync (`sync/NsdHelper.kt`, `SyncSocketManager.kt`).
  - Sandboxed Lua plugin / view-mode engine (`plugin/`, `org.luaj:luaj-jse:3.0.1`).
  - Biometric app lock (`common/lock/`).

## Key Architectural Gaps vs Target Spec
- Single-timeline domain model (`MessageEntity`, `ScheduledMessageEntity`) has no Space, NoteContent, Attachment, Tag, ReminderPolicy, ReviewEvent, or Draft entities.
- No SQLite FTS index.
- Preferences use `SharedPreferences` instead of DataStore.
- Navigation uses Voyager instead of Navigation Compose.
- `CryptoUtils` uses unauthenticated `AES/CBC/PKCS5Padding` instead of `AES-256-GCM`.
- No Google Drive backup/restore integration.
- Package/applicationId is still `off.kys.backtalk` (to be renamed/migrated in Phase 1).
