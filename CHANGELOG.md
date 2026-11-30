# Changelog

All notable changes to this project will be documented in this file.

## [Unreleased]

### Added
- **View modes: a plugin system.** A journal can now be read in shapes the app does not know about. A view
  mode is a package the app runs in a Lua sandbox and lists in the chat menu beside the built-in feed, and
  **Settings → View modes** picks packages up, switches them on, orders them and imports others.
- **A package, not a single file.** `manifest.lua` decides the menu entry, the options the mode asks for and
  which module draws the feed and which draws one message; every other module is pulled in with `require`,
  and only names the package itself holds resolve. A package arrives as a `.zip`, unpacked and run in the
  sandbox before a byte of it is kept, and refused whole when it is over its size, entry or module ceilings.
- **Documents are built from primitives.** A package composes its own rows out of `card`, `text`, `button`,
  `icon`, `chip`, `marker`, `media`, `date`, `rule` and `space`, arranged by `row`, `column` and `box`. A
  `card` is one of them — a box that frames itself, holds whatever it is handed and fires only a host verb —
  and there is no widget layer above the primitives, so what a view mode displays is the tree it wrote.
- **Scrollable documents.** A `list` or a `grid` at the root of a document contributes rows to the one
  scrolling column, so a feed of any length stays cheap to draw and a document never nests a scroll inside a
  scroll.
- **Styling is a closed vocabulary.** A package names tokens (`surface`, `tone`, `shape`, `size`, `gap`,
  `pad`, `align`, `justify`, `fit`, `weight`, `divider`) and the four structural numbers (`flex`, `span`,
  `columns`, `lines`). Sizes, colours and type remain the app's, so a view mode cannot break the theme, and
  `pad_start`, `pad_top`, `pad_end` and `pad_bottom` give one side of a box more room than another — still in
  words, never in points.
- **Nothing a plugin returns is trusted.** Kinds, properties, token words and verbs are whitelisted, numbers
  clamped and counts capped, and a value that spells a dimension or a colour is refused with the reason
  instead of quietly ignored. Buttons and cards fire only the host's own verbs — copy, share, open,
  `scroll_to`, inert — so there is no callback into Lua and no plugin state: a document cannot read a file,
  block the UI or crash the app, and one that outgrows the renderer is refused rather than drawn.
- **Options a plugin declares.** A manifest asks for the settings it needs — a switch, a number, a list of
  choices or a line of text — the app draws them under the mode, and the answers arrive at build time.
- **A package brings its own words and pictures.** A label is either plain text or an `i18n` table with one
  line per language, read in the user's locale, and an icon names a vector the package ships in its own
  `assets/` with `asset:<file>.svg` — for a node or for the glyph it wears in the chat menu. The app's string
  table and its drawables are not a plugin's to name, so `@string/…` and a drawable name are refused with the
  reason, and the app's own glyph only ever stands in for a package that shipped nothing. Plugin vectors are
  always drawn in the app's colour and capped like every other plugin file.
- **Plugin API version 1.** The first version, and the only one this build speaks; a package declaring
  another is refused with the reason.
- **An import says what it is doing.** While a package is unpacked, run in the sandbox and filed, the status
  banner names the picked file and the import button stops answering, so a wait is never mistaken for a
  refusal. Afterwards it reports the outcome: a new package as imported, one filed over the same id as
  updated, and a refusal with the rule it broke and the reason the script gave — which the old copy had to
  drop — beside a **Try again** that opens the picker again. Nothing is written for a refusal, so retrying a
  fixed package never costs the mode that was already there.
- **A mode can be taken back out.** Long pressing a row in **Settings → View modes** asks once, then deletes
  the package's own directory and forgets its cached declaration and stored answers, so it leaves the menu on
  the next read. The `.zip` the user imported stays on their device untouched, so a removal is always undoable
  by importing that file again.

