# Project Status — iRemindMe

- **Current Phase**: Phase 2 — Information capture (**Complete**)
- **Active Branch**: `dev` (branched from `master` at upstream commit `eb53361`; Phase 1 at `5970760`)
- **Remotes**: `origin` → `https://github.com/dheeraz101/Backtalk.git`, `upstream` → `https://github.com/kys0ff/Backtalk.git`

## Completed Work
### Phase 0 & Phase 1 (Committed)
- Phase 0 (`3683775`): Repository audit, MIT license verification, baseline docs, `AGENTS.md`.
- Phase 1 (`5970760`): Rebranded to `iRemindMe` (`com.iremindme.app`), removed Voyager/Lua/LAN sync, migrated to Jetpack Navigation Compose (`Spaces`, `Review`, `Library`, `Settings`), formalized Material 3 tokens & `IRemindMeTheme`, upgraded Room `msgs_db` to v9 with all 11 entities & non-destructive `MIGRATION_8_9`, fixed `DateFormatterTest` timezone pinning, stabilized Gradle asset tasks.

### Phase 2 — Information capture (This Commit)
- **R1 — Spaces & Organization**:
  - Default spaces (`Inbox`, `Personal`, `Work`, `Projects`, `Learning`, `Hobbies`) plus custom space creation, renaming, reordering, icon/color selection, pinning, archiving, moving items between spaces, per-space search, and space-level reminder defaults (`AppPreferences.KEY_SPACE_SETTINGS_JSON` + reactive `spaceSettingsFlow`).
  - `SpacesScreen` with search, pinned spaces, recent conversations, latest item previews, pending-review indicators, and quick-capture action (`SpacesViewModel`, `SpaceRepositoryImpl`, `SpaceUseCases`).
- **R2 — Conversation Timeline**:
  - `SpaceTimelineScreen` & `SpaceTimelineViewModel` displaying chronological timelines with date separators, compact message bubbles, rich note preview cards, attachment previews, reminder indicators, long-press contextual actions, multi-selection, move-to-space, deferred-purge delete + Undo snackbar, and search within the space.
- **R3 — Quick Capture Composer**:
  - Messaging-style `QuickCaptureComposer` and `QuickCaptureSheet` with expandable multiline text, optional metadata (title, priority, tags, quick reminder), attachment picker, voice recording, draft persistence (`DraftRepositoryImpl`), and seamless expand-to-`NoteEditor` preserving staged attachments.
- **R4 — Full Note Editor**:
  - Dedicated Markdown-backed `NoteEditorScreen` & `NoteEditorViewModel` with optional title, formatting actions (headings, bold, italic, underline, lists, checklists, links, code blocks, inline `attachment://<id>` tokens), undo/redo (`MarkdownFormatterAndUndo`), autosave, reading mode (`MarkdownReaderView`), and draft restoration across recreation.
- **R5 — Attachments & Managed Storage**:
  - `AttachmentStorageRepositoryImpl` streaming `content://`/`file://` URIs into `filesDir/attachments/` via `.tmp/*.part` with observable progress, cancellation, error handling, SHA-256 deduplication (`AttachmentDao.findBySha256`), and orphan-safe cleanup checking both `AttachmentDao` and `DraftDao`.
  - `FileProvider` (`${applicationId}.provider`, `res/xml/file_paths.xml`) and `AttachmentViewerLauncher` for opening PDFs, videos, and arbitrary files in Android system viewers alongside in-app image/audio previews.
- **R6 — Android Share Sheet Integration**:
  - Expanded `AndroidManifest.xml` intent filters (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) for text, links, images, videos, audio, PDFs, documents, and arbitrary files.
  - `ShareIntentParser` and `ShareCaptureSheet` / `ShareCaptureViewModel` routing shared content directly into iRemindMe capture flows.
- **Alarm Integration**:
  - Updated `AlarmScheduler` and `AlarmReceiver` with `EXTRA_ITEM_ID` support notifying only for `ACTIVE` items with enabled `ReminderPolicyEntity` rows, and updated `WipeAppData` to cancel item alarms and purge v9 tables/attachments cleanly.

## Remaining Work
- Phases 3–8 per `docs/DEVELOPMENT_ROADMAP.md` (next: Phase 3 — Organization).

## Modified / Added Modules & Areas (Phase 2)
- Manifest & resources: `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/file_paths.xml`, `app/src/main/res/values/strings.xml`
- Data & Domain: `data/local/dao/{AttachmentDao,DraftDao,InformationItemDao,ReminderPolicyDao,SpaceDao}.kt`, `data/local/model/**`, `data/repository/{AttachmentStorageRepositoryImpl,DraftRepositoryImpl,InformationItemRepositoryImpl,SpaceRepositoryImpl}.kt`, `data/share/**`, `domain/markdown/**`, `domain/model/VaultModels.kt`, `domain/repository/{AttachmentStorageRepository,DraftRepository,InformationItemRepository,SpaceRepository}.kt`, `domain/use_case/{CaptureUseCases,SpaceUseCases,WipeAppData}.kt`
- Core & DI: `common/manager/{AlarmReceiver,AlarmScheduler}.kt`, `common/pref/AppPreferences.kt`, `di/Module.kt`, `util/{AttachmentViewerLauncher,MediaUtils}.kt`
- Presentation: `presentation/activity/MainActivity.kt`, `presentation/navigation/{AppNavHost,AppRoutes}.kt`, `presentation/screen/{spaces,timeline,editor,share}/**`, `presentation/state/{spaces,timeline,editor,share}/**`, `presentation/viewmodel/{SpacesViewModel,SpaceTimelineViewModel,NoteEditorViewModel,ShareCaptureViewModel}.kt`
- Tests: `Phase2RegressionChallengeTest.kt`, `AttachmentStorageRepositoryTest.kt`, `SpaceAndCaptureRepositoryTest.kt`, `ShareIntentParserTest.kt`, `MarkdownFormatterAndUndoTest.kt`, `Phase2UiTest.kt`, `SpacesAndTimelineViewModelTest.kt`

## Build & Test Results (Phase 2)
Command:
`$env:JAVA_HOME = "D:\Android\jbr"; $env:ANDROID_HOME = "D:\AndroidSDK"; .\gradlew.bat assembleGithubDebug testGithubDebugUnitTest compileGithubDebugAndroidTestKotlin --no-daemon --console=plain`
- **`:app:assembleGithubDebug`**: **PASS**
- **`:app:testGithubDebugUnitTest`**: **100/100 tests passed across 20 suites** (`0` failed, `0` errors, `0` skipped)
  - `Migration8To9EdgeCasesTest` (4), `Migration8To9Test` (3), `AttachmentStorageRepositoryTest` (6), `SpaceAndCaptureRepositoryTest` (9), `ShareIntentParserTest` (5), `MarkdownFormatterAndUndoTest` (7), `MessageIdTest` (2), `BackupUseCasesTest` (4), `CheckAppUpdateTest` (3), `SearchAlgorithmTest` (4), `Phase1RegressionTest` (3), `Phase2RegressionChallengeTest` (9), `AppRoutesTest` (3), `NavigationAcceptanceTest` (7), `Phase2UiTest` (4), `ThemeTokensTest` (8), `MessagesViewModelTest` (7), `SpacesAndTimelineViewModelTest` (4), `CryptoUtilsTest` (2), `DateFormatterTest` (6).
- **`:app:compileGithubDebugAndroidTestKotlin`**: **PASS**

## Known Blockers
- None.

## Next Actionable Task
- Begin **Phase 3 — Organization**: categories, tags, priorities management, SQLite FTS search, Library browser, archive, trash, and favorites views.
