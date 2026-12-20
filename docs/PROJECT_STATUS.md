# Project Status — iRemindMe

- **Current Phase**: Phase 4 — Reminder engine (**Complete**)
- **Active Branch**: `dev` (Phase 0 `3683775`, Phase 1 `5970760`, Phase 2 `0706a74`, Phase 3 `7dc5a42`)
- **Remotes**: `origin` → `https://github.com/dheeraz101/Backtalk.git`, `upstream` → `https://github.com/kys0ff/Backtalk.git`

## Completed Work
### Phase 0–3 (Committed)
- Phase 0 (`3683775`): Repository audit, MIT license verification, baseline docs, `AGENTS.md`.
- Phase 1 (`5970760`): Rebranded to `iRemindMe` (`com.iremindme.app`), removed Voyager/Lua/LAN sync, Jetpack Navigation Compose (`Spaces`/`Review`/`Library`/`Settings`), Material 3 tokens & `IRemindMeTheme`, Room v9 schema + `MIGRATION_8_9`.
- Phase 2 (`0706a74`): Spaces & organization, conversation timeline, quick capture composer, full Markdown note editor, managed-storage attachments w/ SHA-256 deduplication & cancellation, expanded Share Sheet (`100/100` unit tests).
- Phase 3 (`7dc5a42`): Priorities (incl. `DORMANT`), tag management (rename/delete/counts), multi-field search & filter engine (`LibrarySearchFilter`), full Material 3 `LibraryScreen`, archive/trash/restore/permanent delete (`105/105` unit tests).

### Phase 4 — Reminder engine (This Commit)
- **Adaptive Resurfacing State Machine (`domain/reminder/ResurfacingStateMachine.kt`)**:
  - Deterministic state transitions for `KEEP`, `REMIND_LATER`, `MARK_REVIEWED`, `DISMISS_NOTIFICATION`, `DISABLE_REMINDERS`, and `CHANGE_PRIORITY`.
  - Tracks `deferralCount`, `reviewCount`, and `dismissalCount` separately.
  - Moves non-critical items to the dormant weekly review queue (`isDormant = true`, `priority = ItemPriority.DORMANT`, `+7 days`) after 6 qualifying deferrals.
  - Protects `ItemPriority.CRITICAL` items from automatic demotion by default.
  - Notification dismissals never reduce priority or trigger dormancy.
  - Emits immutable `ReviewEventEntity` audit records referencing `policyId`, `previousPriority`, `newPriority`, `scheduledForAt`, and `occurredAt`.
- **Reboot, Update & Clock Recovery (`BootReceiver.kt`, `AndroidManifest.xml`)**:
  - Expanded receiver filters to `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIMEZONE_CHANGED`, and `TIME_SET`.
  - Reschedules both legacy `scheduled_messages` and Room v9 enabled `reminder_policies`, scheduling overdue v9 reminders safely with a 60-second grace delay instead of dropping them.
- **Tests**: Added `ResurfacingStateMachineTest` (6 unit tests).

## Remaining Work
- Phases 5–8 per `docs/DEVELOPMENT_ROADMAP.md` (next: Phase 5 — Data security).

## Build & Test Results (Phase 4)
Command:
`$env:JAVA_HOME = "D:\Android\jbr"; $env:ANDROID_HOME = "D:\AndroidSDK"; cmd /c ".\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon --console=plain"`
- **`:app:assembleGithubDebug`**: **PASS**
- **`:app:testGithubDebugUnitTest`**: **111/111 tests passed across 22 suites** (`0` failed, `0` errors, `0` skipped)
- **`:app:compileGithubDebugAndroidTestKotlin`**: **PASS**

## Known Blockers
- None.

## Next Actionable Task
- Begin **Phase 5 — Data security**: threat model, versioned `AES-256-GCM` encryption replacing `AES/CBC/PKCS5Padding`, Android Keystore master key + user recovery envelope, and restore/tamper testing.