### Removed
- **The app ships no view modes.** The Threads package has a repository of its own now, and the channel that
  read a package out of the APK went with it: a view mode is only ever something the user handed over in
  **Settings → View modes**, and that list starts out empty. `plugin_source_bundled` and
  `plugin_import_replaced` — the copy that told a shipped package from an imported one — left with it.
- The built-in Threads screens: the feed, the thread detail and the top-threads block in Statistics. They are
  drawn by a view mode package instead, through the same renderer every other package uses.
- The `threads_*` strings. They were the words one view mode spoke, so they live in that package's own
  translations now and the app no longer carries copy it cannot show anywhere else.

### Performance
- **A view mode rebuilds only when it could see a difference.** A write to a message the document does not show no longer re-runs the plugin: the rows it was handed, the answers the user chose and the hour a heading names are what decide.
- **Opening the chat menu no longer compiles Lua.** Harvested manifests are kept between process starts, keyed by the package's own bytes and the app version, and a module is compiled once per version instead of once per open. A package's vectors are decoded once and shared by every row that draws them.
- **Debug builds say what a plugin cost.** One `PluginTimings` line in logcat per open and per document, with the time each phase took and the ceilings the host enforced.
- **A view mode's art is read before it is drawn.** Making a mode ready now waits for every vector its document names, each decoded once at the largest box a glyph is drawn into, so the first frame shows the package's own art instead of a beat of the host's placeholder. The screen says what it is doing while it waits: "Getting *<mode>* ready".

### Fixed
- **A package's own glyphs reach the screen.** A view mode's vectors never drew: the host held up its own
  placeholder until the load had finished, while the loader waits for the box the picture is drawn into before
  it reads a byte — so nothing was asked for, and nothing arrived. The placeholder now travels inside the
  request as the picture shown while it runs, which is what a package that ships no such file still needs.
  Every avatar in a Threads-style mode wore the app's own sign; a copy or share button looked right only
  because the glyph standing in for it happens to be the same drawing.
- **A package that does not ship the glyph it named is refused.** A manifest could wear `icon = "asset:logo.svg"`
  without the archive holding that file, and the menu drew the app's own glyph with no way to tell why. The
  importer still has every byte of the package when it reads the manifest, so it checks the name there and
  refuses the import with the missing path, like every other rule a broken package breaks.
- **A view mode lost to an interrupted import comes back.** The staging and backup directories an import
  swaps through were listed as packages themselves, so a crash mid-swap left a phantom mode on the uninstalled
  list and, worse, could hide the real one in a backup nobody read again. Listing now ignores anything that is
  not a legal package name, and clears a leftover staging directory or puts back a package left in a backup, so
  the next read of the list is the truth.

---

## [0.4.1] - 2026-07-25

### Added
- **Search**: Implemented search debouncing and improved text field cursor handling.
- **Formatting**: Added clipboard actions (Cut/Copy/Paste) and Markdown toggling to the formatting toolbar.
- **Markdown**: Added full Markdown escaping support in the input bar and parser.
- **Statistics**: Enhanced Statistics UI with a new "Best Streak" metric and improved layouts.
- **Audio**: Implemented proper microphone permission handling for voice recording.

### Fixed
- **Stability**: Resolved a crash on the `OnboardingScreen` and improved padding handling in message lists.
- **Performance**: Offloaded backup operations to the IO dispatcher to prevent UI stutters.
- **UI**: Improved scaffold message dismissal logic and added configurable display durations.
- **UX**: Suppressed default text context menus in the `InputBar` to favor custom actions.

### Refactored
- **State Management**: Replaced multiple boolean dialog flags with a single `activeDialog` state for better predictability.
- **Cleanup**: Removed `conditionalImePadding` extension and deprecated `Modifier.kt`.

### Build
- **Tooling**: Updated Android Gradle Plugin (AGP) version.
- **Maintenance**: Bumped version to 0.4.1 (41).

---

## [0.4.0] - 2026-07-18

### Added
- **Image Compression**: Introduced a processing pipeline for image attachments with customizable quality settings.
- **Backup Retention**: Added automatic backup retention limits and cleanup logic to manage disk space.
- **Media Picker**: Implemented folder-based filtering in the `MediaPickerSheet` for better organization.
- **Settings**: Added an option to disable the message context menu on long-click.

