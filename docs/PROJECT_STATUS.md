# Project Status — iRemindMe

- **Current State**: **All Core Phases (0–8) & Post-Audit Expressive/Feature Upgrades Complete**
- **Active Branch**: `dev` (from `upstream` `kys0ff/Backtalk` `eb53361`)
- **Remotes**: `origin` → `https://github.com/dheeraz101/iRemindMe.git`, `upstream` → `https://github.com/kys0ff/Backtalk.git`

## Key Implemented Capabilities
- **Rebrand & Release Readiness**: Full rebrand to `iRemindMe` (`com.iremindme.app`) maintained by `Dheeraz`, `iremindme_settings` SharedPreferences w/ one-time migration from `backtalk_settings`, env-var-only `signingConfigs.release` (`IREMINDME_*`), MIT `LICENSE` + README attribution, `.github/` CI & templates, `CONTRIBUTING.md`, `SECURITY.md`, `PRIVACY.md`.
- **Material 3 Expressive (`1.5.0`) & Android 17+ (`compileSdk`/`targetSdk = 37`, `minSdk = 24`)**: `MaterialExpressiveTheme`, `MotionScheme.expressive()` (with `LocalReducedMotion` collapse), `NavigationSuiteScaffold` (`NavigationBar` / `NavigationRail` / `NavigationDrawer`), `ListDetailPaneScaffold` two-pane adaptive Spaces/Timeline (`AdaptiveSpacesDestination`), `ExpressiveComponents`, `AppHaptics`, predictive back, Jetpack Glance widgets (`QuickCaptureGlanceWidget`, `DueItemsGlanceWidget`), and `QuickCaptureTileService`.
- **Information Capture, Search & Organization**: Multi-space vault (`Inbox`, `Personal`, `Work`, `Projects`, `Learning`, `Hobbies` + custom), quick composer w/ drafts, Markdown note editor w/ undo/redo/autosave/reading mode, streaming managed-storage attachments w/ SHA-256 deduplication, PDF/video cached thumbnails (`AttachmentThumbnailGenerator`), checklist progress bars, per-space biometric lock keys (`AppLockManager`), `LibraryScreen`, and Room v10 SQLite FTS4 search (`MIGRATION_9_10`, `10.json`).
- **Adaptive Review & Notifications**: Full `ReviewScreen` (`Due`, `Overdue`, `Upcoming`, `Dormant` tabs, daily overdue digest banner, time-bucket section headers, priority accent dot, flexible snooze presets menu + custom picker, tap-to-open in Space Timeline with item highlight, Undo snackbar, batch review) backed by `ResurfacingStateMachine`, interactive notification actions (`ReminderActionReceiver`), and reboot/update/timezone/clock recovery (`BootReceiver`).
- **Messages Hub (WhatsApp & SMS)**: `MessagesHubScreen` backed by `MessagesHubViewModel` with `MessagingStyle` (`EXTRA_MESSAGES`) capture in `WhatsAppSmsNotificationListener`, `Threads / Flat list` conversation grouping, chat-bubble thread reader, filter chips (`All`, `Unsaved`, `Reminded`, `Codes`, `Links`), search bar w/ clear button, `ON_RESUME` notification-access refresh, Clear confirmation dialog, and delete Undo snackbar.
- **Room v12 & Vault Backup v4**: Retired legacy `messages` / `scheduled_messages` tables via `MIGRATION_11_12` (`12.json`) and upgraded `ExportBackup`/`ImportBackup` to `VaultBackupData` v4 (keeping backward-compatible v1–v3 JSON import).
- **Security, DataStore & Cloud Backup**: Versioned `AES-256-GCM` (`VaultCrypto`), Android Keystore master-key manager (`KeystoreMasterKeyManager`), cross-device `RecoveryEnvelopeCrypto`, `VaultPreferencesDataStore`, explicit `backup_rules.xml` & `data_extraction_rules.xml`, and `GoogleDriveAppDataClient` (`appDataFolder`, runtime OAuth token provider, offline-safe).

## Build & Test Results
Command:
`$env:JAVA_HOME = "D:\Android\jbr"; $env:ANDROID_HOME = "D:\AndroidSDK"; cmd /c ".\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin assembleGithubRelease --no-daemon --console=plain"`
- **`:app:assembleGithubDebug`**: **PASS**
- **`:app:testGithubDebugUnitTest`**: **PASS** (`129/129` tests across 30 suites; `0` failed, `0` errors, `0` skipped)
- **`:app:compileGithubDebugAndroidTestKotlin`**: **PASS**
- **`:app:minifyGithubReleaseWithR8` & `:app:lintVitalGithubRelease` & `:app:assembleGithubRelease`**: **PASS** (`GRADLE_EXIT_CODE=0`)

## Current Security Follow-up

