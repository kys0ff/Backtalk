# Test Plan — iRemindMe

## Current Test Suites (Phase 1 — 56/56 Unit Tests Passing Across 13 Suites)
- **Unit tests (`app/src/test/java/com/iremindme/app/`)**: JUnit 4, Mockito/MockK, Coroutines Test, Robolectric 4.17, Compose UI Test.
  - `data/local/Migration8To9Test.kt` (3 tests) & `Migration8To9EdgeCasesTest.kt` (4 tests): Validates v8 → v9 schema against exported `9.json`, `PRAGMA foreign_key_check`, indexes, default spaces, two-pass reply backfill, deduplicated media/voice attachments, `#hashtag` extraction, and reminder policies.
  - `presentation/navigation/AppRoutesTest.kt` (3 tests) & `NavigationAcceptanceTest.kt` (7 tests): Validates `@Serializable` route hierarchy, 4 top-level `NavigationBar` tabs, navigation flows, `SavedStateHandle` camera handoff, and absence of deleted Voyager/Lua/LAN-sync classes.
  - `presentation/theme/ThemeTokensTest.kt` (8 tests): Validates `IRemindMeTheme` Light/Dark/AMOLED schemes, `Shapes`, `Spacing`, `MotionTokens`, and `LocalReducedMotion`.
  - `presentation/viewmodel/MessagesViewModelTest.kt` (7 tests) & `Phase1RegressionTest.kt` (3 tests): Core viewmodel and Phase 1 regression coverage.
  - `domain/use_case/BackupUseCasesTest.kt` (4 tests), `CheckAppUpdateTest.kt` (3 tests, deterministic offline fetcher seam), `domain/model/MessageIdTest.kt` (2 tests), `logic/SearchAlgorithmTest.kt` (4 tests), `util/CryptoUtilsTest.kt` (2 tests), `util/DateFormatterTest.kt` (6 tests, pinned `UTC`/`US` locale).
- **Instrumented tests (`app/src/androidTest/java/com/iremindme/app/`)**:
  - `MigrationTest.kt`: Room `MigrationTestHelper` validating `migrate8To9` against `8.json` and `9.json` (`compileGithubDebugAndroidTestKotlin` verified).

## Planned Additions by Phase
- **Phase 2–3**: Attachment import/orphan/duplicate tests, FTS search accuracy, Space CRUD.
- **Phase 4**: Deterministic state-machine unit tests for adaptive resurfacing (6-deferral rule, critical item protection, DST/timezone changes, duplicate suppression, overdue reconciliation).
- **Phase 5**: AES-256-GCM round-trip, nonce uniqueness, tamper rejection, wrong-password rejection, truncated/corrupted backup recovery, recovery-envelope restore.
- **Phase 6**: Drive backup manifest verification, offline fallback, expired auth handling.
- **Phase 7**: Accessibility/font-scaling/TalkBack and adaptive layout checks.