### Changed
- **Status Feedback**: Migrated from `StatusScaffold` to a centralized `GlobalStatusHost` and `LocalStatusController` for consistent app-wide banners.
- **Input Experience**:
    - Refactored `InputBar` logic and preferences into a dedicated ViewModel.
    - Improved `InputBar` error handling using the new status controller.
- **UI Refinement**:
    - Overhauled `SettingsItem` layout and externalized version/cache strings.
    - Simplified `ChangelogScreen` UI and transitioned to `TopAppBar` title styling.
    - Reorganized UI state models into feature-specific packages.
    - Introduced `CompositionLocals` for UI actions to reduce prop drilling.
- **Media Handling**: Migrated `MediaPicker` to MVVM and optimized ViewModel memory allocation.

### Fixed
- **Layout**: Resolved 3-button navigation bar overlap issues with IME-aware padding.
- **Stability**: Fixed `ScrollToBottomFab` alignment and scoped message list sections correctly.
- **Input**: Restored dynamic text direction support in the `InputBar`.

### Refactored
- **UI Cleanup**: Removed `Haze` library dependency and deleted unused UI event code.
- **Navigation**: Removed pull-to-refresh from `ThreadsScreen` to streamline the interface.

### Build
- **Tooling**: Upgraded AGP to 9.3.0, Gradle to 9.6.1, and Kotlin to 2.4.10.
- **Dependencies**: Removed redundant Compose BOM from instrumentation tests and updated various core libraries.
- **Maintenance**: Bumped version to 0.4.0.

---

## [0.3.8] - 2026-07-02

### Added
- **AMOLED Mode**: New dark theme option for OLED screens to save battery and improve contrast.
- **Status Banners**: Introduced `StatusScaffold` to display global loading, error, and info banners.
- **Message Interactions**:
    - Implemented long-press context menu for quick message actions.
    - Added automated onboarding swipe hints for new users to discover message gestures.
    - Support for lists and checkboxes in message rendering.
- **Selection Mode**: New `SelectionContainer` for message bubbles with gesture controls in selection mode.

### Changed
- **Input Experience**:
    - Migrated to a floating `InputBar` design with improved animations and layout.
    - Refactored `InputBar` logic into a dedicated `InputBarViewModel` for better state management.
    - Improved keyboard padding logic and routing.
- **UI Refinement**:
    - Redesigned the image attachment grid for better visual consistency.
    - Updated `SettingsToggle` accessibility and UI styling.
    - Migrated UI components to use `MessageUiModel` and `MessagesUiState`.
- **Performance**: Optimized data wipe operations by offloading to IO dispatcher.

### Fixed
- **Navigation**: Resolved navigation bar overlapping issues in the Onboarding screen.
- **Stability**: Implemented app restart on data wipe to ensure clean state and fixed message list auto-scroll logic.
- **Layout**: Fixed `InputBar` placeholder alignment and layout issues.

### Refactored
- **Architecture**: Decoupled UI models and effects into separate files and reorganized onboarding UI components.
- **Modernization**: Migrated delay values to the standard `Duration` API and introduced `ignoreResult` utility.

### Build
- **Tooling**: Upgraded Gradle to 9.6.0 and updated Kotlin toolchain.
- **Platform**: Bumped target SDK to 37 (Android 15).
- **Dependencies**: Updated Compose BOM and various core library dependencies.
- **Maintenance**: Bumped version to 0.3.8.

---

## [0.3.5] - 2026-06-14

### Added
- **External Sharing**: Support for receiving shared images and text from external apps with a preview and caption dialog.
- **Rich Media**:
    - Added GIF support to messages and media picker.
    - New shared media sheet with tabs for media, voice notes, and links.
    - Rich link preview component with metadata scraping and caching.
