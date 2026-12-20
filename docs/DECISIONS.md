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

## ADR-007: Phase 2 Capture, Managed Storage, `FileProvider`, and Inline Attachment Token Architecture
- **Date**: 2026-12-20
- **Decision**:
  1. **Per-Space Pin & Reminder Defaults (`KEY_SPACE_SETTINGS_JSON`)**: Persist per-Space pin state and `SpaceReminderDefault` schedules as JSON under `AppPreferences.KEY_SPACE_SETTINGS_JSON` exposed via a reactive `StateFlow<String>` (`spaceSettingsFlow`) rather than altering the Room v9 schema (`9.json`).
  2. **`FileProvider` Authority & Paths**: Declare `androidx.core.content.FileProvider` in `AndroidManifest.xml` with `${applicationId}.provider` and `res/xml/file_paths.xml` exposing `<files-path name="files" path="." />` and `<cache-path name="cache" path="." />` for safe `ACTION_VIEW` external viewer grants (`AttachmentViewerLauncher`).
  3. **Streaming Managed Storage, Deduplication & Deferred Orphan Purge**: Copy imported `content://` and `file://` URIs through `filesDir/attachments/.tmp/<uuid>.part` with cancellable progress (`AttachmentImportState`), compute SHA-256 hashes for deduplication via `AttachmentDao.findBySha256`, check both `AttachmentDao` and `DraftDao` before deleting managed files (`deleteManagedFileIfOrphaned`), and defer physical file purging on timeline deletion (`deleteItems(..., deleteOrphanFiles = false)`) until the Undo window expires or is superseded.
  4. **Inline `attachment://<id>` Markdown Token Reconciliation**: Embed attachments inside Markdown bodies as `[name](attachment://<id>)` / `![name](attachment://<id>)`, strip tokens automatically when removing an attachment (`MarkdownFormatter.stripAttachmentToken`), strip `attachment://` tokens to human-readable labels in `plainText` for search/previews, and resolve tokens against `AttachmentModel` rows in `MarkdownReaderView`.
- **Rationale**: Keeping per-Space settings in `AppPreferences` avoids an unscheduled Room schema bump while keeping Space list queries reactive; staging through `.tmp/*.part` prevents partial-file corruption on cancellation/I/O failure; checking `DraftDao` and deferring purge on Undo prevents dangling references or lost attachments on Undo; and stable `attachment://<id>` tokens decouple Markdown note text from filesystem paths across deduplication and future backup/restore.
- **Trade-offs**: Space pin/default metadata lives outside SQLite until a future schema version or backup manifest consolidates it, and external `ACTION_VIEW` grants require `FileProvider` path alignment with `filesDir` and `cacheDir`.
