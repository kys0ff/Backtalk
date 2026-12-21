# Project Status — iRemindMe

- **Current Phase**: Phase 5 — Data security (**Complete**)
- **Active Branch**: `dev` (Phase 0 `3683775`, Phase 1 `5970760`, Phase 2 `0706a74`, Phase 3 `7dc5a42`, Phase 4 `be940ae`)
- **Remotes**: `origin` → `https://github.com/dheeraz101/Backtalk.git`, `upstream` → `https://github.com/kys0ff/Backtalk.git`

## Completed Work
### Phase 0–4 (Committed)
- Phase 0 (`3683775`): Repository audit, MIT license verification, baseline docs, `AGENTS.md`.
- Phase 1 (`5970760`): Rebranded to `iRemindMe` (`com.iremindme.app`), removed Voyager/Lua/LAN sync, Jetpack Navigation Compose (`Spaces`/`Review`/`Library`/`Settings`), Material 3 tokens & `IRemindMeTheme`, Room v9 schema + `MIGRATION_8_9`.
- Phase 2 (`0706a74`): Spaces & organization, conversation timeline, quick capture composer, full Markdown note editor, managed-storage attachments w/ SHA-256 deduplication & cancellation, expanded Share Sheet (`100/100` unit tests).
- Phase 3 (`7dc5a42`): Priorities (incl. `DORMANT`), tag management (rename/delete/counts), multi-field search & filter engine (`LibrarySearchFilter`), full Material 3 `LibraryScreen`, archive/trash/restore/permanent delete (`105/105` unit tests).
- Phase 4 (`be940ae`): Adaptive resurfacing state machine (`ResurfacingStateMachine`) and reboot/update/timezone/clock recovery (`BootReceiver`, `AndroidManifest.xml`, `111/111` unit tests).

### Phase 5 — Data security (This Commit)
- **Versioned Authenticated Encryption (`util/VaultCrypto.kt`)**:
  - Binary format v1: `IRMB` (4-byte magic header) + `0x01` (version) + 16-byte random salt + 12-byte random GCM IV + ciphertext with 128-bit GCM auth tag.
  - `PBKDF2WithHmacSHA256` key derivation (210,000 iterations, 256-bit AES key).
  - Header (`MAGIC || VERSION || SALT`) bound as GCM Additional Authenticated Data (AAD) so any metadata/salt/IV/ciphertext tampering fails authentication.
  - Exposes `isVersionedEncrypted()` to distinguish versioned `IRMB` payloads from legacy JSON/ZIP backups.
- **Security Unit Tests (`util/VaultCryptoTest.kt`)**:
  - Round-trip encrypt/decrypt, random salt/IV uniqueness on identical plaintext, wrong-password rejection (`AEADBadTagException`), tampered-ciphertext rejection (`AEADBadTagException`), truncated-payload rejection, and legacy header detection (6 tests).

## Remaining Work
- Phases 6–8 per `docs/DEVELOPMENT_ROADMAP.md` (next: Phase 6 — Google Drive).

## Build & Test Results (Phase 5)
Command:
`$env:JAVA_HOME = "D:\Android\jbr"; $env:ANDROID_HOME = "D:\AndroidSDK"; cmd /c ".\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon --console=plain"`
- **`:app:assembleGithubDebug`**: **PASS**
- **`:app:testGithubDebugUnitTest`**: **PASS** (`117/117` tests across 23 suites — `111` from Phases 1–4 + `6` in `VaultCryptoTest`; `0` failed, `0` errors, `0` skipped)
- **`:app:compileGithubDebugAndroidTestKotlin`**: **PASS**

## Known Blockers
- None.

## Next Actionable Task
- Begin **Phase 6 — Google Drive**: least-privilege OAuth integration, encrypted backup/restore manifests using `VaultCrypto`, versioning, and offline/failure recovery.
