# Test Plan — iRemindMe

## Existing Baseline Test Suites
- **Unit tests (`app/src/test/`)**: JUnit 4, Mockito/MockK, Coroutines Test, Koin Test, Robolectric 4.17, Compose UI Test (`runTest` + Robolectric rendering).
  - Covers `MessageId`, `Thread`, `BackupUseCases`, `CheckAppUpdate`, `SyncData`, `SearchAlgorithm`, Lua plugin engine/registry/mapper, ViewModel tests (`Messages`, `PluginOptions`, `ViewMode`), `CryptoUtils`, `DateFormatter`.
- **Instrumented tests (`app/src/androidTest/`)**:
  - `MigrationTest.kt` (Room migrations 1→8 using exported schemas).
  - `DocumentAppearanceInstrumentedTest.kt`.

## Planned Additions by Phase
- **Phase 1**: Schema migration tests from v8 → iRemindMe v9+.
- **Phase 2–3**: Attachment import/orphan/duplicate tests, FTS search accuracy, Space CRUD.
- **Phase 4**: Deterministic state-machine unit tests for adaptive resurfacing (6-deferral rule, critical item protection, DST/timezone changes, duplicate suppression, overdue reconciliation).
- **Phase 5**: AES-256-GCM round-trip, nonce uniqueness, tamper rejection, wrong-password rejection, truncated/corrupted backup recovery, recovery-envelope restore.
- **Phase 6**: Drive backup manifest verification, offline fallback, expired auth handling.
- **Phase 7**: Accessibility/font-scaling/TalkBack and adaptive layout checks.