- SQLCipher for Android Community is integrated as the Room open-helper, with a Keystore-wrapped random database key and an automatic verified-copy migration path. The original database is retained through schema, integrity, and Room validation; failures block vault access instead of falling back to plaintext.
- The Pixel 10a API 37 emulator passed instrumentation coverage for existing Room data migration/reopen, failed Room validation with source preservation, and missing-key fail-closed handling. The app startup and boot-receiver storage gate also ran without encryption failures.
- Managed attachments and cached document/video thumbnails use chunked AES-256-GCM with an Android Keystore-wrapped key. Startup verifies and migrates legacy managed files before the vault opens; image/audio/viewer, backup export/import, and attachment preview paths use decrypted content streams rather than reading ciphertext as plaintext. See [PRIVACY.md](../PRIVACY.md).
- The Pixel 10a API 37 emulator passed attachment tests for chunk-boundary random reads, empty files, ciphertext tampering, migration preservation, missing-key fail-closed behavior, and content-provider streaming, alongside the database migration suite.
- Latest validation: `.\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin connectedGithubDebugAndroidTest --no-daemon --console=plain` **PASS** (debug build, unit tests, Android-test compilation, and all 9 instrumentation tests). The data migration has not been applied to Dheeraz's personal installation; make a verified password-protected backup before updating that installation.

## Tiered Reminder Engine & Room v13 (Domain/Schema Slice)
- Implemented `ReminderTier` (`TODAY`, `THIS_WEEK`, `LATER`, `MONTHLY_REVIEW`), `TieredReminderScheduler` (DST/month-end safe `java.time`, bounded repeats, `couldNotFitReason`, quiet-hours check, bulk-apply preview excluding explicit overrides), `SpaceScheduleLearner` (on-device learning after 3 consistent choices with pause/reset/override), and `ResurfacingStateMachine.applyTiered(...)` (`REMIND_LATER` single-stage demotion, idempotent `MISSED_WINDOW_DEMOTION`, `KEEP_IN_LIBRARY`, `MARK_DONE`, `REOPEN_FROM_PAST`).
- Added Room v13 schema (`SpacePolicyEntity`, `SpacePolicyDao`, `MIGRATION_12_13`, exported `13.json`), `ItemStatus.PAST`, nullable/defaulted typed columns on `ReminderPolicyEntity`, and indexed nullable `idempotencyKey` on `ReviewEventEntity` with transactional dedup check in `ReminderPolicyDao`.
- Verified: full `assembleGithubDebug`, `compileGithubDebugAndroidTestKotlin`, and `174/174` unit tests pass (`173` passed in full run + `Migration9To10Test` updated for v13 and re-run **PASS**).

## Room v14 Schema & New Feature Modules (In Progress / Pending Unified Wiring & Verification)
- **Room v14 Schema (Implemented & Exported)**: `MessagesDatabase` bumped to `version = 14` with additive `MIGRATION_13_14` and exported `app/schemas/.../14.json`. Adds `message_rules`, `command_routes`, `recurring_payments`, `google_sync_links`, `google_sync_outbox`, corresponding DAOs (`MessageRuleDao`, `CommandRouteDao`, `RecurringPaymentDao`, `GoogleSyncDao`), and `captured_messages` columns (`isStarred`, `matchedRuleId`, `matchReason`, `commandTier`).
- **Encryption Formats (Implemented & Verified on Emulator)**: SQLCipher Community live DB encryption (Keystore-wrapped random 256-bit key, AES-256-CBC + HMAC-SHA512, fail-closed verified migration) and chunked AES-256-GCM managed attachments/thumbnails (`IRMA` v1 header, 64 KiB chunks, 12-byte nonce, 16-byte tag, header + chunk index AAD).
- **In-Flight Domain/UI Slices (Pending Unified DI/Navigation Wiring & Build/Test Pass)**:
  - *Message Rules & Live Commands*: Deterministic local `MessageRuleEngine` (exclusions override includes, priority order, 3 disabled example rules), opt-in live-only `P1`/`P2`/`P3` `MessageCommandParser`, configurable date-range `SmsInboxReader` import, and `WhatsAppSmsNotificationListener` integration.
  - *Optional Google Tasks & Calendar Sync*: `GoogleTasksClient` (`https://www.googleapis.com/auth/tasks`), `GoogleCalendarClient` (`https://www.googleapis.com/auth/calendar.events`), and offline-safe idempotent `GoogleSyncManager` outbox (payment details excluded by default; live OAuth client ID configuration still pending).
  - *Payments Renewal Tracker*: `RenewalScheduleCalculator`, `PaymentsViewModel`, and `PaymentsScreen` (local-only, card-number input guard).
  - *Compatibility Catalogue & Past Items*: `UpcomingAppsScreen` (honest status taxonomy: supported now / share-import only / planned / platform-limited) and `PastItemsScreen` + `PastItemsViewModel` (view/reopen `PAST` and `COMPLETED` items).
- **Pending Verification & Follow-up**:
  - Wire new routes, ViewModels, and domain services in `AppRoutes`, `AppNavHost`, and `di/Module.kt`.
  - Run a unified Gradle build and unit/instrumentation test pass after the parallel feature slices land.
  - Complete live-device Google OAuth audit and F-Droid vs Play Store `READ_SMS` policy gating.