- **Localization**: Added full Spanish localization and expanded Arabic translations for troubleshooting and media.
- **Voice Messages**:
    - Real-time elapsed time display and improved recording indicator.
    - RTL support for voice message waveform rendering and recording gestures.
- **Settings & Maintenance**:
    - Added "Clear cache" option and cache size display in troubleshooting settings.
    - Background update checks and optimized WorkManager scheduling.
    - New toggle for link previews and hashtag bar visibility.
- **UX Improvements**:
    - Tooltips for send and voice record buttons in the input bar.
    - Enhanced message bubble selection visuals and animated background transitions.
    - Support for restricted message captions via `CaptionWordsRegistry`.

### Changed
- **Input Architecture**: Migrated InputBar to `TextFieldState` for better rich content support and performance.
- **UI Refinement**: Updated icons for attachments/links and refined the media selection overlay styling.
- **Background Work**: Centralized WorkManager scheduling in `WorkScheduler` for more reliable reminders and updates.

### Fixed
- **Message Scheduling**: Resolved "today" scheduling mismatches and improved timezone handling.
- **Voice Playback**: Fixed voice message playback issues and migrated notes to persistent storage.
- **Authentication**: Updated app lock logic to be lifecycle-aware, preventing premature lockouts.
- **Stability**: Resolved startup crashes related to update checks and refined reminder scheduling logic.

### Refactored
- **Modularization**: Decoupled InputBar components and moved custom Gradle tasks to `buildSrc`.
- **UI Hierarchy**: Cleaned up `SettingsItem` and `TagFilterBar` layouts for better RTL consistency and overflow handling.

### Build
- **Automation**: Refactored changelog generation to use version tags and dynamically fetch git tags.
- **Maintenance**: Bumped version to 0.3.5.

---

## [0.3.2] - 2026-06-04

### Added
- **Changelog Screen**: Dedicated screen to track app updates with a detailed version history and automatic tracking.
- **Security & Privacy**:
  - New "Lock on screen off" setting and customizable lock timeouts.
  - Biometric verification for sensitive actions (e.g., exports, security settings).
  - Time-limited deletion for messages to enhance privacy.
- **Enhanced Statistics**: Added an app usage heatmap and activity streaks for better insights.
- **Media Features**:
  - Support for multi-image selection and deletion.
  - Added caption support for media messages and SVG support.
  - Implemented a staggered image grid for better media layout in chat.
  - Immersive mode and smooth animations for the image preview screen.
- **Reminders**: Introduced journaling reminders with customizable intervals notifications.
- **UX Improvements**:
  - "Send with Enter" preference and keyboard search action support.
  - Per-app language selection (Android 13+) and customizable date/time formats.
  - Double-click gesture to quickly toggle message pinning.
  - Scroll-to-top functionality in the Changelog screen.
- **Maintenance**: Custom bug reporting screen and global crash handler for improved stability.

### Changed
- **Statistics Redesign**: Overhauled the Statistics screen with Material 3 `LargeTopAppBar` and improved layouts.
- **Pinned Messages UI**: Redesigned the vertical pinned indicator with scrolling and dynamic scaling for better navigation.
- **Settings Architecture**: Migrated to a structured `PreferenceItem` system and property delegates for better maintainability.
- **Backup & Restore**: Backups now include images, ensuring a complete restoration of your chat history.
- **Localization**: Comprehensive updates to Arabic translations and localized theme/settings strings.

### Fixed
- **Authentication**: Refined biometric flow and improved splash screen behavior.
- **App Updates**: Fixed update checking issues caused by ProGuard minification and redesigned the update dialog.
- **Animations**: Improved search scrolling and message blink animations.
- **Onboarding**: Fixed various logic and navigation issues in the onboarding flow.

### Refactored
- **UI Architecture**: Decoupled message components to improve Preview support and extracted stateless screen contents.
- **Background Work**: Moved usage tracking to background workers for better performance.
- **RTL Support**: Added proper logical directions to swipe gestures for better RTL layout consistency.

### Build
- **Automation**: Integrated changelog generation directly into the build process using AGP variant APIs.
- **Maintenance**: Bumped version to 0.3.2.

