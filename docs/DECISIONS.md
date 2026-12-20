# Architectural Decisions — iRemindMe

## ADR-001: Fork `kys0ff/Backtalk` as Phase 0 Foundation
- **Date**: 2026-12-20
- **Decision**: Fork `kys0ff/Backtalk` (`origin`: `dheeraz101/Backtalk`, `upstream`: `kys0ff/Backtalk`) and build iRemindMe on top of it.
- **Rationale**: Actively maintained (latest push 2026-11-30), permissive MIT License, modern Kotlin/Compose/Room/Koin/WorkManager/CameraX stack, existing unit + migration test suites, biometric lock, self-chat timeline UI, voice notes, and `AlarmManager` scheduling.
- **Trade-offs**: Backtalk uses Voyager (not Navigation Compose), `SharedPreferences` (not DataStore), `AES/CBC/PKCS5Padding` (must upgrade to `AES-256-GCM`), and includes a Lua plugin engine + LAN sync that should be reviewed for pruning/isolation in Phase 1.

## ADR-002: Preserve MIT License & Upstream Remote
- **Date**: 2026-12-20
- **Decision**: Retain `LICENSE` (MIT, Copyright © 2026 kys0ff) and keep `upstream` pointing to `kys0ff/Backtalk`. Create a dedicated development branch before making source modifications.

## ADR-003: Migrate Navigation to Jetpack Navigation Compose with Type-Safe `@Serializable` Routes
- **Date**: 2026-12-20
- **Decision**: Remove Voyager (`voyager-navigator`, `voyager-koin`, `voyager-transitions`) and adopt `androidx.navigation:navigation-compose` (`2.9.8`) with `@Serializable` `Route` contracts (`AppRoutes.kt`, `AppNavHost.kt`, `AppBottomBar.kt`) and 4 primary `NavigationBar` destinations (`Spaces`, `Review`, `Library`, `Settings`).
- **Rationale**: Official Jetpack navigation stack, compile-time type-safe route serialization, first-class state saving/restoration across bottom tabs, and clean `SavedStateHandle` handoff for camera capture. Render `BugScreen` directly in `MainView` when `crashData != null` to avoid stuffing arbitrary crash stacktraces into navigation `Bundle`s.
- **Trade-offs**: Secondary flows refactored from imperative `Navigator.push` calls to explicit navigation callbacks.

## ADR-004: Remove Upstream Lua Plugin Engine and LAN Sync
- **Date**: 2026-12-20
- **Decision**: Remove the Lua view-mode engine (`org.luaj:luaj-jse`, `plugin/**`, plugin UI/ViewModels/tests/ProGuard rules) and LAN sync (`sync/**`, `SyncRepository*`, `SyncData*`, `SyncViewModel`, `SyncScreen`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`).
- **Rationale**: iRemindMe's target architecture centers on structured offline-first capture, adaptive reminders, and Google Drive encrypted backups rather than custom Lua view modes or local-network socket sync. Removing both subsystems shrinks APK/dependency surface, eliminates unnecessary Wi-Fi/multicast permissions, and simplifies Koin DI (`Module.kt`).
- **Trade-offs**: Upstream Lua view modes and LAN device pairing are not carried forward; future backups/sync will use Google Drive (Phase 6).

## ADR-005: Additive Room v9 Vault Schema with Non-Destructive `MIGRATION_8_9`
- **Date**: 2026-12-20
- **Decision**: Upgrade `MessagesDatabase` (`msgs_db`) from version 8 to **version 9** (`exportSchema = true`), introducing all 11 conceptual entities (`SpaceEntity`, `InformationItemEntity`, `NoteContentEntity`, `AttachmentEntity`, `TagEntity`, `ItemTagEntity`, `ReminderPolicyEntity`, `ReviewEventEntity`, `DraftEntity`, `BackupManifestEntity`, `SyncStateEntity`), `@Upsert`/`@Transaction` DAOs, and a Kotlin cursor-based `MIGRATION_8_9` while retaining legacy `messages` and `scheduled_messages` tables during Phase 1.
- **Rationale**: Retaining legacy tables keeps existing Phase 1 capture/reminder/backup flows stable without regressions while Phases 2–5 migrate repositories incrementally. Using Kotlin cursor iteration + two-pass self-referential `replyToItemId` backfill guarantees compatibility down to `minSdk = 23` SQLite (no `json_each` or SQL regex required) and prevents foreign-key failures on out-of-order or orphaned replies.
- **Trade-offs**: Temporary dual-table footprint in `msgs_db` until legacy tables are retired in a later phase.

## ADR-006: `AppPreferences` Key Continuity and Static/Dynamic `IRemindMeTheme` Tokens
- **Date**: 2026-12-20
- **Decision**: Rename `BacktalkPreferences` to `AppPreferences` while keeping the `"backtalk_settings"` `SharedPreferences` file name (deferring DataStore migration); formalize `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt` (`MotionTokens` + `LocalReducedMotion`), and `IRemindMeTheme` without `animateColorAsState` token wrappers.
- **Rationale**: Preserves existing user settings seamlessly across upgrades from Backtalk, eliminates 35+ per-frame `ColorScheme` animations on theme changes, and respects `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` reduced-motion accessibility preferences.
