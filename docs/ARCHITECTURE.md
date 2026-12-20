# Architecture — iRemindMe

## Current Implementation (Phase 1 Baseline)
Single-module Android app (`:app`, package `com.iremindme.app`), Kotlin + Jetpack Compose + MVVM.

- **Build**: Gradle 9.6.0, AGP 9.3.1, Kotlin 2.4.10, KSP 2.3.9, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 23`, core library desugaring enabled.
- **Flavors**: `github` (`IS_FDROID = false`, changelog generated into `app/build/generated/changelogAssets/github/`) and `fdroid` (`IS_FDROID = true`, static `app/src/fdroid/assets/changelog.txt`).
- **DI**: Koin (`di/Module.kt`) wiring `MessagesDatabase`, all 13 DAOs (2 legacy + 11 v9), repositories (`MessagesRepository`, `BackupRepository`, `ChangelogRepository`, `MediaRepository`), domain use cases, ViewModels, and system helpers (`CaptionWordsRegistry`, `AudioPlayer`, `AppPreferences`, `DateFormatter`, `AppLockManager`, `AlarmScheduler`).
- **Navigation**: Jetpack Navigation Compose `2.9.8` (`presentation/navigation/AppRoutes.kt`, `AppNavHost.kt`, `AppBottomBar.kt`) using `@Serializable` type-safe routes, 4 primary `NavigationBar` tabs (`Spaces`, `Review`, `Library`, `Settings`), secondary destinations (`Onboarding`, `CameraCapture`, `ImagePreview`, `Changelog`, `License`, `Statistics`), and direct `BugScreen` crash overlay in `MainView`.
- **Theme**: Material 3 `IRemindMeTheme` (`presentation/theme/{Color,Type,Shape,Spacing,Theme}.kt`) with static Light/Dark, Dynamic Material You, AMOLED surface overrides, and `MotionTokens`/`LocalReducedMotion`.
- **Persistence**: Room 2.8.4 (`MessagesDatabase`, **v9**, `msgs_db`) with `exportSchema = true`, explicit migrations `1 -> 9` (`MIGRATION_8_9` non-destructive backfill), and `MessagesDatabase.seedCallback()` for default spaces.
- **Preferences**: `AppPreferences` wrapper over `SharedPreferences` (`"backtalk_settings"` file name preserved for Backtalk upgrade continuity; DataStore migration deferred).
- **Background work**: WorkManager 2.11.2 (`AutoExportWorker`, `ReminderWorker`, `UpdateWorker`) + `AlarmManager` (`AlarmScheduler`, `AlarmReceiver`, `BootReceiver`).
- **Media & Security**: CameraX 1.6.1, Coil 2.7.0 (`compose`, `svg`, `gif`), custom `AudioRecorder`/`AudioPlayer`, biometric app lock (`common/lock/`).
- **Removed in Phase 1**: Upstream Voyager navigation, Lua plugin/view-mode engine (`org.luaj:luaj-jse`), and LAN sync (`NsdHelper`, `SyncSocketManager`).

## Key Architectural Gaps Remaining (Phases 2–8)
- Repositories and UI still read/write legacy `MessageEntity` / `ScheduledMessageEntity` in Phase 1 until Phase 2–4 repository migration onto the v9 entities.
- No SQLite FTS virtual table yet (Phase 3).
- Preferences still use `SharedPreferences` instead of DataStore.
- `CryptoUtils` still uses unauthenticated `AES/CBC/PKCS5Padding` instead of `AES-256-GCM` (Phase 5).
- No Google Drive backup/restore integration yet (Phase 6).
