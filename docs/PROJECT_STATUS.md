# Project Status — iRemindMe

- **Current Phase**: Phase 8 — Release preparation (**Complete — All Phases 0–8 Verified**)
- **Active Branch**: `dev` (Phase 0 `3683775`, Phase 1 `5970760`, Phase 2 `0706a74`, Phase 3 `7dc5a42`, Phase 4 `be940ae`, Phase 5 `395671b`, Phase 6 `84e37df`, Phase 7 `697c6db`)
- **Remotes**: `origin` → `https://github.com/dheeraz101/Backtalk.git`, `upstream` → `https://github.com/kys0ff/Backtalk.git`

## Completed Phases (0–8)
- Phase 0 (`3683775`): Repository audit, MIT license verification, baseline docs, `AGENTS.md`.
- Phase 1 (`5970760`): Rebranded to `iRemindMe` (`com.iremindme.app`), removed Voyager/Lua/LAN sync, Jetpack Navigation Compose (`Spaces`/`Review`/`Library`/`Settings`), Material 3 tokens & `IRemindMeTheme`, Room v9 schema + `MIGRATION_8_9`.
- Phase 2 (`0706a74`): Spaces & organization, conversation timeline, quick capture composer, full Markdown note editor, managed-storage attachments w/ SHA-256 deduplication & cancellation, expanded Share Sheet.
- Phase 3 (`7dc5a42`): Priorities (incl. `DORMANT`), tag management (rename/delete/counts), multi-field search & filter engine (`LibrarySearchFilter`), full Material 3 `LibraryScreen`, archive/trash/restore/permanent delete.
- Phase 4 (`be940ae`): Adaptive resurfacing state machine (`ResurfacingStateMachine`) and reboot/update/timezone/clock recovery (`BootReceiver`, `AndroidManifest.xml`).
- Phase 5 (`395671b`): Versioned `AES-256-GCM` encryption (`VaultCrypto`, `IRMB` magic header + AAD + 210k PBKDF2-HMAC-SHA256) and tamper/round-trip unit tests (`VaultCryptoTest`).
- Phase 6 (`84e37df`): Offline-safe `DriveBackupClient`, `DriveBackupManifest`, `EncryptedBackupManifestBuilder`, `OfflineUnconfiguredDriveBackupClient`, and unit tests (no embedded OAuth secrets).
- Phase 7 (`697c6db`): Accessibility 48dp minimum touch targets in `LibraryScreen`.
- Phase 8 (This Commit): Full regression & release verification (`assembleGithubDebug`, `testGithubDebugUnitTest`, `compileGithubDebugAndroidTestKotlin`, `assembleGithubRelease` including R8 minification & `lintVitalGithubRelease`).

## Build & Test Results (Phase 8)
Command:
`$env:JAVA_HOME = "D:\Android\jbr"; $env:ANDROID_HOME = "D:\AndroidSDK"; cmd /c ".\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin assembleGithubRelease --no-daemon --console=plain"`
- **`:app:assembleGithubDebug`**: **PASS**
- **`:app:testGithubDebugUnitTest`**: **PASS** (`121/121` tests across 24 suites; `0` failed, `0` errors, `0` skipped)
- **`:app:compileGithubDebugAndroidTestKotlin`**: **PASS**
- **`:app:minifyGithubReleaseWithR8`**: **PASS**
- **`:app:lintVitalGithubRelease`**: **PASS**
- **`:app:assembleGithubRelease`**: **PASS** (unsigned release APK generated; no signing keys committed)

## Remaining / Release Notes
- Production signing keys and optional Google Drive OAuth client credentials are intentionally external and must be supplied by the maintainer before store publication.