---

## [0.2.5] - 2026-05-22

### Added
- **Media Attachments**: Support for attaching images from gallery or capturing directly via a new full-screen camera with flash and lens switching.
- **Message Pinning**: Ability to pin important messages with a dedicated pinning bar for quick navigation.
- **Reminders**: New management screen for creating and tracking message-based reminders.
- **Hashtags**: Support for clickable hashtags and filtering messages by tags.
- **Media Statistics**: Enhanced statistics screen with media counts and dynamic pie chart slices.
- **Animations**: Added expressive scale animations to the send button and smooth transitions for attachment controls.
- **Quoted Threads**: Support for quoted threads in both the main threads and detail views.

### Changed
- **Improved Scrolling**: Implemented state-driven auto-scroll and directional visibility logic for the "scroll to bottom" button.
- **Input Bar**: Optimized the input bar layout and integration with the message list.
- **Onboarding**: Integrated camera and media permissions into the onboarding flow.

### Fixed
- **State Sync**: Improved preference state synchronization and parsing safety.
- **Message Actions**: Fixed issues with copying edited messages and handling voice message previews in replies.
- **Thread UI**: Added fallback logic for thread reconstruction and improved message grouping consistency.

### Refactored
- **Architecture**: Decoupled biometric authentication into a standalone manager with Compose support.
- **Modernization**: Transitioned message scheduling and filtering logic to stage-based state management in ViewModels.
- **Localization**: Updated and expanded Arabic translations for Camera, Statistics, and Reminders.

### Build
- **Dependencies**: Bumped various library versions and updated `LibraryProvider.kt`.
- **Maintenance**: Incremented version to 0.2.5.

---

## [0.1.8] - 2026-05-11

### Added
- **Voice Messages**: Full support for recording and playback with real-time waveform visualization.
- **Message Search**: Powerful search functionality with result navigation and text highlighting.
- **Device Synchronization**: Multi-device sync support with automated discovery and re-pairing.
- **Markdown & Formatting**: Rich text support with Markdown and a dedicated message formatting toolbar.
- **SmartText Enhancements**: Added support for interactive links, @mentions, and annotation handling.
- **Thread View Mode**: Browse your messages organized as interactive threads for a cleaner overview.
- **Onboarding Flow**: Comprehensive new user onboarding experience with parallax effects.
- **Statistics Screen**: Detailed insights into chat habits with animated charts and tooltips.
- **Message Scheduling**: Ability to schedule messages and set reminders.
- **Arabic Localization**: Full support for Arabic language and RTL layouts.
- **Developer Options**: New hidden menu for debugging, testing, and data management.
- **UI Improvements**: Added "scroll to bottom" FAB and pull-to-refresh in threads.

### Changed
- **Backup Format**: Introduced new `.bkt` ZIP-based format to support media backups while maintaining backward compatibility with `.json`.
- **Delete Confirmation**: Enhanced dialogs with icons and plural support for multiple message deletion.
- **App Startup**: Integrated official SplashScreen API and optimized startup logic.
- **Settings & Sync UI**: Modularized and redesigned UI components for better maintainability and UX.

### Refactored
- **Modularization**: Extracted `MainView`, `AppLifecycleHandler`, and onboarding components to simplify `MainActivity`.
- **Reactive Preferences**: Implemented reactive preference states for more efficient UI updates.
- **Thread Logic**: Optimized thread grouping and retrieval logic with nested thread support.
- **Security**: Centralized authentication state handling and improved security check robustness.

### Build
- **Android Support**: Enabled JDK desugaring to support Android 6 (API 23).
- **Maintenance**: Bumped AGP to 9.2.1 and updated various dependencies (Compose BOM, Mockk, etc.).
- **Version**: Bumped `versionCode` to 18.

---

## [0.1.6] - 2026-05-01

### Added
- **Open Source Licenses**: New screen to display project dependencies and their licenses.

### Changed
- **Settings Redesign**: Completely overhauled the Settings screen with a sectioned layout, custom components, and better UX.
- **License UI**: Redesigned the License screen and externalized library metadata for better maintainability.
- **Dialogs Refactoring**: Refactored settings dialogs to include confirmation buttons and externalized all strings.
- **Theme Selection**: Integrated theme selection directly into the settings flow.

### Refactored
- Added an initial delay to `AutoExportWorker` to avoid immediate execution on app start.
- Cleaned up and removed unused UI components from the Settings screen.

### Build
- **F-Droid Privacy**: Removed `INTERNET` permission from the f-droid build variant.
- **Maintenance**: Bumped `versionCode` to 11.

---

## [0.1.5] - 2026-04-28

### Added
- **Backup & Restore**: Comprehensive backup and restore functionality, including manual exports and imports with password protection.
- **Auto-Export**: Periodic automatic backups in the background using WorkManager.
- **Swipe Gestures**: Implemented swipe-to-edit and bidirectional swipe gestures for message items.
- **SmartText**: New component for enhanced text rendering in messages with `maxLines` support.
- **F-Droid Flavor**: Added a dedicated F-Droid build flavor with update checking disabled.
- **Custom Theming**: Custom Material 3 color schemes and a comprehensive typography scale.
- **KDoc Documentation**: Added extensive KDoc to domain use cases, preference constants, and Koin modules.
- **Manual Update Check**: Added settings to manually check for updates (non-F-Droid builds).

### Changed
- **UI Improvements**:
    - Backup progress indicator moved to the top bar in Settings.
    - Backup and restore dialogs refactored for better UX, including visibility toggles for passwords.
    - Updated authentication locked title string.
- **Refactoring**:
    - Standardized and reorganized string resource naming.
    - Renamed `lockOnCreateEnabled` to `isAuthRequired` for clarity.
    - Extracted `SettingsUiEvent` handling in `SettingsViewModel`.
    - Cleaned up WorkManager imports and used KTX `toUri`.
- **Build & Maintenance**:
    - Bumped `versionCode` to 10.
    - Removed custom sourceSet for GitHub variant.
    - Disabled dependency information in APK and Bundle for privacy.

### Fixed
- Cleaned up document and URI handling when cancelling export dialogs.
- Sorted copied messages by timestamp in domain layer.

### Removed
- Unused UI and state components.
- `foojay-resolver-convention` plugin from build scripts.

---

## [0.1.4] - 2026-04-28

### Changed
- Downgraded version name to 0.1.4 from 0.1.5 in a previous build correction.
- Added Android Fastlane metadata and assets.

---

## [0.1.3] - 2026-04-20

### Added
- **Message Editing**: Users can now edit their previous messages.
- **Swipe-to-Reply**: Enhanced `SwipeToReplyWrapper` with directional support and dynamic animations.
- **Message Context Menu**: Long-press on messages to access more options.
- **Back Navigation**: Added back navigation support in Settings.

### Changed
- **Settings UI**: Significant refactoring and styling updates for the Settings screen.
- **Dependency Updates**: Updated core project dependencies and Gradle configurations.

---

## [0.1.1] - 2026-04-10

### Added
- **Preferences Module**: Introduced a dedicated module for app settings with a custom DSL.
- **Security Features**: Added biometric app lock, secure screen (prevent screenshots), and auto-lock timeout.
- **Theming**: Added support for dynamic colors and theme switching.
- **In-App Updates**: Integrated GitHub-based update checking and dialogs.

### Changed
- **Refactoring**: Restructured preferences module packages and introduced `mainUiState`.

---

## [0.1.0] - 2026-04-01

### Added
- **Initial Release**: Core self-chat functionality with a clean Material 3 interface.
- **Local Storage**: Offline-first experience using Room database.
- **Architecture**: MVVM architecture with Koin for dependency injection.
- **Reply System**: Ability to reply to messages and create threads.
- **Privacy**: Local-only storage with no analytics or internet requirements.
- **MIT License**: Project officially licensed under MIT.
